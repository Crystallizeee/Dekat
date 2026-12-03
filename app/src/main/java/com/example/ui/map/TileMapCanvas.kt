package com.example.ui.map

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.data.LocationHistoryPoint
import com.example.data.MemberPresence
import com.example.data.PrivacyMode
import com.example.data.SafeZone
import com.example.ui.theme.AlertTerracotta
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.RoseSecondary
import com.example.ui.theme.SageTertiary
import com.example.ui.theme.WarmCreamBackground
import com.example.ui.theme.WarmEspressoOnBackground
import com.example.ui.theme.WarmOutlineVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

data class MapCameraState(
    val centerLat: Double = -6.2088,
    val centerLng: Double = 106.8456,
    val zoom: Float = 13.5f
)

data class HighlightedPin(
    val lat: Double,
    val lng: Double,
    val label: String
)

private object TileCacheManager {
    private const val TILE_SIZE = 256
    private val memoryCache = LruCache<String, ImageBitmap>(72)
    private val inFlight = ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var httpClient: OkHttpClient? = null

    private fun client(context: Context): OkHttpClient {
        return httpClient ?: synchronized(this) {
            httpClient ?: OkHttpClient.Builder()
                .cache(Cache(File(context.cacheDir, "dekat_map_tiles"), 24L * 1024L * 1024L))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()
                .also { httpClient = it }
        }
    }

    fun getCached(key: String): ImageBitmap? = memoryCache.get(key)

    suspend fun loadTile(context: Context, z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        memoryCache.get(key)?.let { return it }
        if (inFlight.putIfAbsent(key, true) != null) return null

        return try {
            withContext(Dispatchers.IO) {
                val url = "https://tile.openstreetmap.org/$z/$x/$y.png"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "DekatCoupleApp/1.0 (Android)")
                    .build()
                client(context).newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body?.bytes() ?: return@withContext null
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                    val img = bmp.asImageBitmap()
                    memoryCache.put(key, img)
                    img
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(key)
        }
    }

    fun latLngToWorldPx(lat: Double, lng: Double, zoom: Float): Offset {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val scale = TILE_SIZE * 2.0.pow(zoom.toDouble())
        val x = (lng + 180.0) / 360.0 * scale
        val sinLat = kotlin.math.sin(Math.toRadians(clampedLat))
        val y = (0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)) * scale
        return Offset(x.toFloat(), y.toFloat())
    }

    fun worldPxToLatLng(worldX: Double, worldY: Double, zoom: Float): Pair<Double, Double> {
        val scale = TILE_SIZE * 2.0.pow(zoom.toDouble())
        val lng = (worldX / scale) * 360.0 - 180.0
        val n = PI - 2.0 * PI * (worldY / scale)
        val lat = Math.toDegrees(atan(sinh(n)))
        return Pair(lat.coerceIn(-85.0511, 85.0511), ((lng + 540.0) % 360.0) - 180.0)
    }

    fun metersToPixels(meters: Double, lat: Double, zoom: Float): Float {
        val metersPerPx = 156543.03392 * cos(Math.toRadians(lat)) / 2.0.pow(zoom.toDouble())
        return (meters / metersPerPx).toFloat().coerceAtLeast(10f)
    }
}

