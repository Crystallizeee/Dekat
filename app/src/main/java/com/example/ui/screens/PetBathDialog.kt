package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Shower
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.hub.CouplePetState
import com.example.hub.PetBathResult
import com.example.hub.PetBathSoapType
import com.example.hub.PetSpecies
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class BathStage(val stepNumber: Int, val label: String) {
    SCRUB(1, "Sabuni"),
    RINSE(2, "Bilas"),
    DRY(3, "Keringkan"),
    SUMMARY(4, "Selesai")
}

private data class SoapBubbleParticle(
    val id: Int,
    val nx: Float, // normalized 0..1 across stage width
    val ny: Float, // normalized 0..1 across stage height
    val radiusDp: Float,
    val phaseOffset: Float
)

@Composable
fun PetBathDialog(
    pet: CouplePetState,
    onCompleteBath: (PetBathResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val species = pet.resolvedSpecies()

    var selectedSoap by remember { mutableStateOf(PetBathSoapType.LAVENDER) }
    var stage by remember { mutableStateOf(BathStage.SCRUB) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }
    var rinseProgress by remember { mutableFloatStateOf(0f) }
    var dryProgress by remember { mutableFloatStateOf(0f) }
    var bubblesPopped by remember { mutableIntStateOf(0) }
    var isInteractingNow by remember { mutableStateOf(false) }
    var pointerNormalized by remember { mutableStateOf<Offset?>(null) }
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }
    var nextBubbleId by remember { mutableIntStateOf(1) }

    val soapBubbles = remember { mutableStateListOf<SoapBubbleParticle>() }

    // Preload transparent dog cutouts
    LaunchedEffect(species) {
        if (species == PetSpecies.DOG) {
            PetSpriteCutoutCache.preloadAllDogSprites(context)
        }
    }

    // Clear active touch pulse shortly after interaction stops
    LaunchedEffect(isInteractingNow, scrubProgress, rinseProgress, dryProgress) {
        if (isInteractingNow) {
            delay(360L)
            isInteractingNow = false
            pointerNormalized = null
        }
    }

    val infinite = rememberInfiniteTransition(label = "pet_bath_loop")
    val animTick by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bath_tick"
    )
    val showerTick by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shower_tick"
    )

    fun spawnBubblesAt(nx: Float, ny: Float, count: Int) {
        repeat(count) {
            if (soapBubbles.size >= 38) {
                soapBubbles.removeAt(0)
            }
            val jitterX = (Random.nextFloat() - 0.5f) * 0.16f
            val jitterY = (Random.nextFloat() - 0.5f) * 0.16f
            soapBubbles.add(
                SoapBubbleParticle(
                    id = nextBubbleId++,
                    nx = (nx + jitterX).coerceIn(0.24f, 0.76f),
                    ny = (ny + jitterY).coerceIn(0.22f, 0.70f),
                    radiusDp = Random.nextFloat() * 11f + 8f,
                    phaseOffset = Random.nextFloat() * 6.28f
                )
            )
        }
    }

    fun applyBathInteraction(nx: Float, ny: Float, stepDelta: Float) {
        isInteractingNow = true
        pointerNormalized = Offset(nx.coerceIn(0.1f, 0.9f), ny.coerceIn(0.1f, 0.85f))
        when (stage) {
            BathStage.SCRUB -> {
                scrubProgress = (scrubProgress + stepDelta).coerceIn(0f, 1f)
                spawnBubblesAt(nx, ny, count = if (stepDelta >= 0.15f) 5 else 2)
                bubblesPopped++
                if (scrubProgress >= 1f) {
                    stage = BathStage.RINSE
                }
            }
            BathStage.RINSE -> {
                rinseProgress = (rinseProgress + stepDelta).coerceIn(0f, 1f)
                val removeCount = if (stepDelta >= 0.15f) 6 else 2
                repeat(removeCount) {
                    if (soapBubbles.isNotEmpty()) {
                        soapBubbles.removeAt(soapBubbles.lastIndex)
                        bubblesPopped++
                    }
                }
                if (rinseProgress >= 1f) {
                    soapBubbles.clear()
                    stage = BathStage.DRY
                }
            }
            BathStage.DRY -> {
                dryProgress = (dryProgress + stepDelta).coerceIn(0f, 1f)
                if (dryProgress >= 1f) {
                    stage = BathStage.SUMMARY
                }
            }
            BathStage.SUMMARY -> Unit
        }
    }

    val bubbleTint = when (selectedSoap) {
        PetBathSoapType.LAVENDER -> Color(0xFFD8C6FF)
        PetBathSoapType.STRAWBERRY -> Color(0xFFFFC4D6)
        PetBathSoapType.OAT_HONEY -> Color(0xFFFFE5A8)
    }

    val bathExpression = when {
        stage == BathStage.SUMMARY -> PetExpression.LOVE
        stage == BathStage.RINSE && isInteractingNow -> PetExpression.PLAY
        stage == BathStage.DRY -> if (isInteractingNow) PetExpression.LOVE else PetExpression.HAPPY
        isInteractingNow -> PetExpression.LOVE
        else -> PetExpression.HAPPY
    }

    val dogSpriteRes = dogDrawableForExpression(bathExpression)
    val transparentDogBitmap by produceState<ImageBitmap?>(
        initialValue = PetSpriteCutoutCache.getCached(dogSpriteRes),
        key1 = species,
        key2 = dogSpriteRes
    ) {
        value = if (species == PetSpecies.DOG) {
            PetSpriteCutoutCache.loadTransparentSprite(context, dogSpriteRes)
        } else null
    }

    val speechText = when (stage) {
        BathStage.SCRUB -> if (isInteractingNow) "Hihi geli~ busanya wangi banget! 🫧" else "Gosok badanku pakai spons yuk! 🧽"
        BathStage.RINSE -> if (isInteractingNow) "Byuurr~ seger banget air hangatnya! 💦" else "Sekarang bilas busa pakai shower yuk! 🚿"
        BathStage.DRY -> if (isInteractingNow) "Hangat & fluffy~ buluku jadi halus! ✨" else "Keringkan & semprot parfum biar wangi! 💨"
        BathStage.SUMMARY -> "Wuff! Aku wangi & bersih 100%! ❤️"
    }

    val bonusCoins = (bubblesPopped / 6).coerceIn(0, 12).toLong()
    val totalEarnedCoins = selectedSoap.baseCoins + bonusCoins

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("pet_bath_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mandiin ${pet.name} 🛁",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (stage == BathStage.SUMMARY) {
                                "Spa selesai! ${pet.name} bersih & wangi"
                            } else {
                                "Usap langsung di atas ${pet.name} atau ketuk tombol di bawah"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pet_bath_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup sesi mandi"
                        )
                    }
                }

                // Step Indicator Row (1. Sabuni -> 2. Bilas -> 3. Keringkan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(BathStage.SCRUB, BathStage.RINSE, BathStage.DRY).forEach { step ->
                        val isDone = stage.stepNumber > step.stepNumber
                        val isActive = stage == step
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isDone -> Color(0xFFDCF5E7)
                                isActive -> Color(0xFFE0F2FE)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = when {
                                    isDone -> Color(0xFF4CAF7D)
                                    isActive -> Color(0xFF2B8CBE)
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isDone) "✓ ${step.label}" else "${step.stepNumber}. ${step.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isActive || isDone) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isDone -> Color(0xFF1F6A44)
                                        isActive -> Color(0xFF0E5A8A)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                // Soap Scent Selector (shown during Stage 1 Scrubbing)
                if (stage == BathStage.SCRUB) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PetBathSoapType.entries.forEach { soap ->
                            FilterChip(
                                selected = selectedSoap == soap,
                                onClick = { selectedSoap = soap },
                                label = { Text("${soap.emoji} ${soap.shortLabel}") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bath_soap_${soap.name.lowercase()}")
                            )
                        }
                    }
                }

                // Interactive 60fps Bathtub Stage
                val wiggleWave = sin(animTick * 2f * PI).toFloat()
                val excitedShake = if (isInteractingNow) sin(showerTick * 4f * PI).toFloat() else 0f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(274.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFFE7F5FC), Color(0xFFF3FAFD), Color(0xFFFFF7EE))
                            )
                        )
                        .onSizeChanged { stageSize = it }
                        .pointerInput(stage) {
                            detectDragGestures(
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = stageSize.width.coerceAtLeast(1).toFloat()
                                    val h = stageSize.height.coerceAtLeast(1).toFloat()
                                    applyBathInteraction(
                                        nx = change.position.x / w,
                                        ny = change.position.y / h,
                                        stepDelta = 0.022f
                                    )
                                }
                            )
                        }
                        .pointerInput(stage) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val w = stageSize.width.coerceAtLeast(1).toFloat()
                                    val h = stageSize.height.coerceAtLeast(1).toFloat()
                                    applyBathInteraction(
                                        nx = offset.x / w,
                                        ny = offset.y / h,
                                        stepDelta = 0.14f
                                    )
                                }
                            )
                        }
                        .testTag("pet_bath_stage"),
                    contentAlignment = Alignment.Center
                ) {
                    // Layer 1: Bathroom Tiles + Warm Steam + Bathtub Back Wall + Water Surface
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawBathroomBackdropAndTubBack(animTick = animTick, soapTint = bubbleTint)
                    }

                    // Layer 2: Transparent Boba inside the bathtub
                    Box(
                        modifier = Modifier
                            .size(214.dp)
                            .padding(bottom = 14.dp, top = 8.dp)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 0.85f)
                                scaleX = 1f + wiggleWave * 0.02f + abs(excitedShake) * 0.03f
                                scaleY = 1f - wiggleWave * 0.02f - abs(excitedShake) * 0.02f
                                translationX = excitedShake * 5.dp.toPx()
                                translationY = -abs(excitedShake) * 4.dp.toPx()
                                rotationZ = wiggleWave * 2.2f + excitedShake * 5.5f
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (species == PetSpecies.DOG) {
                            Crossfade(
                                targetState = transparentDogBitmap,
                                animationSpec = tween(180),
                                label = "bath_dog_expression"
                            ) { bmp ->
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "${pet.name} sedang mandi",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        } else {
                            Image(
                                painter = painterResource(id = petDrawableForSpecies(species)),
                                contentDescription = "${pet.name} sedang mandi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(164.dp)
                                    .clip(RoundedCornerShape(28.dp))
                            )
                        }
                    }

                    // Layer 3: Front Bathtub Wall + Floating Foam Rim + Bobbing Rubber Ducky + Interactive Bubbles/Shower/Dryer
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawBathtubFrontAndDucky(animTick = animTick, soapTint = bubbleTint)

                        // Soap Bubbles stuck around Boba
                        soapBubbles.forEach { b ->
                            val wobbleX = sin(animTick * 2f * PI + b.phaseOffset).toFloat() * 4.dp.toPx()
                            val wobbleY = cos(animTick * 2f * PI + b.phaseOffset).toFloat() * 3.dp.toPx()
                            val bx = b.nx * size.width + wobbleX
                            val by = b.ny * size.height + wobbleY
                            val r = b.radiusDp.dp.toPx()
                            drawCircle(
                                color = bubbleTint.copy(alpha = 0.52f),
                                radius = r,
                                center = Offset(bx, by)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = r,
                                center = Offset(bx, by),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f),
                                radius = r * 0.28f,
                                center = Offset(bx - r * 0.32f, by - r * 0.32f)
                            )
                        }

                        // Stage 2: Animated Shower Head & Warm Water Streams
                        if (stage == BathStage.RINSE) {
                            drawShowerOverlay(
                                showerTick = showerTick,
                                activeSpray = isInteractingNow || rinseProgress > 0.05f
                            )
                        }

                        // Stage 3: Warm Breeze & Golden Sparkles
                        if (stage == BathStage.DRY || stage == BathStage.SUMMARY) {
                            drawSparkleDryOverlay(
                                animTick = animTick,
                                dryIntensity = if (stage == BathStage.SUMMARY) 1f else (0.35f + dryProgress * 0.65f)
                            )
                        }

                        // Active Sponge / Touch Ripple indicator while rubbing
                        pointerNormalized?.let { pt ->
                            val px = pt.x * size.width
                            val py = pt.y * size.height
                            if (stage == BathStage.SCRUB) {
                                // Cute yellow bath sponge
                                drawRoundRect(
                                    color = Color(0xFFFFD86B),
                                    topLeft = Offset(px - 22.dp.toPx(), py - 14.dp.toPx()),
                                    size = Size(44.dp.toPx(), 28.dp.toPx()),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                )
                                drawRoundRect(
                                    color = Color(0xFFE0A82E),
                                    topLeft = Offset(px - 22.dp.toPx(), py - 14.dp.toPx()),
                                    size = Size(44.dp.toPx(), 28.dp.toPx()),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            } else if (stage == BathStage.DRY) {
                                drawCircle(
                                    color = Color(0x55FFE082),
                                    radius = 24.dp.toPx(),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }

                    // Speech Bubble at Top Center
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp, start = 14.dp, end = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xEBFFFFFF),
                            shadowElevation = 2.dp
                        ) {
                            Text(
                                text = speechText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F5D78),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Bottom Controls or Summary Card
                if (stage != BathStage.SUMMARY) {
                    val stageProgress = when (stage) {
                        BathStage.SCRUB -> scrubProgress
                        BathStage.RINSE -> rinseProgress
                        BathStage.DRY -> dryProgress
                        BathStage.SUMMARY -> 1f
                    }
                    val stageTitle = when (stage) {
                        BathStage.SCRUB -> "Busa Sabun (${selectedSoap.shortLabel})"
                        BathStage.RINSE -> "Bilas Air Hangat"
                        BathStage.DRY -> "Keringkan & Wangi"
                        BathStage.SUMMARY -> "Selesai"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stageTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${(stageProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1C7FB8)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { stageProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Color(0xFF2B96CC),
                            trackColor = Color(0xFFD9EEF8)
                        )
                    }

                    Button(
                        onClick = {
                            val rx = 0.38f + Random.nextFloat() * 0.24f
                            val ry = 0.34f + Random.nextFloat() * 0.24f
                            applyBathInteraction(rx, ry, stepDelta = 0.26f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88C7)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("pet_bath_action_button")
                    ) {
                        val icon = when (stage) {
                            BathStage.SCRUB -> Icons.Rounded.WaterDrop
                            BathStage.RINSE -> Icons.Rounded.Shower
                            BathStage.DRY -> Icons.Rounded.AutoAwesome
                            BathStage.SUMMARY -> Icons.Rounded.CheckCircle
                        }
                        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (stage) {
                                BathStage.SCRUB -> "Gosok Busa ${selectedSoap.emoji}"
                                BathStage.RINSE -> "Guyur Air Hangat 🚿"
                                BathStage.DRY -> "Keringkan & Semprot Wangi ✨"
                                BathStage.SUMMARY -> "Selesai"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    // Celebratory Bath Summary
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFEAF7FF),
                        border = BorderStroke(1.dp, Color(0xFFB5DEF5)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${pet.name} Kinclong & Wangi ${selectedSoap.shortLabel}! ✨",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF124E70),
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                BathRewardBadge(label = "Bersih", value = "100%", color = Color(0xFF1E88C7))
                                BathRewardBadge(label = "Bahagia", value = "+${selectedSoap.happinessBonus}", color = Color(0xFFD94F70))
                                BathRewardBadge(label = "Koin Cinta", value = "+$totalEarnedCoins", color = Color(0xFFC47A00))
                                BathRewardBadge(label = "XP", value = "+28", color = Color(0xFF2E7D6B))
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onCompleteBath(
                                PetBathResult(
                                    soapType = selectedSoap,
                                    bubblesPopped = bubblesPopped,
                                    bonusCoins = bonusCoins
                                )
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pet_bath_finish_button")
                    ) {
                        Icon(Icons.Rounded.MonetizationOn, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Klaim +$totalEarnedCoins Koin & Selesai", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BathRewardBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun DrawScope.drawBathroomBackdropAndTubBack(animTick: Float, soapTint: Color) {
    // Subtle pastel bathroom tiles grid
    val tileSize = 36.dp.toPx()
    val tileLine = Color(0x2294C5DE)
    var x = 0f
    while (x < size.width) {
        drawLine(tileLine, Offset(x, 0f), Offset(x, size.height * 0.72f), strokeWidth = 1.dp.toPx())
        x += tileSize
    }
    var y = 0f
    while (y < size.height * 0.72f) {
        drawLine(tileLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        y += tileSize
    }

    // Soft bathroom floor
    drawRect(
        color = Color(0xFFF2E6DA),
        topLeft = Offset(0f, size.height * 0.72f),
        size = Size(size.width, size.height * 0.28f)
    )

    // Floating ambient warm steam wisps
    for (i in 0 until 4) {
        val phase = (animTick + i * 0.25f) % 1f
        val sx = size.width * (0.22f + i * 0.19f) + sin(phase * 2f * PI).toFloat() * 8.dp.toPx()
        val sy = size.height * 0.56f - phase * 90.dp.toPx()
        val alpha = sin(phase * PI).toFloat().coerceIn(0f, 0.35f)
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = (12f + phase * 10f).dp.toPx(),
            center = Offset(sx, sy)
        )
    }

    // Back Rim of Bathtub (behind Boba)
    val tubLeft = size.width * 0.10f
    val tubWidth = size.width * 0.80f
    val tubTopY = size.height * 0.56f
    val tubHeight = size.height * 0.34f
    drawRoundRect(
        color = Color(0xFFEBF5FA),
        topLeft = Offset(tubLeft, tubTopY),
        size = Size(tubWidth, tubHeight),
        cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
    )
    // Shimmering warm bathwater interior
    drawOval(
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF8CD3F2), Color(0xFFB3E5FC), soapTint.copy(alpha = 0.7f))
        ),
        topLeft = Offset(tubLeft + 10.dp.toPx(), tubTopY + 4.dp.toPx()),
        size = Size(tubWidth - 20.dp.toPx(), 38.dp.toPx())
    )
}

private fun DrawScope.drawBathtubFrontAndDucky(animTick: Float, soapTint: Color) {
    val tubLeft = size.width * 0.09f
    val tubWidth = size.width * 0.82f
    val tubFrontY = size.height * 0.67f
    val tubFrontH = size.height * 0.25f

    // Tub shadow on bathroom floor
    drawOval(
        color = Color(0x285B463A),
        topLeft = Offset(tubLeft + 12.dp.toPx(), size.height * 0.89f),
        size = Size(tubWidth - 24.dp.toPx(), 16.dp.toPx())
    )

    // Fluffy foam mound along the water edge in front of Boba's paws
    val foamCount = 9
    for (i in 0 until foamCount) {
        val fx = tubLeft + 18.dp.toPx() + (tubWidth - 36.dp.toPx()) * (i.toFloat() / (foamCount - 1))
        val bob = sin(animTick * 2f * PI + i * 0.8f).toFloat() * 2.5.dp.toPx()
        val r = (13f + (i % 3) * 4f).dp.toPx()
        drawCircle(
            color = Color.White.copy(alpha = 0.94f),
            radius = r,
            center = Offset(fx, tubFrontY - 2.dp.toPx() + bob)
        )
        drawCircle(
            color = soapTint.copy(alpha = 0.35f),
            radius = r * 0.72f,
            center = Offset(fx + 2.dp.toPx(), tubFrontY - 4.dp.toPx() + bob)
        )
    }

    // Front White Ceramic Tub Body
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFF1F7FB), Color(0xFFDFECF4))
        ),
        topLeft = Offset(tubLeft, tubFrontY),
        size = Size(tubWidth, tubFrontH),
        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
    )
    // Glossy ceramic rim lip
    drawRoundRect(
        color = Color(0xFFFFFFFF),
        topLeft = Offset(tubLeft - 5.dp.toPx(), tubFrontY - 4.dp.toPx()),
        size = Size(tubWidth + 10.dp.toPx(), 14.dp.toPx()),
        cornerRadius = CornerRadius(50f, 50f)
    )
    drawRoundRect(
        color = Color(0xFFC5DCE8),
        topLeft = Offset(tubLeft - 5.dp.toPx(), tubFrontY - 4.dp.toPx()),
        size = Size(tubWidth + 10.dp.toPx(), 14.dp.toPx()),
        cornerRadius = CornerRadius(50f, 50f),
        style = Stroke(width = 1.5.dp.toPx())
    )

    // Cute bobbing yellow rubber ducky perched on right side of tub!
    val duckBob = sin(animTick * 2f * PI).toFloat() * 3.dp.toPx()
    val dx = tubLeft + tubWidth - 36.dp.toPx()
    val dy = tubFrontY - 12.dp.toPx() + duckBob
    // Ducky body
    drawOval(
        color = Color(0xFFFFD54F),
        topLeft = Offset(dx - 14.dp.toPx(), dy - 4.dp.toPx()),
        size = Size(28.dp.toPx(), 18.dp.toPx())
    )
    // Ducky head
    drawCircle(
        color = Color(0xFFFFD54F),
        radius = 9.dp.toPx(),
        center = Offset(dx - 5.dp.toPx(), dy - 10.dp.toPx())
    )
    // Orange beak
    drawOval(
        color = Color(0xFFFF7043),
        topLeft = Offset(dx - 18.dp.toPx(), dy - 11.dp.toPx()),
        size = Size(8.dp.toPx(), 5.dp.toPx())
    )
    // Eye
    drawCircle(
        color = Color(0xFF2D2520),
        radius = 1.8.dp.toPx(),
        center = Offset(dx - 8.dp.toPx(), dy - 12.dp.toPx())
    )
}

private fun DrawScope.drawShowerOverlay(showerTick: Float, activeSpray: Boolean) {
    // Chrome shower nozzle at top-right
    val headX = size.width * 0.78f
    val headY = size.height * 0.14f
    drawLine(
        color = Color(0xFF90A4AE),
        start = Offset(size.width * 0.94f, headY - 16.dp.toPx()),
        end = Offset(headX, headY),
        strokeWidth = 6.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawCircle(
        color = Color(0xFFB0BEC5),
        radius = 14.dp.toPx(),
        center = Offset(headX, headY)
    )

    // Flowing water droplets spraying diagonally toward Boba
    val dropCount = if (activeSpray) 18 else 10
    for (i in 0 until dropCount) {
        val lane = (i % 6) / 5f // 0..1 fan spread
        val phase = (showerTick + (i * 0.17f)) % 1f
        val startX = headX - 8.dp.toPx() + (lane - 0.5f) * 14.dp.toPx()
        val startY = headY + 8.dp.toPx()
        val targetX = size.width * (0.30f + lane * 0.36f)
        val targetY = size.height * 0.70f
        val x = startX + (targetX - startX) * phase
        val y = startY + (targetY - startY) * phase
        val alpha = sin(phase * PI).toFloat().coerceIn(0f, 0.85f)
        drawLine(
            color = Color(0xFF4FC3F7).copy(alpha = alpha),
            start = Offset(x, y),
            end = Offset(x - 6.dp.toPx(), y + 12.dp.toPx()),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSparkleDryOverlay(animTick: Float, dryIntensity: Float) {
    // Warm cozy breeze arcs + twinkling sparkle stars around Boba
    val sparkleOffsets = listOf(
        Offset(0.24f, 0.32f),
        Offset(0.76f, 0.28f),
        Offset(0.28f, 0.56f),
        Offset(0.73f, 0.54f),
        Offset(0.50f, 0.22f),
        Offset(0.40f, 0.38f)
    )
    sparkleOffsets.forEachIndexed { idx, norm ->
        val twinkle = (0.3f + 0.7f * abs(sin(animTick * 2f * PI + idx * 1.1f).toFloat())) * dryIntensity
        val cx = norm.x * size.width
        val cy = norm.y * size.height - sin(animTick * 2f * PI + idx).toFloat() * 5.dp.toPx()
        val arm = (8f + (idx % 3) * 3f).dp.toPx() * twinkle
        val starPath = Path().apply {
            moveTo(cx, cy - arm)
            quadraticTo(cx, cy, cx + arm, cy)
            quadraticTo(cx, cy, cx, cy + arm)
            quadraticTo(cx, cy, cx - arm, cy)
            quadraticTo(cx, cy, cx, cy - arm)
            close()
        }
        drawPath(
            path = starPath,
            color = Color(0xFFFFCA28).copy(alpha = twinkle.coerceIn(0f, 1f))
        )
    }
}
