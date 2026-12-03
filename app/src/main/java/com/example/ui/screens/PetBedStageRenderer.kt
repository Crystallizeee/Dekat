package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.hub.PetBedType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the back & base layers of the equipped dog bed behind the transparent dog character.
 */
fun DrawScope.drawPetBedBackLayer(
    bed: PetBedType,
    isSleepy: Boolean
) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val bedCenterY = h * 0.78f

    when (bed) {
        PetBedType.NONE -> {
            drawOval(
                color = if (isSleepy) Color(0x287E6AA8) else Color(0x26D49B72),
                topLeft = Offset(x = w * 0.16f, y = h * 0.72f),
                size = Size(width = w * 0.68f, height = h * 0.22f)
            )
        }

        PetBedType.KNIT_RUG -> {
            val rugW = w * 0.78f
            val rugH = h * 0.27f
            val left = cx - rugW / 2f
            val top = bedCenterY - rugH * 0.44f
            // Soft floor drop shadow
            drawOval(
                color = Color(0x224A3428),
                topLeft = Offset(left + 2.dp.toPx(), top + 5.dp.toPx()),
                size = Size(rugW, rugH)
            )
            // Outer warm braided knit oval
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF3E2CE), Color(0xFFE2C4A4))
                ),
                topLeft = Offset(left, top),
                size = Size(rugW, rugH)
            )
            drawOval(
                color = Color(0xFF9C7250),
                topLeft = Offset(left, top),
                size = Size(rugW, rugH),
                style = Stroke(width = 2.dp.toPx())
            )
            // Inner knit rings
            drawOval(
                color = Color(0xFFD0A982),
                topLeft = Offset(left + 12.dp.toPx(), top + 8.dp.toPx()),
                size = Size(rugW - 24.dp.toPx(), rugH - 16.dp.toPx()),
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawOval(
                color = Color(0xFFC5966B),
                topLeft = Offset(left + 26.dp.toPx(), top + 16.dp.toPx()),
                size = Size(rugW - 52.dp.toPx(), rugH - 32.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx())
            )
            // Cute braided tassels at left & right ends
            val tasselY = top + rugH * 0.52f
            listOf(left - 5.dp.toPx(), left + rugW + 5.dp.toPx()).forEach { tx ->
                drawCircle(color = Color(0xFFD88B68), radius = 5.dp.toPx(), center = Offset(tx, tasselY))
                drawCircle(color = Color(0xFF8C5A3C), radius = 5.dp.toPx(), center = Offset(tx, tasselY), style = Stroke(1.3.dp.toPx()))
            }
        }

        PetBedType.DONUT_PLUSH -> {
            val bedW = w * 0.80f
            val bedH = h * 0.34f
            val left = cx - bedW / 2f
            val top = bedCenterY - bedH * 0.55f
            // Floor drop shadow
            drawOval(
                color = Color(0x284A3428),
                topLeft = Offset(left, top + 8.dp.toPx()),
                size = Size(bedW, bedH)
            )
            // Fluffy coral-peach outer donut bolster
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFC2AE), Color(0xFFE78E74))
                ),
                topLeft = Offset(left, top),
                size = Size(bedW, bedH)
            )
            // Scalloped puffy highlight tufts along top back rim
            for (i in -3..3) {
                val angle = (-90.0 + i * 24.0) * PI / 180.0
                val px = cx + (cos(angle) * bedW * 0.40f).toFloat()
                val py = top + bedH * 0.44f + (sin(angle) * bedH * 0.34f).toFloat()
                drawCircle(
                    color = Color(0xFFFFD5C6),
                    radius = 16.dp.toPx(),
                    center = Offset(px, py)
                )
            }
            drawOval(
                color = Color(0xFF9E5641),
                topLeft = Offset(left, top),
                size = Size(bedW, bedH),
                style = Stroke(width = 2.dp.toPx())
            )
            // Soft sunken cream inner cushion well
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF2E6), Color(0xFFF2D4BE)),
                    center = Offset(cx, top + bedH * 0.56f),
                    radius = bedW * 0.38f
                ),
                topLeft = Offset(left + bedW * 0.14f, top + bedH * 0.22f),
                size = Size(bedW * 0.72f, bedH * 0.58f)
            )
        }

        PetBedType.CLOUD_PILLOW -> {
            val bedW = w * 0.82f
            val bedH = h * 0.33f
            val cy = bedCenterY - 4.dp.toPx()
            // Soft sky-tinted floor shadow
            drawOval(
                color = Color(0x2456698A),
                topLeft = Offset(cx - bedW * 0.47f, cy - bedH * 0.35f + 10.dp.toPx()),
                size = Size(bedW * 0.94f, bedH * 0.88f)
            )
            // Back cloud puffs
            val puffOffsets = listOf(
                Triple(-0.34f, -0.05f, 26f),
                Triple(-0.20f, -0.22f, 30f),
                Triple(0.0f, -0.28f, 34f),
                Triple(0.20f, -0.22f, 30f),
                Triple(0.34f, -0.05f, 26f),
                Triple(-0.24f, 0.14f, 26f),
                Triple(0.0f, 0.18f, 29f),
                Triple(0.24f, 0.14f, 26f)
            )
            puffOffsets.forEach { (ox, oy, r) ->
                drawCircle(
                    color = Color(0xFFD5E6F7),
                    radius = (r + 2.5f).dp.toPx(),
                    center = Offset(cx + ox * bedW, cy + oy * bedH)
                )
            }
            puffOffsets.forEach { (ox, oy, r) ->
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFFFFF), Color(0xFFF0F6FC))
                    ),
                    radius = r.dp.toPx(),
                    center = Offset(cx + ox * bedW, cy + oy * bedH)
                )
            }
            // Inner creamy cloud pillow center
            drawOval(
                color = Color(0xFFE7F0FA),
                topLeft = Offset(cx - bedW * 0.34f, cy - bedH * 0.22f),
                size = Size(bedW * 0.68f, bedH * 0.46f)
            )
        }

        PetBedType.WOODEN_CRIB -> {
            val cribW = w * 0.78f
            val left = cx - cribW / 2f
            val baseY = h * 0.60f
            val cribH = h * 0.29f

            // Ground shadow
            drawOval(
                color = Color(0x284A3428),
                topLeft = Offset(left - 4.dp.toPx(), baseY + cribH - 12.dp.toPx()),
                size = Size(cribW + 8.dp.toPx(), 20.dp.toPx())
            )
            // Back oak headboard panel
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFC88F5C), Color(0xFFA66E3F))
                ),
                topLeft = Offset(left + 6.dp.toPx(), baseY - 14.dp.toPx()),
                size = Size(cribW - 12.dp.toPx(), cribH * 0.66f),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF6B4223),
                topLeft = Offset(left + 6.dp.toPx(), baseY - 14.dp.toPx()),
                size = Size(cribW - 12.dp.toPx(), cribH * 0.66f),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(2.dp.toPx())
            )
            // Cozy terracotta-cream quilted mattress inside
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFF1E2), Color(0xFFF6C6A8))
                ),
                topLeft = Offset(left + 12.dp.toPx(), baseY + 12.dp.toPx()),
                size = Size(cribW - 24.dp.toPx(), cribH * 0.58f),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
            )
            // Cute mini throw pillow on the left corner
            drawOval(
                color = Color(0xFFE07A5F),
                topLeft = Offset(left + 16.dp.toPx(), baseY + 8.dp.toPx()),
                size = Size(34.dp.toPx(), 22.dp.toPx())
            )
            drawOval(
                color = Color(0xFF8C4330),
                topLeft = Offset(left + 16.dp.toPx(), baseY + 8.dp.toPx()),
                size = Size(34.dp.toPx(), 22.dp.toPx()),
                style = Stroke(1.4.dp.toPx())
            )
            // Short oak legs
            val legW = 12.dp.toPx()
            val legH = 14.dp.toPx()
            listOf(left + 14.dp.toPx(), left + cribW - 14.dp.toPx() - legW).forEach { lx ->
                drawRoundRect(
                    color = Color(0xFF8B572E),
                    topLeft = Offset(lx, baseY + cribH - 12.dp.toPx()),
                    size = Size(legW, legH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }

        PetBedType.ROYAL_CANOPY -> {
            val bedW = w * 0.82f
            val left = cx - bedW / 2f
            val archTop = h * 0.44f
            val baseBottom = h * 0.89f

            // Regal drop shadow
            drawOval(
                color = Color(0x2E4A2535),
                topLeft = Offset(left, baseBottom - 16.dp.toPx()),
                size = Size(bedW, 24.dp.toPx())
            )
            // Royal arched velvet backrest behind Boba
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFB33B5E), Color(0xFF7D2240))
                ),
                topLeft = Offset(left + bedW * 0.10f, archTop),
                size = Size(bedW * 0.80f, baseBottom - archTop - 16.dp.toPx()),
                cornerRadius = CornerRadius(44.dp.toPx(), 44.dp.toPx())
            )
            // Gold frame border on backrest
            drawRoundRect(
                color = Color(0xFFE8B954),
                topLeft = Offset(left + bedW * 0.10f, archTop),
                size = Size(bedW * 0.80f, baseBottom - archTop - 16.dp.toPx()),
                cornerRadius = CornerRadius(44.dp.toPx(), 44.dp.toPx()),
                style = Stroke(3.dp.toPx())
            )
            // Miniature Golden Crown Crest on top center of backrest
            val crownY = archTop + 2.dp.toPx()
            val crownPath = Path().apply {
                moveTo(cx - 14.dp.toPx(), crownY + 4.dp.toPx())
                lineTo(cx - 16.dp.toPx(), crownY - 9.dp.toPx())
                lineTo(cx - 6.dp.toPx(), crownY - 2.dp.toPx())
                lineTo(cx, crownY - 13.dp.toPx())
                lineTo(cx + 6.dp.toPx(), crownY - 2.dp.toPx())
                lineTo(cx + 16.dp.toPx(), crownY - 9.dp.toPx())
                lineTo(cx + 14.dp.toPx(), crownY + 4.dp.toPx())
                close()
            }
            drawPath(crownPath, color = Color(0xFFF5C85B))
            drawPath(crownPath, color = Color(0xFF9A6F18), style = Stroke(1.4.dp.toPx()))
            // Deep plush velvet oval cushion base
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFC94A6D), Color(0xFF8B2645))
                ),
                topLeft = Offset(left, baseBottom - 62.dp.toPx()),
                size = Size(bedW, 60.dp.toPx())
            )
            drawOval(
                color = Color(0xFFE8B954),
                topLeft = Offset(left, baseBottom - 62.dp.toPx()),
                size = Size(bedW, 60.dp.toPx()),
                style = Stroke(2.4.dp.toPx())
            )
            // Gold corner tassels
            listOf(left + 4.dp.toPx(), left + bedW - 4.dp.toPx()).forEach { tx ->
                drawCircle(color = Color(0xFFF5C85B), radius = 6.dp.toPx(), center = Offset(tx, baseBottom - 28.dp.toPx()))
                drawCircle(color = Color(0xFF9A6F18), radius = 6.dp.toPx(), center = Offset(tx, baseBottom - 28.dp.toPx()), style = Stroke(1.3.dp.toPx()))
            }
        }
    }
}