@Composable
fun InteractiveCoupleMap(
    cameraState: MapCameraState,
    onCameraChange: (MapCameraState) -> Unit,
    myPresence: MemberPresence?,
    partnerPresence: MemberPresence?,
    safeZones: List<SafeZone>,
    sharedMoments: List<com.example.data.SharedMoment> = emptyList(),
    historyPoints: List<LocationHistoryPoint> = emptyList(),
    highlightedPin: HighlightedPin? = null,
    isOutsideSafeDistance: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    var tileInvalidationTick by remember { mutableIntStateOf(0) }

    val pulseTransition = rememberInfiniteTransition(label = "pin_pulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )

    val tileZ = cameraState.zoom.roundToInt().coerceIn(3, 18)

    // Pre-fetch visible tiles around camera center whenever camera moves
    LaunchedEffect(cameraState.centerLat, cameraState.centerLng, tileZ) {
        val n = 1 shl tileZ
        val centerTileX = floor((cameraState.centerLng + 180.0) / 360.0 * n).toInt()
        val latRad = Math.toRadians(cameraState.centerLat.coerceIn(-85.0511, 85.0511))
        val centerTileY = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()

        for (dx in -2..2) {
            for (dy in -3..3) {
                val tx = ((centerTileX + dx) % n + n) % n
                val ty = centerTileY + dy
                if (ty in 0 until n) {
                    val key = "$tileZ/$tx/$ty"
                    if (TileCacheManager.getCached(key) == null) {
                        scope.launch {
                            val loaded = TileCacheManager.loadTile(context, tileZ, tx, ty)
                            if (loaded != null) {
                                tileInvalidationTick++
                            }
                        }
                    }
                }
            }
        }
    }

    val canvasBg = MaterialTheme.colorScheme.background
    val latestCamera by rememberUpdatedState(cameraState)
    val latestOnCameraChange by rememberUpdatedState(onCameraChange)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("realtime_map_canvas")
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val cam = latestCamera
                    val newZoom = (cam.zoom + (ln(zoomChange.toDouble()) / ln(2.0)).toFloat())
                        .coerceIn(4f, 18f)
                    val currentWorld = TileCacheManager.latLngToWorldPx(
                        cam.centerLat,
                        cam.centerLng,
                        newZoom
                    )
                    val nextLatLng = TileCacheManager.worldPxToLatLng(
                        (currentWorld.x - pan.x).toDouble(),
                        (currentWorld.y - pan.y).toDouble(),
                        newZoom
                    )
                    latestOnCameraChange(
                        MapCameraState(
                            centerLat = nextLatLng.first,
                            centerLng = nextLatLng.second,
                            zoom = newZoom
                        )
                    )
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tick so Canvas redraws as tiles arrive
            val unusedTick = tileInvalidationTick
            if (unusedTick < 0) return@Canvas

            val centerWorld = TileCacheManager.latLngToWorldPx(
                cameraState.centerLat,
                cameraState.centerLng,
                cameraState.zoom
            )
            val halfW = size.width / 2f
            val halfH = size.height / 2f

            fun latLngToScreen(lat: Double, lng: Double): Offset {
                val wp = TileCacheManager.latLngToWorldPx(lat, lng, cameraState.zoom)
                return Offset(wp.x - centerWorld.x + halfW, wp.y - centerWorld.y + halfH)
            }

            // 1. Warm topographic fallback grid (visible while tiles stream or offline)
            drawWarmFallbackGrid()

            // 2. Render CartoDB Voyager raster tiles
            val zoomScale = 2.0.pow((cameraState.zoom - tileZ).toDouble()).toFloat()
            val scaledTilePx = 256f * zoomScale
            val n = 1 shl tileZ
            val centerAtTileZ = TileCacheManager.latLngToWorldPx(
                cameraState.centerLat,
                cameraState.centerLng,
                tileZ.toFloat()
            )
            val minTileX = floor((centerAtTileZ.x - halfW / zoomScale) / 256f).toInt() - 1
            val maxTileX = floor((centerAtTileZ.x + halfW / zoomScale) / 256f).toInt() + 1
            val minTileY = floor((centerAtTileZ.y - halfH / zoomScale) / 256f).toInt() - 1
            val maxTileY = floor((centerAtTileZ.y + halfH / zoomScale) / 256f).toInt() + 1

            for (txRaw in minTileX..maxTileX) {
                val tx = ((txRaw % n) + n) % n
                for (ty in minTileY..maxTileY) {
                    if (ty !in 0 until n) continue
                    val tileBmp = TileCacheManager.getCached("$tileZ/$tx/$ty") ?: continue
                    val screenLeft = (txRaw * 256f - centerAtTileZ.x) * zoomScale + halfW
                    val screenTop = (ty * 256f - centerAtTileZ.y) * zoomScale + halfH
                    drawImage(
                        image = tileBmp,
                        dstOffset = IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()),
                        dstSize = IntSize(
                            scaledTilePx.roundToInt() + 1,
                            scaledTilePx.roundToInt() + 1
                        )
                    )
                }
            }

            // 3. Draw Safe Zones
            for (zone in safeZones) {
                val pos = latLngToScreen(zone.lat, zone.lng)
                val radiusPx = TileCacheManager.metersToPixels(
                    zone.radiusMeters.toDouble(),
                    zone.lat,
                    cameraState.zoom
                ).coerceIn(18f, size.maxDimension * 0.9f)

                drawCircle(
                    color = SageTertiary.copy(alpha = 0.16f),
                    radius = radiusPx,
                    center = pos
                )
                drawCircle(
                    color = SageTertiary.copy(alpha = 0.7f),
                    radius = radiusPx,
                    center = pos,
                    style = Stroke(
                        width = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                )
                drawCircle(
                    color = SageTertiary,
                    radius = 7f,
                    center = pos
                )
                drawMapPillLabel(
                    textMeasurer = textMeasurer,
                    text = zone.name,
                    anchor = Offset(pos.x, pos.y + 18f),
                    bgColor = Color(0xFFEAF5EE),
                    textColor = Color(0xFF1E4732)
                )
            }

            // 3b. Draw Shared Moments (Special Date / Memory Pins)
            for (moment in sharedMoments) {
                val mPos = latLngToScreen(moment.lat, moment.lng)
                drawCircle(color = Color(0xFFFFE7C2), radius = 14f, center = mPos)
                drawCircle(color = Color(0xFFD48A3B), radius = 9f, center = mPos)
                drawMapPillLabel(
                    textMeasurer = textMeasurer,
                    text = "★ ${moment.title}",
                    anchor = Offset(mPos.x, mPos.y - 24f),
                    bgColor = Color(0xFFFFF3DF),
                    textColor = Color(0xFF6B3F0E)
                )
            }

            // 4. Draw Daily History Route Polyline
            if (historyPoints.isNotEmpty()) {
                val path = Path()
                historyPoints.forEachIndexed { idx, pt ->
                    val screenPt = latLngToScreen(pt.lat, pt.lng)
                    if (idx == 0) path.moveTo(screenPt.x, screenPt.y)
                    else path.lineTo(screenPt.x, screenPt.y)
                }
                if (historyPoints.size >= 2) {
                    drawPath(
                        path = path,
                        color = CoralPrimary.copy(alpha = 0.85f),
                        style = Stroke(
                            width = 7f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                historyPoints.forEachIndexed { idx, pt ->
                    val screenPt = latLngToScreen(pt.lat, pt.lng)
                    val isEndpoint = idx == 0 || idx == historyPoints.lastIndex
                    drawCircle(
                        color = Color.White,
                        radius = if (isEndpoint) 12f else 8f,
                        center = screenPt
                    )
                    drawCircle(
                        color = if (idx == historyPoints.lastIndex) CoralPrimary else RoseSecondary,
                        radius = if (isEndpoint) 8f else 5f,
                        center = screenPt
                    )
                }
            }

            // 5. Connection Arc between You and Partner
            if (myPresence?.hasCoordinates() == true && partnerPresence?.hasCoordinates() == true) {
                val p1 = latLngToScreen(myPresence.lat!!, myPresence.lng!!)
                val p2 = latLngToScreen(partnerPresence.lat!!, partnerPresence.lng!!)
                val lineColor = if (isOutsideSafeDistance) AlertTerracotta else SageTertiary
                drawLine(
                    color = lineColor.copy(alpha = 0.78f),
                    start = p1,
                    end = p2,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f))
                )
            }

            // 6. Highlighted Pin (e.g. from Chat Location Pin or History timeline selection)
            highlightedPin?.let { pin ->
                val pos = latLngToScreen(pin.lat, pin.lng)
                drawCircle(color = Color.White, radius = 15f, center = pos)
                drawCircle(color = AlertTerracotta, radius = 10f, center = pos)
                drawMapPillLabel(
                    textMeasurer = textMeasurer,
                    text = pin.label,
                    anchor = Offset(pos.x, pos.y - 42f),
                    bgColor = AlertTerracotta,
                    textColor = Color.White
                )
            }

            // 7. Partner Marker (or Fuzzy Approximate Halo)
            if (partnerPresence?.hasCoordinates() == true) {
                val pPos = latLngToScreen(partnerPresence.lat!!, partnerPresence.lng!!)
                if (partnerPresence.resolvedPrivacyMode() == PrivacyMode.APPROXIMATE) {
                    val haloPx = TileCacheManager.metersToPixels(
                        partnerPresence.privacyRadiusMeters.toDouble(),
                        partnerPresence.lat,
                        cameraState.zoom
                    ).coerceIn(36f, size.maxDimension * 0.75f)
                    drawCircle(
                        color = RoseSecondary.copy(alpha = 0.16f),
                        radius = haloPx,
                        center = pPos
                    )
                    drawCircle(
                        color = RoseSecondary.copy(alpha = 0.55f),
                        radius = haloPx,
                        center = pPos,
                        style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    )
                }
                drawCoupleBeacon(
                    center = pPos,
                    color = RoseSecondary,
                    label = partnerPresence.displayName.ifBlank { "Pasangan" },
                    initials = extractInitials(partnerPresence.displayName, "P"),
                    textMeasurer = textMeasurer
                )
            }

            // 8. My Marker (or Fuzzy Approximate Halo)
            if (myPresence?.hasCoordinates() == true) {
                val mPos = latLngToScreen(myPresence.lat!!, myPresence.lng!!)
                if (myPresence.resolvedPrivacyMode() == PrivacyMode.APPROXIMATE) {
                    val haloPx = TileCacheManager.metersToPixels(
                        myPresence.privacyRadiusMeters.toDouble(),
                        myPresence.lat,
                        cameraState.zoom
                    ).coerceIn(36f, size.maxDimension * 0.75f)
                    drawCircle(
                        color = CoralPrimary.copy(alpha = 0.15f),
                        radius = haloPx,
                        center = mPos
                    )
                    drawCircle(
                        color = CoralPrimary.copy(alpha = 0.55f),
                        radius = haloPx,
                        center = mPos,
                        style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    )
                }
                drawCoupleBeacon(
                    center = mPos,
                    color = CoralPrimary,
                    label = "Kamu",
                    initials = extractInitials(myPresence.displayName, "K"),
                    textMeasurer = textMeasurer
                )
            }
        }

        // Lightweight overlay Canvas for pulse rings only so the main tile Canvas stays idle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerWorld = TileCacheManager.latLngToWorldPx(
                cameraState.centerLat,
                cameraState.centerLng,
                cameraState.zoom
            )
            val halfW = size.width / 2f
            val halfH = size.height / 2f
            fun latLngToScreen(lat: Double, lng: Double): Offset {
                val wp = TileCacheManager.latLngToWorldPx(lat, lng, cameraState.zoom)
                return Offset(wp.x - centerWorld.x + halfW, wp.y - centerWorld.y + halfH)
            }
            highlightedPin?.let { pin ->
                val pos = latLngToScreen(pin.lat, pin.lng)
                drawCircle(
                    color = CoralPrimary.copy(alpha = 0.22f * (1f - pulseFraction)),
                    radius = 24f + pulseFraction * 36f,
                    center = pos
                )
            }
            if (partnerPresence?.hasCoordinates() == true &&
                partnerPresence.resolvedPrivacyMode() != PrivacyMode.HIDDEN
            ) {
                val pPos = latLngToScreen(partnerPresence.lat!!, partnerPresence.lng!!)
                drawCircle(
                    color = RoseSecondary.copy(alpha = 0.32f * (1f - pulseFraction)),
                    radius = 22f + pulseFraction * 38f,
                    center = pPos
                )
            }
            if (myPresence?.hasCoordinates() == true) {
                val mPos = latLngToScreen(myPresence.lat!!, myPresence.lng!!)
                drawCircle(
                    color = CoralPrimary.copy(alpha = 0.32f * (1f - pulseFraction)),
                    radius = 22f + pulseFraction * 38f,
                    center = mPos
                )
            }
        }
    }
}

