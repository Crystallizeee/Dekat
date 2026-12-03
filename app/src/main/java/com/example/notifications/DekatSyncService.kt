package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.ChatMessageType
import com.example.data.DekatRepository
import com.example.location.SafeDistanceAlertManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DekatSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null
    private var startedAtMs: Long = 0L
    private val notifiedMessageIds = mutableSetOf<String>()
    private val notifiedCallIds = mutableSetOf<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startedAtMs = System.currentTimeMillis()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                FOREGROUND_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(FOREGROUND_ID, notification)
        }

        startObserving()
        return START_STICKY
    }

    private fun startObserving() {
        if (syncJob?.isActive == true) return
        if (FirebaseApp.getApps(this).isEmpty()) {
            stopSelf()
            return
        }
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            stopSelf()
            return
        }

        val repository = DekatRepository(applicationContext)
        val alertManager = SafeDistanceAlertManager(applicationContext)

        syncJob = serviceScope.launch {
            val coupleIdFlow = repository.observeUserProfile(uid)
                .map { it?.coupleId.orEmpty() }
                .distinctUntilChanged()
                .catch { emit("") }

            // 1. Observe new chat messages
            launch {
                coupleIdFlow
                    .flatMapLatest { coupleId ->
                        if (coupleId.isBlank()) flowOf(emptyList())
                        else repository.observeMessages(coupleId, uid).catch { emit(emptyList()) }
                    }
                    .collect { messages ->
                        for (msg in messages) {
                            if (msg.senderId == uid) continue
                            val createdMs = msg.createdAt?.let { it.seconds * 1000L } ?: 0L
                            if (createdMs <= startedAtMs) {
                                notifiedMessageIds.add(msg.id)
                                continue
                            }
                            if (!notifiedMessageIds.add(msg.id)) continue

                            val sender = msg.senderName.ifBlank { "Pasangan" }
                            val type = ChatMessageType.fromRaw(msg.messageType)
                            val body = when (type) {
                                ChatMessageType.PHOTO -> msg.text.ifBlank { "Mengirim foto" }
                                ChatMessageType.VOICE_NOTE -> "Mengirim voice note (${msg.audioDurationSec ?: 0} detik)"
                                ChatMessageType.LOCATION_PIN -> msg.locationLabel?.ifBlank { null }?.let { "Berbagi lokasi: $it" } ?: "Berbagi titik lokasi"
                                ChatMessageType.SOS_ALERT -> msg.text.ifBlank { "Mengirim sinyal darurat SOS!" }
                                else -> msg.text.ifBlank { "Mengirim pesan baru" }
                            }
                            val channel = if (type == ChatMessageType.SOS_ALERT) CHANNEL_SOS else CHANNEL_CHAT
                            showAlertNotification(
                                id = msg.id.hashCode(),
                                title = if (type == ChatMessageType.SOS_ALERT) "SOS DARURAT dari $sender!" else sender,
                                body = body,
                                channelId = channel
                            )
                        }
                    }
            }

            // 2. Observe incoming calls
            launch {
                coupleIdFlow
                    .flatMapLatest { coupleId ->
                        if (coupleId.isBlank()) flowOf(emptyList())
                        else repository.observeCoupleCalls(coupleId, uid).catch { emit(emptyList()) }
                    }
                    .collect { calls ->
                        for (call in calls) {
                            if (call.callerId == uid) continue
                            if (CallStatus.fromRaw(call.status) != CallStatus.RINGING) continue
                            if (!notifiedCallIds.add(call.id)) continue
                            val caller = call.callerName.ifBlank { "Pasangan" }
                            val title = if (call.resolvedType() == CallType.VIDEO) {
                                "Panggilan Video dari $caller"
                            } else {
                                "Panggilan Suara dari $caller"
                            }
                            showAlertNotification(
                                id = NOTIF_ID_CALL,
                                title = title,
                                body = "Ketuk untuk mengangkat panggilan",
                                channelId = CHANNEL_CALLS
                            )
                        }
                    }
            }

            // 3. Observe partner presence & safety (SOS, safe distance, safe zones)
            launch {
                coupleIdFlow
                    .flatMapLatest { coupleId ->
                        if (coupleId.isBlank()) flowOf(null)
                        else repository.observeCoupleRoom(coupleId, uid)
                            .map { room -> if (room == null) null else coupleId to room }
                            .catch { emit(null) }
                    }
                    .flatMapLatest { pair ->
                        if (pair == null) {
                            flowOf(Unit)
                        } else {
                            val (coupleId, room) = pair
                            val partnerUid = room.memberUids.firstOrNull { it != uid }.orEmpty()
                            if (partnerUid.isBlank()) {
                                flowOf(Unit)
                            } else {
                                combine(
                                    repository.observeMemberPresence(coupleId, uid, uid).catch { emit(null) },
                                    repository.observeMemberPresence(coupleId, partnerUid, uid).catch { emit(null) },
                                    repository.observeSafeZones(coupleId, uid).catch { emit(emptyList()) }
                                ) { me, partner, zones ->
                                    if (partner != null) {
                                        alertManager.evaluatePartnerSafety(
                                            myLat = me?.lat,
                                            myLng = me?.lng,
                                            partnerName = partner.displayName.ifBlank { "Pasangan" },
                                            partnerLat = partner.lat,
                                            partnerLng = partner.lng,
                                            partnerBatteryPercent = partner.batteryPercent.toInt(),
                                            partnerCharging = partner.charging,
                                            partnerSosActive = partner.sosActive,
                                            partnerSosTriggeredAtMs = partner.sosTriggeredAtMillis,
                                            partnerLocationLabel = partner.locationLabel,
                                            maxSafeDistanceMeters = room.maxSafeDistanceMeters,
                                            distanceAlertsEnabled = room.safeDistanceAlertEnabled,
                                            safeZones = zones
                                        )
                                    }
                                }
                            }
                        }
                    }
                    .collect {}
            }
        }
    }

    private fun buildForegroundNotification() =
        NotificationCompat.Builder(this, CHANNEL_SYNC)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Dekat aktif")
            .setContentText("Menjaga pesan, panggilan & lokasi tetap terhubung")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(mainActivityIntent())
            .build()

    private fun showAlertNotification(id: Int, title: String, body: String, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(mainActivityIntent())
            .build()
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    private fun mainActivityIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        listOf(
            NotificationChannel(
                CHANNEL_SYNC,
                "Koneksi Latar Belakang Dekat",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Menjaga notifikasi chat, panggilan, dan SOS tetap aktif." },
            NotificationChannel(
                CHANNEL_CHAT,
                "Pesan Chat Pasangan",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Notifikasi pesan, foto, dan voice note dari pasangan." },
            NotificationChannel(
                CHANNEL_CALLS,
                "Panggilan Masuk",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Notifikasi panggilan video dan suara masuk." },
            NotificationChannel(
                CHANNEL_SOS,
                "Sinyal Darurat SOS Pasangan",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Peringatan darurat prioritas tinggi saat pasangan mengirim SOS." }
        ).forEach { manager.createNotificationChannel(it) }
    }

    override fun onDestroy() {
        syncJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.example.notifications.STOP_SYNC"
        private const val FOREGROUND_ID = 4001
        private const val NOTIF_ID_CALL = 2001
        private const val CHANNEL_SYNC = "dekat_background_sync"
        private const val CHANNEL_CHAT = "dekat_chat_messages"
        private const val CHANNEL_CALLS = "dekat_incoming_calls"
        private const val CHANNEL_SOS = "dekat_sos_alerts"

        fun start(context: Context) {
            val intent = Intent(context, DekatSyncService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DekatSyncService::class.java))
        }
    }
}
