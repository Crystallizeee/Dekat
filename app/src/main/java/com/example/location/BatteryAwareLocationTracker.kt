package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.PowerMode
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class BatteryStatusSnapshot(
    val percent: Int,
    val charging: Boolean
)

data class DeviceTelemetryFix(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Double,
    val batteryPercent: Int,
    val charging: Boolean,
    val effectivePowerMode: PowerMode,
    val lowBatteryAutoThrottled: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

class BatteryAwareLocationTracker(private val context: Context) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun readBatteryStatus(): BatteryStatusSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            100
        }
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryStatusSnapshot(percent = percent, charging = charging)
    }

    fun readBatteryPercent(): Int = readBatteryStatus().percent

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(
        requestedPowerMode: PowerMode,
        autoPowerSaverEnabled: Boolean
    ): Flow<DeviceTelemetryFix> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }

        val batteryNow = readBatteryStatus()
        val autoThrottled = autoPowerSaverEnabled &&
            !batteryNow.charging &&
            batteryNow.percent <= 15 &&
            requestedPowerMode != PowerMode.POWER_SAVER
        val effectiveMode = if (autoThrottled) PowerMode.POWER_SAVER else requestedPowerMode

        val priority = when (effectiveMode) {
            PowerMode.POWER_SAVER -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            PowerMode.BALANCED -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            PowerMode.HIGH_ACCURACY -> Priority.PRIORITY_HIGH_ACCURACY
        }

        val request = LocationRequest.Builder(priority, effectiveMode.intervalMs)
            .setMinUpdateIntervalMillis((effectiveMode.intervalMs / 2).coerceAtLeast(5_000L))
            .setMinUpdateDistanceMeters(effectiveMode.minDistanceMeters)
            .setMaxUpdateDelayMillis(effectiveMode.intervalMs * 2)
            .build()

        fun emitLocation(location: Location) {
            val currentBattery = readBatteryStatus()
            val isLow = autoPowerSaverEnabled && !currentBattery.charging && currentBattery.percent <= 15
            trySend(
                DeviceTelemetryFix(
                    lat = location.latitude,
                    lng = location.longitude,
                    accuracyMeters = location.accuracy.toDouble(),
                    batteryPercent = currentBattery.percent,
                    charging = currentBattery.charging,
                    effectivePowerMode = if (isLow) PowerMode.POWER_SAVER else effectiveMode,
                    lowBatteryAutoThrottled = isLow,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }

        fusedClient.lastLocation.addOnSuccessListener { cached ->
            if (cached != null) emitLocation(cached)
        }

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { emitLocation(it) }
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}
