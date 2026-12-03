package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.hub.CouplePetState
import com.example.hub.PetSpecies
import com.example.hub.PetWalkDestination
import com.example.hub.PetWalkResult
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private enum class WalkPhase {
    PICK_PLACE,
    WALKING,
    SUMMARY
}

private data class WalkCollectible(
    val id: Int,
    val emoji: String,
    val title: String,
    val rewardLabel: String,
    val coins: Long,
    val happiness: Long,
    val energy: Long,
    val reactionExpression: PetExpression,
    val reactionSpeech: String
)

private val WALK_COLLECTIBLES = listOf(
    WalkCollectible(1, "🦴", "Biskuit Jatuh", "+8 Koin", 8L, 3L, 0L, PetExpression.EAT, "Kriuk~ Biskuit enak di jalan! 🦴"),
    WalkCollectible(2, "🦋", "Kupu-kupu Lucu", "+10 Koin", 10L, 6L, 0L, PetExpression.PLAY, "Guk guk! Kejar kupu-kupunya! 🦋"),
    WalkCollectible(3, "🪙", "Koin Berkilau", "+12 Koin", 12L, 2L, 0L, PetExpression.HAPPY, "Yeay! Nemu Koin Cinta! 🪙"),
    WalkCollectible(4, "🌸", "Bunga Manis", "+8 Koin", 8L, 8L, 0L, PetExpression.LOVE, "Bunga cantik buat kalian berdua~ 🌸"),
    WalkCollectible(5, "💧", "Minum Segar", "+6 Energi", 4L, 2L, 6L, PetExpression.HAPPY, "Slurp~ Seger banget minumnya! 💧")
)

