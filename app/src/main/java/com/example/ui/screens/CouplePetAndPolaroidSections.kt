package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hub.CoupleHubCatalog
import com.example.hub.CouplePetState
import com.example.hub.PetBathResult
import com.example.hub.PetBedType
import com.example.hub.PetSpecies
import com.example.hub.PetWalkResult
import com.example.hub.PolaroidMemory
import com.example.media.ChatPhotoCompressor

fun petDrawableForSpecies(species: PetSpecies): Int = when (species) {
    PetSpecies.CAT -> R.drawable.img_pet_cat_1796279482123
    PetSpecies.DOG -> R.drawable.img_pet_dog_1796279483853
    PetSpecies.BUNNY -> R.drawable.img_pet_bunny_1796279483165
}

@Composable
fun CouplePetSection(
    pet: CouplePetState?,
    busyAction: Boolean,
    onAdoptPet: (name: String, species: PetSpecies) -> Unit,
    onInteractPet: (action: String) -> Unit,
    onBuyOrEquipBed: (PetBedType) -> Unit,
    onCompleteWalk: (PetWalkResult) -> Unit,
    onCompleteBath: (PetBathResult) -> Unit
) {
    if (pet == null) {
        AdoptPetCard(busyAction = busyAction, onAdoptPet = onAdoptPet)
        return
    }

    var activeReaction by remember { mutableStateOf(PetReactionType.NONE) }
    var reactionNonce by remember { mutableIntStateOf(0) }
    var pinnedExpression by remember { mutableStateOf<PetExpression?>(null) }
    var showSwitchDialog by remember { mutableStateOf(false) }
    var showBedShopDialog by remember { mutableStateOf(false) }
    var showWalkDialog by remember { mutableStateOf(false) }
    var showBathDialog by remember { mutableStateOf(false) }

    fun triggerPetAction(action: String, reaction: PetReactionType) {
        pinnedExpression = null
        activeReaction = reaction
        reactionNonce++
        onInteractPet(action)
    }

    fun triggerExpressionPreview(expr: PetExpression) {
        pinnedExpression = if (pinnedExpression == expr) null else expr
        activeReaction = when (expr) {
            PetExpression.HAPPY -> PetReactionType.HAPPY_WAVE
            PetExpression.LOVE -> PetReactionType.PET
            PetExpression.EAT -> PetReactionType.FEED
            PetExpression.PLAY -> PetReactionType.PLAY
            PetExpression.SLEEP -> PetReactionType.REST
            PetExpression.HUNGRY -> PetReactionType.HUNGRY_POUT
        }
        reactionNonce++
    }

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = pet.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${pet.resolvedSpecies().label} • ${pet.moodLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Koin Cinta Pill (tap to open Bed Shop!)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFFFF4D6),
                        border = BorderStroke(1.dp, Color(0xFFE7C779)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showBedShopDialog = true }
                            .testTag("pet_coins_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = "Koin Cinta",
                                tint = Color(0xFFD48806),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${pet.coins}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF7A4B00)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Level peliharaan",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Lv.${pet.level}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Live 60fps Context-Aware Animated Pet Stage
            AnimatedCouplePetStage(
                pet = pet,
                activeReaction = activeReaction,
                reactionNonce = reactionNonce,
                pinnedExpression = pinnedExpression,
                enabled = !busyAction,
                onTapPet = { triggerPetAction("PET", PetReactionType.PET) }
            )

            // Interactive Dog Expression Strip (switch/preview all 6 Corgi expressions)
            if (pet.resolvedSpecies() == PetSpecies.DOG) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ekspresi ${pet.name}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PetExpression.entries.forEach { expr ->
                            val isSelected = pinnedExpression == expr
                            FilterChip(
                                selected = isSelected,
                                onClick = { triggerExpressionPreview(expr) },
                                label = { Text("${expr.emoji} ${expr.label}") },
                                modifier = Modifier.testTag("dog_expression_${expr.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // XP Progress
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Pengalaman (XP)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${pet.xpIntoCurrentLevel()} / 100 XP",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { pet.xpIntoCurrentLevel() / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            // 4 Core Stats (2x2 clean grid: Kenyang, Bahagia, Energi, Bersih)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PetStatPill(label = "Kenyang", value = pet.hunger.toInt(), color = Color(0xFFE07A5F), modifier = Modifier.weight(1f))
                    PetStatPill(label = "Bahagia", value = pet.happiness.toInt(), color = Color(0xFFD94F70), modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PetStatPill(label = "Energi", value = pet.energy.toInt(), color = Color(0xFF2E7D6B), modifier = Modifier.weight(1f))
                    PetStatPill(label = "Bersih", value = pet.cleanliness.toInt(), color = Color(0xFF1E88C7), modifier = Modifier.weight(1f))
                }
            }

            // Care Action Buttons (2x2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PetActionButton(
                        label = "Beri Makan",
                        icon = Icons.Rounded.Restaurant,
                        enabled = !busyAction,
                        testTag = "pet_feed_button",
                        onClick = { triggerPetAction("FEED", PetReactionType.FEED) },
                        modifier = Modifier.weight(1f)
                    )
                    PetActionButton(
                        label = "Elus Sayang",
                        icon = Icons.Rounded.Favorite,
                        enabled = !busyAction,
                        testTag = "pet_cuddle_button",
                        onClick = { triggerPetAction("PET", PetReactionType.PET) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PetActionButton(
                        label = "Ajak Main",
                        icon = Icons.Rounded.SportsBaseball,
                        enabled = !busyAction,
                        testTag = "pet_play_button",
                        onClick = { triggerPetAction("PLAY", PetReactionType.PLAY) },
                        modifier = Modifier.weight(1f)
                    )
                    PetActionButton(
                        label = "Istirahat",
                        icon = Icons.Rounded.Bedtime,
                        enabled = !busyAction,
                        testTag = "pet_rest_button",
                        onClick = { triggerPetAction("REST", PetReactionType.REST) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Interactive Activities Row: Mandiin & Ajak Jalan-Jalan
            val needsBath = pet.cleanliness < 45L
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (needsBath) Color(0xFFDDF3FF) else Color(0xFFEDF8FF),
                    border = BorderStroke(
                        width = if (needsBath) 1.5.dp else 1.dp,
                        color = if (needsBath) Color(0xFF1E88C7) else Color(0xFFB8DCF0)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !busyAction) { showBathDialog = true }
                        .testTag("pet_bath_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bathtub,
                            contentDescription = "Mandiin ${pet.name}",
                            tint = Color(0xFF1576B0),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mandiin 🛁",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0E4D73),
                                maxLines = 1
                            )
                            Text(
                                text = if (needsBath) {
                                    "Butuh mandi!"
                                } else if (pet.totalBaths > 0L) {
                                    "${pet.totalBaths}x mandi • Wangi"
                                } else {
                                    "Spa busa wangi"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF2F698C),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFECF8F0),
                    border = BorderStroke(1.dp, Color(0xFFB3DFC3)),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !busyAction) { showWalkDialog = true }
                        .testTag("pet_walk_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsWalk,
                            contentDescription = "Ajak ${pet.name} jalan-jalan",
                            tint = Color(0xFF237A57),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Jalan-Jalan 🐾",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF16533B),
                                maxLines = 1
                            )
                            Text(
                                text = if (pet.totalWalks > 0L) {
                                    "${pet.totalWalks}x • ${pet.totalWalkMeters}m"
                                } else {
                                    "Cari Koin Cinta!"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF2F6E54),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Toko Kasur & Tempat Tidur Anjing Card Button
            val currentBed = pet.resolvedEquippedBed()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { showBedShopDialog = true }
                    .testTag("pet_bed_shop_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = "Toko Kasur",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Toko Tempat Tidur ${pet.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Dipakai: ${currentBed.badgeEmoji} ${currentBed.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "Beli / Ganti",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (!pet.lastActionText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Aktivitas terakhir: ${pet.lastActionText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            TextButton(
                onClick = { showSwitchDialog = true },
                modifier = Modifier.testTag("pet_rename_switch_button")
            ) {
                Text("Ubah Nama / Ganti Hewan")
            }
        }
    }

    if (showBathDialog) {
        PetBathDialog(
            pet = pet,
            onCompleteBath = { result ->
                showBathDialog = false
                pinnedExpression = null
                activeReaction = PetReactionType.BATH
                reactionNonce++
                onCompleteBath(result)
            },
            onDismiss = { showBathDialog = false }
        )
    }

    if (showWalkDialog) {
        PetWalkDialog(
            pet = pet,
            onCompleteWalk = { result ->
                showWalkDialog = false
                pinnedExpression = null
                activeReaction = PetReactionType.PLAY
                reactionNonce++
                onCompleteWalk(result)
            },
            onDismiss = { showWalkDialog = false }
        )
    }

    if (showBedShopDialog) {
        PetBedShopDialog(
            pet = pet,
            busyAction = busyAction,
            onSelectBed = { bed ->
                val canPurchaseOrOwn = pet.ownsBed(bed) || pet.coins >= bed.price
                onBuyOrEquipBed(bed)
                if (canPurchaseOrOwn) {
                    pinnedExpression = null
                    activeReaction = PetReactionType.NEW_BED
                    reactionNonce++
                    showBedShopDialog = false
                }
            },
            onDismiss = { showBedShopDialog = false }
        )
    }

    if (showSwitchDialog) {
        var editName by remember { mutableStateOf(pet.name) }
        var editSpecies by remember { mutableStateOf(pet.resolvedSpecies()) }
        AlertDialog(
            onDismissRequest = { showSwitchDialog = false },
            title = { Text("Ubah Peliharaan Berdua") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Nama peliharaan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PetSpecies.entries.forEach { sp ->
                            FilterChip(
                                selected = editSpecies == sp,
                                onClick = { editSpecies = sp },
                                label = { Text(sp.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showSwitchDialog = false
                    onAdoptPet(editName, editSpecies)
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun AdoptPetCard(
    busyAction: Boolean,
    onAdoptPet: (String, PetSpecies) -> Unit
) {
    var selectedSpecies by remember { mutableStateOf(PetSpecies.DOG) }
    var petName by remember { mutableStateOf(PetSpecies.DOG.defaultName) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Adopsi Peliharaan Berdua",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pilih teman mungil yang akan kalian rawat dan besarkan bareng!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PetSpecies.entries.forEach { sp ->
                    val selected = selectedSpecies == sp
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                selectedSpecies = sp
                                petName = sp.defaultName
                            }
                            .testTag("adopt_species_${sp.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Image(
                                painter = painterResource(id = petDrawableForSpecies(sp)),
                                contentDescription = sp.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Text(
                                text = sp.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = petName,
                onValueChange = { petName = it },
                label = { Text("Nama Peliharaan") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("adopt_pet_name_input")
            )

            Button(
                onClick = { onAdoptPet(petName, selectedSpecies) },
                enabled = !busyAction,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("adopt_pet_confirm_button")
            ) {
                Text("Adopsi ${petName.ifBlank { selectedSpecies.defaultName }} Sekarang!", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PetStatPill(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$value%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = color)
            }
            LinearProgressIndicator(
                progress = { value.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

@Composable
private fun PetActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .height(50.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// --- ALBUM POLAROID KENANGAN ---

@Composable
fun PolaroidAlbumSection(
    polaroids: List<PolaroidMemory>,
    busyAction: Boolean,
    onAddPolaroid: (title: String, story: String, dateLabel: String, moodTag: String?, photoUri: Uri?) -> Unit,
    onDeletePolaroid: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Album Polaroid Kenangan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${polaroids.size} momen tersimpan rapi di luar chat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showAddDialog = true },
                enabled = !busyAction,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("polaroid_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Tambah")
            }
        }

        if (polaroids.isEmpty()) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text("Album Polaroid Masih Kosong", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Abadikan foto kencan atau momen manis kalian dengan bingkai polaroid lengkap beserta tanggal & ceritanya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buat Polaroid Pertama")
                    }
                }
            }
        } else {
            polaroids.forEach { item ->
                PolaroidCardItem(
                    memory = item,
                    onDelete = { onDeletePolaroid(item.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddPolaroidDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, story, dateLabel, mood, uri ->
                showAddDialog = false
                onAddPolaroid(title, story, dateLabel, mood, uri)
            }
        )
    }
}

@Composable
private fun PolaroidCardItem(
    memory: PolaroidMemory,
    onDelete: () -> Unit
) {
    val decodedBitmap = remember(memory.photoBase64) {
        memory.photoBase64?.takeIf { it.isNotBlank() }?.let { ChatPhotoCompressor.decodeBase64ToBitmap(it) }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFDF9),
        shadowElevation = 5.dp,
        border = BorderStroke(1.dp, Color(0xFFEAE0D5)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .graphicsLayer { rotationZ = memory.rotationDeg.toFloat().coerceIn(-4f, 4f) }
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Photo Frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFF6DFD4), Color(0xFFFCEFE4), Color(0xFFE8D7CC))
                        )
                    )
            ) {
                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = memory.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFC85A3F),
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = memory.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4A312C)
                        )
                    }
                }

                // Date stamp pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC2A1F1D),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                ) {
                    Text(
                        text = memory.dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (!memory.moodTag.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    ) {
                        Text(
                            text = memory.moodTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Polaroid Handwritten Caption Area
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = memory.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2B211E)
                    )
                    if (memory.story.isNotBlank()) {
                        Text(
                            text = memory.story,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFF5D4C46)
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus polaroid",
                        tint = Color(0xFF8C7B75),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddPolaroidDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, story: String, dateLabel: String, moodTag: String?, photoUri: Uri?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var story by remember { mutableStateOf("") }
    var dateLabel by remember { mutableStateOf(CoupleHubCatalog.todayReadableLabel()) }
    var moodTag by remember { mutableStateOf("Romantis") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simpan Kenangan Polaroid") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("polaroid_pick_photo_button")
                ) {
                    Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (selectedUri != null) "Foto Terpilih (Ketuk untuk Ganti)" else "Pilih Foto dari Galeri",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul momen") },
                    placeholder = { Text("Misal: Kopi Sore di Kemang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("polaroid_title_input")
                )
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it },
                    label = { Text("Tanggal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = story,
                    onValueChange = { story = it },
                    label = { Text("Cerita singkat") },
                    placeholder = { Text("Tulis kenangan manis di balik foto ini…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("polaroid_story_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Romantis", "Lucu", "Liburan").forEach { tag ->
                        FilterChip(
                            selected = moodTag == tag,
                            onClick = { moodTag = tag },
                            label = { Text(tag) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.ifBlank { "Kenangan Kita" }, story, dateLabel, moodTag, selectedUri) },
                modifier = Modifier.testTag("polaroid_save_button")
            ) {
                Text("Simpan Polaroid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
