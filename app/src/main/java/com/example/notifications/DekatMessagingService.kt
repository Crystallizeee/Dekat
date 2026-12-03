package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class DekatMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        persistFcmToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"] ?: "chat"
        val title = data["title"] ?: message.notification?.title ?: getString(R.string.app_name)
        val body = data["body"] ?: message.notification?.body ?: return

        val channelId = when (type) {
            "call" -> CHANNEL_CALLS
            "sos" -> CHANNEL_SOS
            "safety" -> CHANNEL_SAFETY
            else -> CHANNEL_CHAT
        }
        ensureChannels(applicationContext)
        showNotification(applicationContext, type, title, body, channelId)
    }

    companion object {
        private const val TAG = "DekatFCM"
        private const val CHANNEL_CHAT = "dekat_chat_messages"
        private const val CHANNEL_CALLS = "dekat_incoming_calls"
        private const val CHANNEL_SOS = "dekat_sos_alerts"
        private const val CHANNEL_SAFETY = "dekat_safe_distance_alerts"

        fun persistFcmToken(context: Context, token: String) {
            if (token.isBlank() || FirebaseApp.getApps(context).isEmpty()) return
            val uid = Firebase.auth.currentUser?.uid ?: return
            val databaseId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(databaseId)
                .collection("users")
                .document(uid)
                .collection("fcmTokens")
                .document(token)
                .set(
                    mapOf(
                        "token" to token,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnFailureListener { e ->
                    Log.w(TAG, "Failed to persist FCM token", e)
                }
        }

        private fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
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
                ).apply { description = "Peringatan darurat prioritas tinggi saat pasangan mengirim SOS." },
                NotificationChannel(
                    CHANNEL_SAFETY,
                    "Notifikasi Jarak & Zona Aman",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Peringatan jarak aman dan keluar/masuk zona aman." }
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }

        private fun showNotification(
            context: Context,
            type: String,
            title: String,
            body: String,
            channelId: String
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("dekat_notif_type", type)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                type.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notificationId = when (type) {
                "call" -> 2001
                "sos" -> 2002
                "safety" -> 2003
                else -> (System.currentTimeMillis() and 0xFFFF).toInt() + 3000
            }

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            } catch (_: SecurityException) {
                // Permission revoked at runtime
            }
        }
    }
}