@Composable
fun PetWalkDialog(
    pet: CouplePetState,
    onCompleteWalk: (PetWalkResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val species = pet.resolvedSpecies()

    var phase by remember { mutableStateOf(WalkPhase.PICK_PLACE) }
    var destination by remember { mutableStateOf(PetWalkDestination.TAMAN_KOTA) }
    var walkedMeters by remember { mutableFloatStateOf(0f) }
    var scrollOffset by remember { mutableFloatStateOf(0f) }
    var sprintTicks by remember { mutableIntStateOf(0) }

    var bonusCoins by remember { mutableLongStateOf(0L) }
    var bonusHappiness by remember { mutableLongStateOf(0L) }
    var bonusEnergy by remember { mutableLongStateOf(0L) }
    var discoveriesCount by remember { mutableIntStateOf(0) }

    var activeCollectible by remember { mutableStateOf<WalkCollectible?>(null) }
    var nextSpawnAtMeters by remember { mutableFloatStateOf(36f) }
    var reactionExpression by remember { mutableStateOf<PetExpression?>(null) }
    var walkSpeech by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(species) {
        if (species == PetSpecies.DOG) {
            PetSpriteCutoutCache.preloadAllDogSprites(context)
        }
    }

    // 60fps smooth scenic walk simulation loop
    LaunchedEffect(phase, destination) {
        if (phase != WalkPhase.WALKING) return@LaunchedEffect
        walkedMeters = 0f
        scrollOffset = 0f
        sprintTicks = 0
        bonusCoins = 0L
        bonusHappiness = 0L
        bonusEnergy = 0L
        discoveriesCount = 0
        activeCollectible = null
        nextSpawnAtMeters = 32f
        reactionExpression = null
        walkSpeech = "Yeay! Ayo jalan ke ${destination.label}! 🐾"

        var speechClearTick = 50
        var collectibleTtlTicks = 0

        while (phase == WalkPhase.WALKING) {
            delay(32L) // ~31fps smooth state step
            val isSprinting = sprintTicks > 0
            if (sprintTicks > 0) sprintTicks--

            val speedMultiplier = if (isSprinting) 2.25f else 1.0f
            scrollOffset += 0.014f * speedMultiplier
            walkedMeters = (walkedMeters + 0.55f * speedMultiplier).coerceAtMost(destination.distanceMeters.toFloat())

            if (speechClearTick > 0) {
                speechClearTick--
                if (speechClearTick == 0) {
                    walkSpeech = null
                    reactionExpression = null
                }
            }

            if (activeCollectible != null) {
                collectibleTtlTicks--
                if (collectibleTtlTicks <= 0) {
                    activeCollectible = null
                }
            } else if (walkedMeters >= nextSpawnAtMeters && walkedMeters < destination.distanceMeters - 16f) {
                activeCollectible = WALK_COLLECTIBLES.random()
                collectibleTtlTicks = 135 // ~4.3s to tap
                nextSpawnAtMeters = walkedMeters + 48f
            }

            if (walkedMeters >= destination.distanceMeters.toFloat()) {
                phase = WalkPhase.SUMMARY
            }
        }
    }

    fun collectSurprise(item: WalkCollectible) {
        activeCollectible = null
        bonusCoins += item.coins
        bonusHappiness += item.happiness
        bonusEnergy += item.energy
        discoveriesCount++
        reactionExpression = item.reactionExpression
        walkSpeech = item.reactionSpeech
    }

    val liveExpr = when {
        reactionExpression != null -> reactionExpression!!
        sprintTicks > 0 -> PetExpression.PLAY
        else -> PetExpression.HAPPY
    }

    val dogSpriteRes = dogDrawableForExpression(liveExpr)
    val transparentDogBitmap by produceState<ImageBitmap?>(
        initialValue = PetSpriteCutoutCache.getCached(dogSpriteRes),
        key1 = species,
        key2 = dogSpriteRes
    ) {
        value = if (species == PetSpecies.DOG) {
            PetSpriteCutoutCache.loadTransparentSprite(context, dogSpriteRes)
        } else null
    }

    val canWalk = pet.energy >= 15L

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
                .testTag("pet_walk_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                            text = when (phase) {
                                WalkPhase.PICK_PLACE -> "Ajak ${pet.name} Jalan-Jalan 🐾"
                                WalkPhase.WALKING -> "${destination.emoji} ${destination.label}"
                                WalkPhase.SUMMARY -> "Jalan-Jalan Selesai! 🎉"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when (phase) {
                                WalkPhase.PICK_PLACE -> "Pilih rute seru untuk kumpulkan Koin Cinta & XP"
                                WalkPhase.WALKING -> "Ketuk kejutan di jalan & tap Lari Kecil!"
                                WalkPhase.SUMMARY -> "${pet.name} senang banget diajak keliling!"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pet_walk_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup jalan-jalan")
                    }
                }

                when (phase) {
                    WalkPhase.PICK_PLACE -> {
                        // Current Energy Pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (canWalk) Color(0xFFE7F6EE) else Color(0xFFFFECEA),
                            border = BorderStroke(1.dp, if (canWalk) Color(0xFF9ED5B7) else Color(0xFFF3B3AA)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = if (canWalk) Color(0xFF2E7D6B) else Color(0xFFC63E32),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (canWalk) {
                                        "Energi ${pet.name}: ${pet.energy}% • Siap diajak jalan!"
                                    } else {
                                        "Energi ${pet.name} tinggal ${pet.energy}%! Tidurkan dulu di kasurnya biar segar lagi."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (canWalk) Color(0xFF1E594B) else Color(0xFF8C251B)
                                )
                            }
                        }

                        // 4 Scenic Destination Cards
                        PetWalkDestination.entries.forEach { dest ->
                            val enabled = canWalk
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (enabled) MaterialTheme.colorScheme.surfaceContainerLow
                                else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = enabled) {
                                        destination = dest
                                        phase = WalkPhase.WALKING
                                    }
                                    .testTag("walk_dest_${dest.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(dest.emoji, style = MaterialTheme.typography.titleLarge)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = dest.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${dest.distanceMeters}m • -${dest.energyCost} Energi • +${dest.baseCoins} Koin • +${dest.baseXp} XP",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    WalkPhase.WALKING -> {
                        val trotWave = sin(scrollOffset * 26f * PI).toFloat()
                        val hopY = -abs(trotWave) * (if (sprintTicks > 0) 16f else 9f)
                        val progressFrac = (walkedMeters / destination.distanceMeters.toFloat()).coerceIn(0f, 1f)

                        // Live 60fps Parallax Walk Stage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(254.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .testTag("pet_walk_stage"),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            // 1. Scrolling Scenic Parallax Backdrop
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawWalkParallaxScene(
                                    destination = destination,
                                    scrollOffset = scrollOffset,
                                    isSprinting = sprintTicks > 0
                                )
                            }

                            // 2. Transparent Boba Trotting with Dynamic Bounce & Ground Shadow
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 16.dp)
                                    .size(176.dp)
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(0.5f, 0.86f)
                                        translationY = hopY.dp.toPx()
                                        rotationZ = trotWave * (if (sprintTicks > 0) 6.5f else 3.5f)
                                        scaleX = 1f - abs(trotWave) * 0.03f
                                        scaleY = 1f + abs(trotWave) * 0.04f
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (species == PetSpecies.DOG) {
                                    Crossfade(
                                        targetState = transparentDogBitmap,
                                        animationSpec = tween(160),
                                        label = "walk_dog_expr"
                                    ) { bmp ->
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = "${pet.name} sedang jalan-jalan",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                } else {
                                    Image(
                                        painter = painterResource(id = petDrawableForSpecies(species)),
                                        contentDescription = "${pet.name} sedang jalan-jalan",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(134.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                    )
                                }
                            }

                            // Speech Bubble at Top
                            androidx.compose.animation.AnimatedVisibility(
                                visible = walkSpeech != null,
                                enter = fadeIn() + scaleIn(),
                                exit = fadeOut() + scaleOut(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 12.dp, start = 12.dp, end = 12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xEEFFFFFF),
                                    shadowElevation = 3.dp
                                ) {
                                    Text(
                                        text = walkSpeech.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF4B3027),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Interactive Surprise Collectible Pill!
                            val collectible = activeCollectible
                            androidx.compose.animation.AnimatedVisibility(
                                visible = collectible != null,
                                enter = fadeIn() + scaleIn(),
                                exit = fadeOut() + scaleOut(),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 12.dp, bottom = 14.dp)
                            ) {
                                if (collectible != null) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color(0xFFFFF6D6),
                                        border = BorderStroke(2.dp, Color(0xFFE5A419)),
                                        shadowElevation = 5.dp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { collectSurprise(collectible) }
                                            .testTag("walk_collectible_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(collectible.emoji, style = MaterialTheme.typography.titleMedium)
                                            Column {
                                                Text(
                                                    text = collectible.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFF6B4200)
                                                )
                                                Text(
                                                    text = "Ketuk! ${collectible.rewardLabel}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFC47A00)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Distance & Live Bonus Meter
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Jarak: ${walkedMeters.toInt()} m / ${destination.distanceMeters} m",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Bonus: +$bonusCoins Koin ($discoveriesCount kejutan)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC47A00)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progressFrac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        }

                        // Action Controls: Sprint Boost + Finish Early
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    sprintTicks = 42
                                    walkSpeech = "Guk guk! Lari kecil seruuu!! 🐾💨"
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(50.dp)
                                    .testTag("walk_sprint_button")
                            ) {
                                Icon(Icons.Rounded.DirectionsRun, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lari Kecil 🐾", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { phase = WalkPhase.SUMMARY },
                                enabled = walkedMeters >= 20f,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("walk_finish_early_button")
                            ) {
                                Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pulang", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    WalkPhase.SUMMARY -> {
                        val finalMeters = walkedMeters.toInt().coerceAtLeast(20)
                        val ratio = (finalMeters.toFloat() / destination.distanceMeters.coerceAtLeast(1)).coerceIn(0.25f, 1f)
                        val totalCoins = ((destination.baseCoins * ratio).toLong() + bonusCoins).coerceAtLeast(5L)
                        val totalXp = (destination.baseXp * ratio).toLong().coerceAtLeast(8L)

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(destination.emoji, style = MaterialTheme.typography.displaySmall)
                                Text(
                                    text = "${pet.name} pulang dari ${destination.label}!",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    WalkStatCol("Jarak", "${finalMeters}m")
                                    WalkStatCol("Kejutan", "$discoveriesCount")
                                    WalkStatCol("Koin Cinta", "+$totalCoins")
                                    WalkStatCol("XP", "+$totalXp")
                                }
                                Text(
                                    text = "Tip: Kaki ${pet.name} agak berdebu habis jalan, cocok langsung dimandiin ya! 🛁",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onCompleteWalk(
                                    PetWalkResult(
                                        destination = destination,
                                        distanceMeters = finalMeters,
                                        bonusCoins = bonusCoins,
                                        bonusHappiness = bonusHappiness,
                                        bonusEnergy = bonusEnergy,
                                        discoveriesCount = discoveriesCount
                                    )
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("walk_claim_button")
                        ) {
                            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Klaim +$totalCoins Koin & Pulang", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkStatCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun DrawScope.drawWalkParallaxScene(
    destination: PetWalkDestination,
    scrollOffset: Float,
    isSprinting: Boolean
) {
    val w = size.width
    val h = size.height

    // 1. Sky Gradient per destination
    val skyColors = when (destination) {
        PetWalkDestination.TAMAN_KOTA -> listOf(Color(0xFF81D4FA), Color(0xFFC9EEFF), Color(0xFFEBF9D8))
        PetWalkDestination.PANTAI_SENJA -> listOf(Color(0xFFFF8A65), Color(0xFFFFB74D), Color(0xFFFFE0B2))
        PetWalkDestination.KAFE_SORE -> listOf(Color(0xFF7E57C2), Color(0xFFD8888F), Color(0xFFFFCC99))
        PetWalkDestination.BUKIT_BINTANG -> listOf(Color(0xFF151C3D), Color(0xFF283566), Color(0xFF425285))
    }
    drawRect(brush = Brush.verticalGradient(skyColors), size = size)

    // 2. Celestial Body (Sun / Sunset / Crescent Moon + Stars)
    when (destination) {
        PetWalkDestination.TAMAN_KOTA -> {
            drawCircle(Color(0xFFFFEB85), radius = 26.dp.toPx(), center = Offset(w * 0.82f, h * 0.20f))
        }
        PetWalkDestination.PANTAI_SENJA -> {
            drawCircle(Color(0xFFFFD54F), radius = 32.dp.toPx(), center = Offset(w * 0.52f, h * 0.44f))
        }
        PetWalkDestination.KAFE_SORE -> {
            drawCircle(Color(0xFFFFCC80), radius = 22.dp.toPx(), center = Offset(w * 0.78f, h * 0.24f))
        }
        PetWalkDestination.BUKIT_BINTANG -> {
            drawCircle(Color(0xFFFFF5C0), radius = 20.dp.toPx(), center = Offset(w * 0.80f, h * 0.20f))
            drawCircle(Color(0xFF1A2348), radius = 17.dp.toPx(), center = Offset(w * 0.83f, h * 0.18f))
            for (i in 0 until 14) {
                val sx = ((i * 73f) % 100f) / 100f * w
                val sy = ((i * 37f) % 45f) / 100f * h + 10.dp.toPx()
                val twinkle = 0.4f + 0.6f * abs(sin(scrollOffset * 8f + i).toFloat())
                drawCircle(Color.White.copy(alpha = twinkle), radius = 2.dp.toPx(), center = Offset(sx, sy))
            }
        }
    }

    // Drifting Clouds (for daytime / sunset)
    if (destination != PetWalkDestination.BUKIT_BINTANG) {
        for (i in 0 until 3) {
            val rawX = ((1.2f - ((scrollOffset * 0.35f + i * 0.38f) % 1.4f)) * w)
            val cy = h * (0.16f + (i % 2) * 0.12f)
            val cloudColor = Color.White.copy(alpha = 0.75f)
            drawCircle(cloudColor, radius = 16.dp.toPx(), center = Offset(rawX, cy))
            drawCircle(cloudColor, radius = 20.dp.toPx(), center = Offset(rawX + 16.dp.toPx(), cy - 4.dp.toPx()))
            drawCircle(cloudColor, radius = 14.dp.toPx(), center = Offset(rawX + 32.dp.toPx(), cy))
        }
    }

    // 3. Distant Hills / Ocean Band
    val midColor = when (destination) {
        PetWalkDestination.TAMAN_KOTA -> Color(0xFF7CB342)
        PetWalkDestination.PANTAI_SENJA -> Color(0xFF29B6F6)
        PetWalkDestination.KAFE_SORE -> Color(0xFF6D4C41)
        PetWalkDestination.BUKIT_BINTANG -> Color(0xFF283A5E)
    }
    drawRect(
        color = midColor,
        topLeft = Offset(0f, h * 0.56f),
        size = Size(w, h * 0.20f)
    )

    // Scrolling Landmarks (Trees, Palm Trees, Warm Cafe Lamps, or Fireflies)
    val landmarkCount = 4
    for (i in 0 until landmarkCount) {
        val norm = 1.15f - ((scrollOffset * 1.1f + i.toFloat() / landmarkCount) % 1.3f)
        val lx = norm * w
        when (destination) {
            PetWalkDestination.TAMAN_KOTA, PetWalkDestination.BUKIT_BINTANG -> {
                val trunkColor = if (destination == PetWalkDestination.BUKIT_BINTANG) Color(0xFF2C2A3B) else Color(0xFF795548)
                val leafColor = if (destination == PetWalkDestination.BUKIT_BINTANG) Color(0xFF1F4E5F) else Color(0xFF4CAF50)
                drawRect(trunkColor, Offset(lx - 4.dp.toPx(), h * 0.50f), Size(8.dp.toPx(), h * 0.22f))
                drawCircle(leafColor, radius = 22.dp.toPx(), center = Offset(lx, h * 0.46f))
            }
            PetWalkDestination.PANTAI_SENJA -> {
                // Shimmering ocean wave crests
                drawOval(
                    color = Color(0x99FFFFFF),
                    topLeft = Offset(lx - 20.dp.toPx(), h * 0.63f),
                    size = Size(44.dp.toPx(), 6.dp.toPx())
                )
            }
            PetWalkDestination.KAFE_SORE -> {
                // Warm vintage street lamp
                drawRect(Color(0xFF4E342E), Offset(lx - 2.5.dp.toPx(), h * 0.34f), Size(5.dp.toPx(), h * 0.38f))
                drawCircle(Color(0x55FFE082), radius = 22.dp.toPx(), center = Offset(lx, h * 0.34f))
                drawCircle(Color(0xFFFFE57F), radius = 8.dp.toPx(), center = Offset(lx, h * 0.34f))
            }
        }
    }

    // 4. Walking Trail Ground + Scrolling Stepping Stones
    val groundColor = when (destination) {
        PetWalkDestination.TAMAN_KOTA -> Color(0xFFD7C29E)
        PetWalkDestination.PANTAI_SENJA -> Color(0xFFF3D299)
        PetWalkDestination.KAFE_SORE -> Color(0xFFBCAAA4)
        PetWalkDestination.BUKIT_BINTANG -> Color(0xFF37475E)
    }
    drawRect(
        color = groundColor,
        topLeft = Offset(0f, h * 0.72f),
        size = Size(w, h * 0.28f)
    )

    val stoneColor = groundColor.copy(alpha = 0.55f)
    for (i in 0 until 6) {
        val sx = (1.1f - ((scrollOffset * 2.2f + i / 6f) % 1.2f)) * w
        val sy = h * (0.80f + (i % 2) * 0.09f)
        drawOval(
            color = Color.White.copy(alpha = 0.32f),
            topLeft = Offset(sx, sy),
            size = Size(24.dp.toPx(), 7.dp.toPx())
        )
    }

    // 5. Dynamic Paw Shadow + Dust Puffs behind Boba
    drawOval(
        color = Color(0x383A261E),
        topLeft = Offset(w * 0.35f, h * 0.855f),
        size = Size(w * 0.30f, 13.dp.toPx())
    )
    val puffCount = if (isSprinting) 4 else 2
    for (i in 0 until puffCount) {
        val phase = (scrollOffset * 3.5f + i * 0.25f) % 1f
        val px = w * 0.42f - phase * 64.dp.toPx()
        val py = h * 0.84f - phase * 16.dp.toPx()
        drawCircle(
            color = Color.White.copy(alpha = (1f - phase) * 0.55f),
            radius = (5f + phase * 7f).dp.toPx(),
            center = Offset(px, py)
        )
    }
}