private fun DrawScope.drawWarmFallbackGrid() {
    drawRect(color = WarmCreamBackground)
    val spacing = 64f
    val gridColor = WarmOutlineVariant.copy(alpha = 0.35f)
    var x = 0f
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += spacing
    }
    var y = 0f
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += spacing
    }
}

private fun DrawScope.drawCoupleBeacon(
    center: Offset,
    color: Color,
    label: String,
    initials: String,
    textMeasurer: TextMeasurer
) {
    // Soft shadow & white outer collar
    drawCircle(color = Color.Black.copy(alpha = 0.14f), radius = 25f, center = Offset(center.x, center.y + 3f))
    drawCircle(color = Color.White, radius = 23f, center = center)
    drawCircle(color = color, radius = 19f, center = center)

    val initialLayout = textMeasurer.measure(
        text = initials,
        style = TextStyle(
            fontFamily = PlusJakartaSansFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = Color.White
        )
    )
    drawText(
        textLayoutResult = initialLayout,
        topLeft = Offset(
            center.x - initialLayout.size.width / 2f,
            center.y - initialLayout.size.height / 2f
        )
    )

    drawMapPillLabel(
        textMeasurer = textMeasurer,
        text = label,
        anchor = Offset(center.x, center.y + 34f),
        bgColor = Color.White.copy(alpha = 0.94f),
        textColor = WarmEspressoOnBackground
    )
}

private fun DrawScope.drawMapPillLabel(
    textMeasurer: TextMeasurer,
    text: String,
    anchor: Offset,
    bgColor: Color,
    textColor: Color
) {
    val clean = text.take(22)
    val layout = textMeasurer.measure(
        text = clean,
        style = TextStyle(
            fontFamily = PlusJakartaSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = textColor
        )
    )
    val padX = 12f
    val padY = 5f
    val pillW = layout.size.width + padX * 2
    val pillH = layout.size.height + padY * 2
    val left = anchor.x - pillW / 2f
    val top = anchor.y - pillH / 2f

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.08f),
        topLeft = Offset(left, top + 2f),
        size = androidx.compose.ui.geometry.Size(pillW, pillH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(pillH / 2f, pillH / 2f)
    )
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(left, top),
        size = androidx.compose.ui.geometry.Size(pillW, pillH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(pillH / 2f, pillH / 2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(left + padX, top + padY)
    )
}

private fun extractInitials(name: String, fallback: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> fallback
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}
