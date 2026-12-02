package com.example.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.LocationHistoryPoint
import com.example.data.SafeZone
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SafeAlertBanner(
    val id: String,
    val title: String,
    val message: String,
    val isWarning: Boolean,
    val isSos: Boolean = false
)

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun applyApproximatePrivacy(
        lat: Double,
        lng: Double,
        radiusMeters: Long,
        userSalt: String
    ): Pair<Double, Double> {
        val clampedRadius = radiusMeters.coerceIn(500L, 5000L).toDouble()
        val hourBucket = System.currentTimeMillis() / (60 * 60 * 1000L)
        val seed = "$userSalt-$hourBucket".hashCode()
        val angleRad = ((seed and 0xFFFF) / 65535.0) * 2.0 * Math.PI
        val distMeters = clampedRadius * (0.28 + (((seed ushr 16) and 0xFF) / 255.0) * 0.35)

        val latRad = Math.toRadians(lat)
        val lngRad = Math.toRadians(lng)
        val angularDist = distMeters / EARTH_RADIUS_METERS

        val newLatRad = asin(
            sin(latRad) * cos(angularDist) + cos(latRad) * sin(angularDist) * cos(angleRad)
        )
        val newLngRad = lngRad + atan2(
            sin(angleRad) * sin(angularDist) * cos(latRad),
            cos(angularDist) - sin(latRad) * sin(newLatRad)
        )

        val fLat = (Math.toDegrees(newLatRad) * 1000.0).toLong() / 1000.0
        val fLng = (Math.toDegrees(newLngRad) * 1000.0).toLong() / 1000.0
        return Pair(fLat.coerceIn(-89.9, 89.9), fLng.coerceIn(-179.9, 179.9))
    }

    fun isWithinScheduleHour(currentHour: Int, startHour: Int, endHour: Int): Boolean {
        val h = currentHour.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        return when {
            s == e -> false
            s < e -> h in s until e
            else -> h >= s || h < e // overnight wrap-around (e.g., 22:00 -> 06:00)
        }
    }

    fun formatDistance(meters: Double): String {
        return when {
            meters < 1000.0 -> "${meters.toInt()} m"
            meters < 10_000.0 -> String.format("%.2f km", meters / 1000.0)
            else -> String.format("%.1f km", meters / 1000.0)
        }
    }

    fun totalRouteDistanceMeters(points: List<LocationHistoryPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += haversineMeters(
                points[i - 1].lat, points[i - 1].lng,
                points[i].lat, points[i].lng
            )
        }
        return sum
    }

    fun findMatchingZone(lat: Double, lng: Double, zones: List<SafeZone>): SafeZone? {
        return zones.firstOrNull { zone ->
            haversineMeters(lat, lng, zone.lat, zone.lng) <= zone.radiusMeters.toDouble()
        }
    }
}

class SafeDistanceAlertManager(private val context: Context) {

    private var lastDistanceAlertAtMs: Long = 0L
    private var wasOutsideSafeDistance: Boolean = false
    private var lastPartnerBatteryAlertAtMs: Long = 0L
    private var lastSosNotifiedAtMs: Long = 0L
    private val partnerZoneMembership = mutableMapOf<String, Boolean>()