/**
 * Draws the subtle front rim lip in front of the bottom of the dog's paws so the dog
 * genuinely looks snuggled INSIDE its bed rather than pasted flat on top.
 */
fun DrawScope.drawPetBedFrontRim(bed: PetBedType) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    when (bed) {
        PetBedType.NONE, PetBedType.KNIT_RUG -> Unit

        PetBedType.DONUT_PLUSH -> {
            val rimW = w * 0.72f
            val rimTop = h * 0.79f
            val path = Path().apply {
                moveTo(cx - rimW * 0.48f, rimTop)
                quadraticTo(cx, rimTop + 26.dp.toPx(), cx + rimW * 0.48f, rimTop)
            }
            drawPath(
                path = path,
                color = Color(0xFFE99379),
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = Color(0xFFFFCEBD),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        PetBedType.CLOUD_PILLOW -> {
            val rimY = h * 0.855f
            listOf(-0.24f, -0.09f, 0.09f, 0.24f).forEach { ox ->
                drawCircle(
                    color = Color(0xFFFFFFFF),
                    radius = 12.dp.toPx(),
                    center = Offset(cx + ox * w, rimY)
                )
                drawCircle(
                    color = Color(0xFFD5E6F7),
                    radius = 12.dp.toPx(),
                    center = Offset(cx + ox * w, rimY),
                    style = Stroke(1.4.dp.toPx())
                )
            }
        }

        PetBedType.WOODEN_CRIB -> {
            val cribW = w * 0.78f
            val left = cx - cribW / 2f
            val railY = h * 0.80f
            // Front oak rail framing Boba's paws cleanly
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFD19A66), Color(0xFFA86F3E))
                ),
                topLeft = Offset(left + 4.dp.toPx(), railY),
                size = Size(cribW - 8.dp.toPx(), 18.dp.toPx()),
                cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF6B4223),
                topLeft = Offset(left + 4.dp.toPx(), railY),
                size = Size(cribW - 8.dp.toPx(), 18.dp.toPx()),
                cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                style = Stroke(1.8.dp.toPx())
            )
            // Little cream dog-bone crest on front rail
            drawRoundRect(
                color = Color(0xFFFFF4E3),
                topLeft = Offset(cx - 10.dp.toPx(), railY + 6.dp.toPx()),
                size = Size(20.dp.toPx(), 6.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            listOf(-10f, 10f).forEach { dx ->
                drawCircle(Color(0xFFFFF4E3), 3.6.dp.toPx(), Offset(cx + dx.dp.toPx(), railY + 7.dp.toPx()))
                drawCircle(Color(0xFFFFF4E3), 3.6.dp.toPx(), Offset(cx + dx.dp.toPx(), railY + 11.dp.toPx()))
            }
        }

        PetBedType.ROYAL_CANOPY -> {
            val rimW = w * 0.72f
            val rimTop = h * 0.81f
            val path = Path().apply {
                moveTo(cx - rimW * 0.46f, rimTop)
                quadraticTo(cx, rimTop + 22.dp.toPx(), cx + rimW * 0.46f, rimTop)
            }
            drawPath(
                path = path,
                color = Color(0xFF9C2C4E),
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = Color(0xFFE8B954),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Miniature preview widget of any dog bed used inside Toko Kasur Boba cards.
 */
@Composable
fun PetBedMiniPreview(
    bed: PetBedType,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(72.dp)) {
        drawPetBedBackLayer(bed = bed, isSleepy = false)
        drawPetBedFrontRim(bed = bed)
    }
}
