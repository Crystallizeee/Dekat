package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hub.CouplePetState
import com.example.hub.PetSpecies
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class PetReactionType {
    NONE,
    FEED,
    PET,
    PLAY,
    REST,
    HUNGRY_POUT,
    HAPPY_WAVE,
    NEW_BED,
    BATH
}

enum class PetExpression(val label: String, val emoji: String) {
    HAPPY("Ceria", "😊"),
    LOVE("Manja", "🥰"),
    EAT("Lahap", "🦴"),
    PLAY("Main", "🎾"),
    SLEEP("Tidur", "😴"),
    HUNGRY("Lapar", "🥺")
}

@DrawableRes
fun dogDrawableForExpression(expression: PetExpression): Int = when (expression) {
    PetExpression.HAPPY -> R.drawable.img_dog_sprite_happy_1796281353954
    PetExpression.EAT -> R.drawable.img_dog_sprite_eat_1796281466046
    PetExpression.LOVE -> R.drawable.img_dog_sprite_love_1796281465255
    PetExpression.PLAY -> R.drawable.img_dog_sprite_play_1796281466752
    PetExpression.SLEEP -> R.drawable.img_dog_sprite_sleep_1796281468284
    PetExpression.HUNGRY -> R.drawable.img_dog_sprite_hungry_1796281469228
}