    init {
        ensureNotificationChannels()
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val safeChannel = NotificationChannel(
                CHANNEL_ID,
                "Notifikasi Jarak & Zona Aman",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Peringatan jarak aman, masuk/keluar tempat aman, dan pengingat baterai pasangan."
            }
            val sosChannel = NotificationChannel(
                SOS_CHANNEL_ID,
                "Sinyal Darurat SOS Pasangan",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Peringatan darurat prioritas tinggi saat pasangan mengirim sinyal SOS."
            }
            manager?.createNotificationChannel(safeChannel)
            manager?.createNotificationChannel(sosChannel)
        }
    }

    fun evaluatePartnerSafety(
        myLat: Double?,
        myLng: Double?,
        partnerName: String,
        partnerLat: Double?,
        partnerLng: Double?,
        partnerBatteryPercent: Int,
        partnerCharging: Boolean,
        partnerSosActive: Boolean,
        partnerSosTriggeredAtMs: Long,
        partnerLocationLabel: String?,
        maxSafeDistanceMeters: Long,
        distanceAlertsEnabled: Boolean,
        safeZones: List<SafeZone>
    ): SafeAlertBanner? {
        var latestBanner: SafeAlertBanner? = null
        val now = System.currentTimeMillis()

        // 0. Urgent Partner SOS Alert (highest priority)
        if (partnerSosActive && partnerSosTriggeredAtMs > lastSosNotifiedAtMs) {
            lastSosNotifiedAtMs = partnerSosTriggeredAtMs.coerceAtLeast(now)
            val place = partnerLocationLabel?.ifBlank { null } ?: "Lihat titik di peta"
            val title = "SOS DARURAT dari $partnerName!"
            val body = "Butuh bantuan segera • $place • Baterai $partnerBatteryPercent%"
            sendLocalNotification(NOTIF_ID_SOS, title, body, SOS_CHANNEL_ID)
            return SafeAlertBanner("sos-$partnerSosTriggeredAtMs", title, body, isWarning = true, isSos = true)
        }

        // 1. Partner Low Battery Reminder (<= 15% and not charging)
        if (partnerBatteryPercent in 1..15 && !partnerCharging && (now - lastPartnerBatteryAlertAtMs) > BATTERY_COOLDOWN_MS) {
            lastPartnerBatteryAlertAtMs = now
            val title = "Baterai $partnerName Lemah ($partnerBatteryPercent%)"
            val body = "Ponsel $partnerName tidak sedang diisi daya. Ingatkan untuk mengisi baterai ya."
            sendLocalNotification(NOTIF_ID_BATTERY, title, body, CHANNEL_ID)
            latestBanner = SafeAlertBanner("batt-$now", title, body, isWarning = true)
        }

        // 2. Partner-to-Partner Safe Distance
        if (distanceAlertsEnabled && myLat != null && myLng != null && partnerLat != null && partnerLng != null) {
            val dist = GeoMath.haversineMeters(myLat, myLng, partnerLat, partnerLng)
            val isOutside = dist > maxSafeDistanceMeters.toDouble()
            if (isOutside && (!wasOutsideSafeDistance || now - lastDistanceAlertAtMs > COOLDOWN_MS)) {
                wasOutsideSafeDistance = true
                lastDistanceAlertAtMs = now
                val title = "Di Luar Jarak Aman"
                val body = "$partnerName berjarak ${GeoMath.formatDistance(dist)} darimu (batas ${GeoMath.formatDistance(maxSafeDistanceMeters.toDouble())})."
                sendLocalNotification(NOTIF_ID_DISTANCE, title, body, CHANNEL_ID)
                latestBanner = SafeAlertBanner("dist-$now", title, body, isWarning = true)
            } else if (!isOutside && wasOutsideSafeDistance) {
                wasOutsideSafeDistance = false
                val title = "Kembali dalam Jarak Aman"
                val body = "$partnerName kini berada dalam jangkauan aman (${GeoMath.formatDistance(dist)})."
                sendLocalNotification(NOTIF_ID_DISTANCE, title, body, CHANNEL_ID)
                latestBanner = SafeAlertBanner("dist-safe-$now", title, body, isWarning = false)
            }
        }

        // 3. Saved Safe Zones (Enter / Exit transitions)
        if (partnerLat != null && partnerLng != null) {
            for (zone in safeZones) {
                val inside = GeoMath.haversineMeters(partnerLat, partnerLng, zone.lat, zone.lng) <= zone.radiusMeters.toDouble()
                val previous = partnerZoneMembership[zone.id]
                partnerZoneMembership[zone.id] = inside
                if (previous != null && previous != inside) {
                    if (inside && zone.notifyOnEnter) {
                        val title = "$partnerName Tiba di ${zone.name}"
                        val body = "Pasanganmu baru saja memasuki zona aman ${zone.name}."
                        sendLocalNotification(zone.id.hashCode(), title, body, CHANNEL_ID)
                        latestBanner = SafeAlertBanner("zone-in-${zone.id}", title, body, isWarning = false)
                    } else if (!inside && zone.notifyOnExit) {
                        val title = "$partnerName Meninggalkan ${zone.name}"
                        val body = "Pasanganmu baru saja keluar dari zona aman ${zone.name}."
                        sendLocalNotification(zone.id.hashCode(), title, body, CHANNEL_ID)
                        latestBanner = SafeAlertBanner("zone-out-${zone.id}", title, body, isWarning = true)
                    }
                }
            }
        }

        return latestBanner
    }

    private fun sendLocalNotification(notificationId: Int, title: String, body: String, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    companion object {
        private const val CHANNEL_ID = "dekat_safe_distance_alerts"
        private const val SOS_CHANNEL_ID = "dekat_sos_alerts"
        private const val NOTIF_ID_DISTANCE = 1001
        private const val NOTIF_ID_BATTERY = 1002
        private const val NOTIF_ID_SOS = 1003
        private const val COOLDOWN_MS = 3 * 60 * 1000L
        private const val BATTERY_COOLDOWN_MS = 20 * 60 * 1000L
    }
}
