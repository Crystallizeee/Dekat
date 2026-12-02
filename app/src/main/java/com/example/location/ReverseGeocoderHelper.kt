package com.example.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class ReverseGeocoderHelper(private val context: Context) {

    // Coarse ~150m grid cache so repeated nearby fixes never re-query Geocoder (battery-friendly!)
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun resolvePlaceLabel(lat: Double, lng: Double): String? {
        if (!Geocoder.isPresent()) return null
        val key = "${(lat * 700.0).roundToInt()}_${(lng * 700.0).roundToInt()}"
        cache[key]?.let { return it }

        val address = fetchAddress(lat, lng) ?: return null
        val label = formatAddress(address) ?: return null
        if (cache.size > 150) cache.clear()
        cache[key] = label
        return label
    }

    private suspend fun fetchAddress(lat: Double, lng: Double): Address? {
        val geocoder = Geocoder(context, Locale("id", "ID"))
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                try {
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun formatAddress(addr: Address): String? {
        val road = addr.thoroughfare?.takeIf { it.isNotBlank() }
        val neighborhood = addr.subLocality?.takeIf { it.isNotBlank() }
        val city = (addr.locality ?: addr.subAdminArea)?.takeIf { it.isNotBlank() }
        val parts = listOfNotNull(road, neighborhood, city).distinct()
        return when {
            parts.isNotEmpty() -> parts.take(2).joinToString(", ").take(110)
            !addr.featureName.isNullOrBlank() -> addr.featureName.take(110)
            else -> null
        }
    }
}