@Composable
fun AnimatedCouplePetStage(
    pet: CouplePetState,
    activeReaction: PetReactionType,
    reactionNonce: Int,
    pinnedExpression: PetExpression?,
    enabled: Boolean,
    onTapPet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val species = pet.resolvedSpecies()

    // Preload all 6 transparent dog expression cutouts in the background for 0ms instant switching
    LaunchedEffect(species) {
        if (species == PetSpecies.DOG) {
            PetSpriteCutoutCache.preloadAllDogSprites(context)
        }
    }

    // Action burst progress (0f -> 1f over ~2.4 seconds on FEED / PET / PLAY / REST / Expression preview)
    val reactionProgress = remember { Animatable(1f) }
    var currentSpeech by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reactionNonce) {
        if (reactionNonce == 0 || activeReaction == PetReactionType.NONE) return@LaunchedEffect
        currentSpeech = when (activeReaction) {
            PetReactionType.FEED -> when (species) {
                PetSpecies.DOG -> "Kriuk kriuk~ Biskuit tulang enak banget! 🦴"
                PetSpecies.CAT -> "Nyam nyam~ Ikan enak! 🐟"
                PetSpecies.BUNNY -> "Kres kres~ Wortel segar! 🥕"
            }
            PetReactionType.PET -> when (species) {
                PetSpecies.DOG -> "Wuff~ Enak banget dielus kalian! ❤️"
                PetSpecies.CAT -> "Purrrr~ Enak banget dielus ❤️"
                PetSpecies.BUNNY -> "Hihi geli tapi nyaman~ ❤️"
            }
            PetReactionType.PLAY -> when (species) {
                PetSpecies.DOG -> "Guk guk! Lempar bolanya dong!! 🎾"
                else -> "Yeay! Main bareng seru!! ✨"
            }
            PetReactionType.REST -> "Zzz… Bobok manis dulu 🌙"
            PetReactionType.HUNGRY_POUT -> "Guk… perutku keroncongan nih 🥺"
            PetReactionType.HAPPY_WAVE -> "Wuff! Seneng banget bareng kalian! 😊"
            PetReactionType.NEW_BED -> "Yeay! Kasur baru empuk banget~ 🛏️✨"
            PetReactionType.BATH -> "Wangi banget! Buluku bersih & kinclong~ 🛁✨"
            PetReactionType.NONE -> null
        }
        reactionProgress.snapTo(0f)
        reactionProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
        )
        delay(350L)
        currentSpeech = null
    }

    val p = reactionProgress.value
    val isReacting = p < 0.999f && activeReaction != PetReactionType.NONE

    // Resolve live expression (Reaction > Pinned Preview > Live Pet Mood)
    val activeExpression: PetExpression = when {
        isReacting && activeReaction == PetReactionType.FEED -> PetExpression.EAT
        isReacting && activeReaction == PetReactionType.PET -> PetExpression.LOVE
        isReacting && activeReaction == PetReactionType.PLAY -> PetExpression.PLAY
        isReacting && activeReaction == PetReactionType.REST -> PetExpression.SLEEP
        isReacting && activeReaction == PetReactionType.HUNGRY_POUT -> PetExpression.HUNGRY
        isReacting && activeReaction == PetReactionType.HAPPY_WAVE -> PetExpression.HAPPY
        isReacting && activeReaction == PetReactionType.NEW_BED -> PetExpression.LOVE
        isReacting && activeReaction == PetReactionType.BATH -> PetExpression.LOVE
        pinnedExpression != null -> pinnedExpression
        pet.hunger < 35L -> PetExpression.HUNGRY
        pet.energy < 30L -> PetExpression.SLEEP
        else -> PetExpression.HAPPY
    }

    val isHungryVisual = activeExpression == PetExpression.HUNGRY
    val isSleepyVisual = activeExpression == PetExpression.SLEEP
    val isLoveVisual = activeExpression == PetExpression.LOVE
    val isPlayVisual = activeExpression == PetExpression.PLAY
    val isSuperHappy = pet.happiness >= 80L && activeExpression == PetExpression.HAPPY

    // Continuous idle loop (60fps breathing, sway, ambient mood particles)
    val infinite = rememberInfiniteTransition(label = "pet_idle_loop")
    val idleCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSleepyVisual -> 3400
                    isHungryVisual -> 1150
                    isPlayVisual -> 1350
                    else -> 2200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "idle_cycle"
    )

    val idleWave = sin(idleCycle * 2f * PI).toFloat()

    // Compute live squash-and-stretch, jump height, and tilt angle based on active reaction or expression
    val (scaleX, scaleY, offsetYDp, offsetXDp, rotationDeg) = when {
        isReacting && activeReaction == PetReactionType.FEED -> {
            val chew = sin(p * 12f * PI).toFloat()
            val sx = 1f + chew * 0.06f
            val sy = 1f - chew * 0.055f
            val bob = -abs(chew) * 4f
            TransformValues(sx, sy, bob, 0f, chew * 3f)
        }
        isReacting && activeReaction == PetReactionType.PET -> {
            val sway = sin(p * 6f * PI).toFloat()
            val sx = 1.035f + abs(sway) * 0.025f
            val sy = 0.975f + (1f - abs(sway)) * 0.035f
            TransformValues(sx, sy, -3f, sway * 4f, sway * 6.5f)
        }
        isReacting && activeReaction == PetReactionType.PLAY -> {
            val hopPhase = (p * 3f) % 1f
            val hopArc = sin(hopPhase * PI).toFloat()
            val sx = 1f - hopArc * 0.055f + (if (hopArc < 0.15f) 0.065f else 0f)
            val sy = 1f + hopArc * 0.085f - (if (hopArc < 0.15f) 0.065f else 0f)
            val rot = sin(p * 6f * PI).toFloat() * 8f
            TransformValues(sx, sy, -hopArc * 30f, sin(p * 3f * PI).toFloat() * 10f, rot)
        }
        isReacting && activeReaction == PetReactionType.REST -> {
            val settle = sin(p * PI).toFloat()
            val breath = sin(p * 4f * PI).toFloat()
            TransformValues(
                1f + settle * 0.045f + breath * 0.022f,
                1f - settle * 0.055f - breath * 0.022f,
                settle * 7f,
                0f,
                -2f * settle
            )
        }
        isReacting && activeReaction == PetReactionType.HUNGRY_POUT -> {
            val shiver = sin(p * 14f * PI).toFloat()
            TransformValues(0.99f, 0.965f, 2f, shiver * 3f, shiver * 2.5f)
        }
        isReacting && activeReaction == PetReactionType.HAPPY_WAVE -> {
            val bounce = abs(sin(p * 4f * PI).toFloat())
            TransformValues(1f - bounce * 0.03f, 1f + bounce * 0.05f, -bounce * 14f, 0f, sin(p * 4f * PI).toFloat() * 5f)
        }
        isReacting && (activeReaction == PetReactionType.NEW_BED || activeReaction == PetReactionType.BATH) -> {
            val wiggle = sin(p * 6f * PI).toFloat()
            val hop = abs(sin(p * 3f * PI).toFloat())
            TransformValues(1.03f + hop * 0.02f, 0.97f + hop * 0.04f, -hop * 10f, wiggle * 4f, wiggle * 6f)
        }
        isHungryVisual -> {
            val shiver = sin(idleCycle * 8f * PI).toFloat()
            TransformValues(1f, 0.97f + idleWave * 0.018f, 2f, shiver * 2.2f, shiver * 1.8f)
        }
        isSleepyVisual -> {
            TransformValues(1f + idleWave * 0.032f, 0.965f - idleWave * 0.028f, 5f, 0f, -1.5f + idleWave * 1.2f)
        }
        isLoveVisual -> {
            TransformValues(1.02f + abs(idleWave) * 0.02f, 0.99f - abs(idleWave) * 0.015f, -2f, idleWave * 3f, idleWave * 4.5f)
        }
        isPlayVisual -> {
            val hop = abs(idleWave)
            TransformValues(1f - hop * 0.025f, 1f + hop * 0.045f, -hop * 10f, 0f, idleWave * 4.5f)
        }
        isSuperHappy -> {
            val hop = abs(idleWave)
            TransformValues(1f - hop * 0.018f, 1f + hop * 0.03f, -hop * 6f, 0f, idleWave * 3f)
        }
        else -> {
            TransformValues(1f + idleWave * 0.02f, 1f - idleWave * 0.02f, -idleWave * 2f, 0f, idleWave * 1.8f)
        }
    }

    val stageBgBrush = when (activeExpression) {
        PetExpression.SLEEP -> Brush.verticalGradient(
            colors = listOf(Color(0xFFF0EBF9), Color(0xFFF6F1FA), Color(0xFFECE3F2))
        )
        PetExpression.PLAY -> Brush.verticalGradient(
            colors = listOf(Color(0xFFFFF8E8), Color(0xFFFFF4E3), Color(0xFFF9E9D5))
        )
        PetExpression.LOVE -> Brush.verticalGradient(
            colors = listOf(Color(0xFFFFF2F4), Color(0xFFFFECE9), Color(0xFFF8E0DC))
        )
        PetExpression.HUNGRY -> Brush.verticalGradient(
            colors = listOf(Color(0xFFF8F3EE), Color(0xFFF3ECE6), Color(0xFFEBE1D8))
        )
        else -> Brush.verticalGradient(
            colors = listOf(Color(0xFFFFFAF4), Color(0xFFFFF4EA), Color(0xFFF7E9DC))
        )
    }

    val dogSpriteRes = dogDrawableForExpression(activeExpression)
    val transparentDogBitmap by produceState<ImageBitmap?>(
        initialValue = PetSpriteCutoutCache.getCached(dogSpriteRes),
        key1 = species,
        key2 = dogSpriteRes
    ) {
        if (species == PetSpecies.DOG) {
            value = PetSpriteCutoutCache.loadTransparentSprite(context, dogSpriteRes)
        } else {
            value = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(268.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(stageBgBrush)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapPet
            )
            .testTag("pet_avatar_hero"),
        contentAlignment = Alignment.Center
    ) {
        val equippedBed = pet.resolvedEquippedBed()

        // 1. Equipped Dog Bed Back Layer + Dynamic Ground Contact Shadow behind Boba
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPetBedBackLayer(bed = equippedBed, isSleepy = isSleepyVisual)

            // Dynamic Ground Shadow (shrinks when dog jumps up, widens when dog sleeps!)
            val baseWidthFactor = if (isSleepyVisual) 0.56f else 0.42f
            val jumpFactor = (1f + offsetYDp / 52f).coerceIn(0.42f, 1.15f)
            val shadowWidth = size.width * baseWidthFactor * jumpFactor
            val shadowHeight = 16.dp.toPx() * jumpFactor
            drawOval(
                color = Color(0x305B3C2D),
                topLeft = Offset(
                    x = (size.width - shadowWidth) / 2f + offsetXDp.dp.toPx() * 0.45f,
                    y = size.height * 0.835f - shadowHeight / 2f
                ),
                size = Size(shadowWidth, shadowHeight)
            )
        }

        // 2. Background-Free Transparent Animated Character (bottom-anchored so breathing & jumps look 100% natural!)
        Box(
            modifier = Modifier
                .size(234.dp)
                .padding(bottom = if (equippedBed != com.example.hub.PetBedType.NONE) 10.dp else 0.dp, top = 4.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.84f)
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    translationX = offsetXDp.dp.toPx()
                    translationY = offsetYDp.dp.toPx()
                    rotationZ = rotationDeg
                },
            contentAlignment = Alignment.Center
        ) {
            if (species == PetSpecies.DOG) {
                Crossfade(
                    targetState = transparentDogBitmap,
                    animationSpec = tween(durationMillis = 200),
                    label = "pet_transparent_expression_crossfade"
                ) { spriteBmp ->
                    if (spriteBmp != null) {
                        Image(
                            bitmap = spriteBmp,
                            contentDescription = "${pet.name} ekspresi ${activeExpression.label}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                Image(
                    painter = painterResource(id = petDrawableForSpecies(species)),
                    contentDescription = "${pet.name} ${species.label}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(188.dp)
                        .clip(RoundedCornerShape(30.dp))
                )
            }
        }

        // 3. Front Rim of Dog Bed (over bottom paws so Boba looks genuinely snuggled INSIDE the bed!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPetBedFrontRim(bed = equippedBed)
        }

        // Context-Aware Particle Overlay Canvas (Hearts, Food treats, Bouncing Ball, Zzzs, Sparkles)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f

            if (isReacting) {
                when (activeReaction) {
                    PetReactionType.PET -> {
                        val heartSeeds = listOf(-0.28f, -0.14f, 0.0f, 0.15f, 0.29f, -0.05f)
                        heartSeeds.forEachIndexed { idx, xSpread ->
                            val localP = ((p - idx * 0.07f) / 0.65f).coerceIn(0f, 1f)
                            if (localP > 0f && localP < 1f) {
                                val alpha = (1f - localP).coerceIn(0f, 1f)
                                val hx = cx + xSpread * size.width + sin(localP * 4f * PI + idx).toFloat() * 14f
                                val hy = cy + 16.dp.toPx() - localP * 118.dp.toPx()
                                val heartSize = (13f + (idx % 3) * 4f).dp.toPx() * (0.7f + 0.3f * sin(localP * PI).toFloat())
                                drawMiniHeart(
                                    center = Offset(hx, hy),
                                    size = heartSize,
                                    color = if (idx % 2 == 0) Color(0xFFE0576E).copy(alpha = alpha)
                                    else Color(0xFFFF8A7A).copy(alpha = alpha)
                                )
                            }
                        }
                    }

                    PetReactionType.FEED -> {
                        val treatEmoji = when (species) {
                            PetSpecies.DOG -> "🦴"
                            PetSpecies.CAT -> "🐟"
                            PetSpecies.BUNNY -> "🥕"
                        }
                        for (i in 0 until 4) {
                            val localP = ((p - i * 0.14f) / 0.45f).coerceIn(0f, 1f)
                            if (localP > 0f && localP < 1f) {
                                val startX = if (i % 2 == 0) cx - 98.dp.toPx() else cx + 98.dp.toPx()
                                val startY = cy - 46.dp.toPx()
                                val tx = startX + (cx - startX) * localP
                                val ty = startY + (cy + 12.dp.toPx() - startY) * localP - sin(localP * PI).toFloat() * 44.dp.toPx()
                                val alpha = if (localP > 0.8f) ((1f - localP) / 0.2f) else 1f
                                drawEmojiParticle(treatEmoji, tx, ty, 24.dp.toPx(), alpha)
                            }
                        }
                    }

                    PetReactionType.PLAY -> {
                        val ballX = cx + cos(p * 3f * PI).toFloat() * 96.dp.toPx()
                        val ballY = cy - abs(sin(p * 3f * PI).toFloat()) * 80.dp.toPx() + 18.dp.toPx()
                        val ballAlpha = if (p > 0.85f) (1f - p) / 0.15f else 1f
                        drawCircle(
                            color = Color(0xFFE07A5F).copy(alpha = ballAlpha),
                            radius = 12.dp.toPx(),
                            center = Offset(ballX, ballY)
                        )
                        drawCircle(
                            color = Color(0xFFFFE5A0).copy(alpha = ballAlpha),
                            radius = 4.dp.toPx(),
                            center = Offset(ballX - 3.dp.toPx(), ballY - 3.dp.toPx())
                        )
                        for (i in 0 until 5) {
                            val angle = (i * 72f + p * 180f) * PI / 180.0
                            val dist = (44f + p * 68f).dp.toPx()
                            val sx = cx + (cos(angle) * dist).toFloat()
                            val sy = cy - 10.dp.toPx() + (sin(angle) * dist * 0.7f).toFloat()
                            drawEmojiParticle("✨", sx, sy, 18.dp.toPx(), (1f - p).coerceIn(0f, 1f))
                        }
                    }

                    PetReactionType.REST -> {
                        for (i in 0 until 3) {
                            val localP = ((p - i * 0.2f) / 0.6f).coerceIn(0f, 1f)
                            if (localP > 0f && localP < 1f) {
                                val zx = cx + 48.dp.toPx() + localP * 28.dp.toPx() + sin(localP * 3f * PI).toFloat() * 8f
                                val zy = cy - 22.dp.toPx() - localP * 76.dp.toPx()
                                val zAlpha = sin(localP * PI).toFloat().coerceIn(0f, 1f)
                                drawEmojiParticle(if (i == 0) "Z" else "z", zx, zy, (22 - i * 3).dp.toPx(), zAlpha, Color(0xFF6B5B95))
                            }
                        }
                    }

                    PetReactionType.HUNGRY_POUT -> {
                        val bob = sin(p * 6f * PI).toFloat() * 6.dp.toPx()
                        drawEmojiParticle("🍽️", cx + 82.dp.toPx(), cy - 54.dp.toPx() + bob, 22.dp.toPx(), (1f - p * 0.3f).coerceIn(0f, 1f))
                    }

                    PetReactionType.HAPPY_WAVE, PetReactionType.NEW_BED -> {
                        for (i in 0 until 5) {
                            val angle = (i * 72f + p * 140f) * PI / 180.0
                            val dist = (52f + p * 54f).dp.toPx()
                            val sx = cx + (cos(angle) * dist).toFloat()
                            val sy = cy - 12.dp.toPx() + (sin(angle) * dist * 0.65f).toFloat()
                            drawEmojiParticle("✨", sx, sy, 18.dp.toPx(), (1f - p).coerceIn(0f, 1f))
                        }
                    }

                    PetReactionType.BATH -> {
                        val bubbleSeeds = listOf(-0.30f, -0.16f, 0.0f, 0.16f, 0.28f, -0.08f)
                        bubbleSeeds.forEachIndexed { idx, xSpread ->
                            val localP = ((p - idx * 0.06f) / 0.72f).coerceIn(0f, 1f)
                            if (localP > 0f && localP < 1f) {
                                val alpha = (1f - localP).coerceIn(0f, 1f)
                                val bx = cx + xSpread * size.width + sin(localP * 4f * PI + idx).toFloat() * 12f
                                val by = cy + 28.dp.toPx() - localP * 126.dp.toPx()
                                val radius = (8f + (idx % 3) * 4f).dp.toPx()
                                drawCircle(
                                    color = Color(0xFF81D4FA).copy(alpha = alpha * 0.55f),
                                    radius = radius,
                                    center = Offset(bx, by)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = alpha * 0.9f),
                                    radius = radius * 0.35f,
                                    center = Offset(bx - radius * 0.3f, by - radius * 0.3f)
                                )
                            }
                        }
                        for (i in 0 until 4) {
                            val angle = (i * 90f + p * 120f) * PI / 180.0
                            val dist = (56f + p * 44f).dp.toPx()
                            val sx = cx + (cos(angle) * dist).toFloat()
                            val sy = cy - 16.dp.toPx() + (sin(angle) * dist * 0.65f).toFloat()
                            drawEmojiParticle("✨", sx, sy, 18.dp.toPx(), (1f - p).coerceIn(0f, 1f))
                        }
                    }

                    PetReactionType.NONE -> Unit
                }
            } else {
                // Continuous ambient mood particles when idle
                when {
                    isSleepyVisual -> {
                        for (i in 0 until 2) {
                            val phase = (idleCycle + i * 0.5f) % 1f
                            val zx = cx + 54.dp.toPx() + phase * 24.dp.toPx()
                            val zy = cy - 26.dp.toPx() - phase * 62.dp.toPx()
                            val alpha = sin(phase * PI).toFloat().coerceIn(0f, 0.85f)
                            drawEmojiParticle(if (i == 0) "Z" else "z", zx, zy, (20 - i * 4).dp.toPx(), alpha, Color(0xFF6B5B95))
                        }
                    }
                    isHungryVisual -> {
                        val bob = sin(idleCycle * 2f * PI).toFloat() * 5.dp.toPx()
                        drawEmojiParticle("🍽️", cx + 82.dp.toPx(), cy - 58.dp.toPx() + bob, 22.dp.toPx(), 0.9f)
                    }
                    isLoveVisual -> {
                        val twinkleA = (0.4f + 0.6f * abs(sin(idleCycle * 2f * PI).toFloat()))
                        drawMiniHeart(
                            center = Offset(cx - 86.dp.toPx(), cy - 48.dp.toPx() - idleWave * 7.dp.toPx()),
                            size = 13.dp.toPx(),
                            color = Color(0xFFE0576E).copy(alpha = twinkleA * 0.85f)
                        )
                        drawMiniHeart(
                            center = Offset(cx + 84.dp.toPx(), cy - 56.dp.toPx() + idleWave * 6.dp.toPx()),
                            size = 10.dp.toPx(),
                            color = Color(0xFFFF8A7A).copy(alpha = twinkleA * 0.8f)
                        )
                    }
                    isSuperHappy || isPlayVisual -> {
                        val twinkleA = (0.35f + 0.65f * abs(sin(idleCycle * 2f * PI).toFloat()))
                        val twinkleB = (0.35f + 0.65f * abs(cos(idleCycle * 2f * PI).toFloat()))
                        drawMiniHeart(
                            center = Offset(cx - 86.dp.toPx(), cy - 48.dp.toPx() - idleWave * 6.dp.toPx()),
                            size = 11.dp.toPx(),
                            color = Color(0xFFE0576E).copy(alpha = twinkleA * 0.75f)
                        )
                        drawEmojiParticle("✨", cx + 86.dp.toPx(), cy - 54.dp.toPx() + idleWave * 5.dp.toPx(), 16.dp.toPx(), twinkleB * 0.85f)
                    }
                }
                if (pet.cleanliness < 35L) {
                    val bob = sin(idleCycle * 2f * PI).toFloat() * 5.dp.toPx()
                    drawEmojiParticle("🛁", cx - 86.dp.toPx(), cy - 56.dp.toPx() + bob, 20.dp.toPx(), 0.9f)
                }
            }
        }

        // Current Expression Badge at Top-Left
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xD9FFFFFF),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "${activeExpression.emoji} ${activeExpression.label}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF5D3E35),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Speech Reaction Bubble at Top
        AnimatedVisibility(
            visible = currentSpeech != null,
            enter = fadeIn(tween(180)) + scaleIn(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(260)) + scaleOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 40.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                shadowElevation = 3.dp
            ) {
                Text(
                    text = currentSpeech.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Subtle interactive hint pill at bottom-right when idle
        if (!isReacting) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xC2FFFFFF),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = "Ketuk untuk elus ❤️",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF6B4C43),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private data class TransformValues(
    val scaleX: Float,
    val scaleY: Float,
    val offsetYDp: Float,
    val offsetXDp: Float,
    val rotationDeg: Float
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMiniHeart(
    center: Offset,
    size: Float,
    color: Color
) {
    val path = Path().apply {
        val w = size
        val h = size
        val x = center.x
        val y = center.y
        moveTo(x, y + h * 0.35f)
        cubicTo(x - w * 0.6f, y - h * 0.05f, x - w * 0.55f, y - h * 0.65f, x, y - h * 0.22f)
        cubicTo(x + w * 0.55f, y - h * 0.65f, x + w * 0.6f, y - h * 0.05f, x, y + h * 0.35f)
        close()
    }
    drawPath(path = path, color = color)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEmojiParticle(
    text: String,
    x: Float,
    y: Float,
    textSizePx: Float,
    alpha: Float,
    tintColor: Color? = null
) {
    drawContext.canvas.nativeCanvas.apply {
        val paint = Paint().apply {
            textSize = textSizePx
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            if (tintColor != null) {
                color = android.graphics.Color.argb(
                    (alpha.coerceIn(0f, 1f) * 255).toInt(),
                    (tintColor.red * 255).toInt(),
                    (tintColor.green * 255).toInt(),
                    (tintColor.blue * 255).toInt()
                )
            } else {
                this.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
            }
        }
        drawText(text, x, y, paint)
    }
}
