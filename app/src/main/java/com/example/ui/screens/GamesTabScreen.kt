package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CoupleQuizRound
import com.example.data.QuizCategory
import com.example.data.QuizRoundStatus
import com.example.game.CoupleGamesUiState
import com.example.game.DrawStroke
import com.example.hub.BucketCategory
import com.example.hub.BucketListItem
import com.example.hub.CoupleHubSection
import com.example.hub.CoupleHubUiState
import com.example.hub.PetBathResult
import com.example.hub.PetBedType
import com.example.hub.PetSpecies
import com.example.hub.PetWalkResult
import com.example.hub.SpecialDateType
import com.example.hub.WheelCategory
import com.example.viewmodel.DekatDashboardUiState

@Composable
fun GamesTabScreen(
    dashboardState: DekatDashboardUiState,
    gameState: CoupleGamesUiState,
    hubState: CoupleHubUiState,
    currentUserId: String,
    onSelectHubSection: (CoupleHubSection) -> Unit,
    // Pet
    onAdoptPet: (String, PetSpecies) -> Unit,
    onInteractPet: (String) -> Unit,
    onBuyOrEquipPetBed: (PetBedType) -> Unit,
    onCompletePetWalk: (PetWalkResult) -> Unit,
    onCompletePetBath: (PetBathResult) -> Unit,
    // Polaroid
    onAddPolaroid: (String, String, String, String?, Uri?) -> Unit,
    onDeletePolaroid: (String) -> Unit,
    // Spin Wheel
    onSelectWheelCategory: (WheelCategory) -> Unit,
    onAddWheelOption: (String) -> Unit,
    onRemoveWheelOption: (Int) -> Unit,
    onWheelSpinCompleted: (String) -> Unit,
    // Daily Question
    onSubmitDailyAnswer: (String) -> Unit,
    // Special Dates
    onAddSpecialDate: (String, SpecialDateType, String, Boolean, Boolean, String?) -> Unit,
    onDeleteSpecialDate: (String) -> Unit,
    // Bucket List
    onSelectBucketFilter: (BucketCategory?) -> Unit,
    onAddBucketItem: (String, BucketCategory, String?) -> Unit,
    onToggleBucketItem: (BucketListItem) -> Unit,
    onDeleteBucketItem: (String) -> Unit,
    // Quiz & Draw Games
    onSelectQuizCategory: (QuizCategory?) -> Unit,
    onStartNewQuizRound: () -> Unit,
    onSubmitQuizChoice: (String) -> Unit,
    onStartNewDrawRound: () -> Unit,
    onSwapDrawWord: () -> Unit,
    onUpdateDrawStrokes: (List<DrawStroke>, Boolean) -> Unit,
    onUndoDrawStroke: () -> Unit,
    onClearDrawCanvas: () -> Unit,
    onSubmitDrawGuess: (String) -> Unit
) {
    val myName = dashboardState.myPresence?.displayName
        ?: dashboardState.profile?.displayName
        ?: "Kamu"
    val partnerName = dashboardState.partnerPresence?.displayName ?: "Pasangan"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Anniversary Quick-Peek Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ruang Berdua",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pet, kenangan, roda putar & game bareng $partnerName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val daysTogether = hubState.daysTogether
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectHubSection(CoupleHubSection.SPECIAL_DATES) }
                        .testTag("hub_anniversary_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Hari Bersama",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (daysTogether != null) "$daysTogether Hari" else "Hari Spesial",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Horizontal Scrollable Couple Hub Feature Strip (all 8 features 1 tap away)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoupleHubSection.entries.forEach { section ->
                    val selected = hubState.selectedSection == section
                    HubFeaturePill(
                        section = section,
                        icon = iconForHubSection(section),
                        selected = selected,
                        onClick = { onSelectHubSection(section) }
                    )
                }
            }

            // Partner waiting banner if second partner hasn't joined yet
            if ((dashboardState.coupleRoom?.memberUids?.size ?: 0) < 2) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = "Menunggu pasangan",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Kamu sudah bisa isi & main sekarang — begitu pasangan gabung, semuanya langsung sinkron live!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            when (hubState.selectedSection) {
                CoupleHubSection.PET -> CouplePetSection(
                    pet = hubState.pet,
                    busyAction = hubState.busyAction,
                    onAdoptPet = onAdoptPet,
                    onInteractPet = onInteractPet,
                    onBuyOrEquipBed = onBuyOrEquipPetBed,
                    onCompleteWalk = onCompletePetWalk,
                    onCompleteBath = onCompletePetBath
                )

                CoupleHubSection.POLAROID -> PolaroidAlbumSection(
                    polaroids = hubState.polaroids,
                    busyAction = hubState.busyAction,
                    onAddPolaroid = onAddPolaroid,
                    onDeletePolaroid = onDeletePolaroid
                )

                CoupleHubSection.WHEEL -> SpinWheelSection(
                    hubState = hubState,
                    onSelectCategory = onSelectWheelCategory,
                    onAddOption = onAddWheelOption,
                    onRemoveOption = onRemoveWheelOption,
                    onSpinCompleted = onWheelSpinCompleted
                )

                CoupleHubSection.DAILY -> DailyQuestionSection(
                    hubState = hubState,
                    currentUserId = currentUserId,
                    myName = myName,
                    partnerName = partnerName,
                    onSubmitAnswer = onSubmitDailyAnswer
                )

                CoupleHubSection.SPECIAL_DATES -> SpecialDatesSection(
                    hubState = hubState,
                    busyAction = hubState.busyAction,
                    onAddSpecialDate = onAddSpecialDate,
                    onDeleteSpecialDate = onDeleteSpecialDate
                )

                CoupleHubSection.BUCKET_LIST -> BucketListSection(
                    hubState = hubState,
                    busyAction = hubState.busyAction,
                    onSelectCategoryFilter = onSelectBucketFilter,
                    onAddItem = onAddBucketItem,
                    onToggleItem = onToggleBucketItem,
                    onDeleteItem = onDeleteBucketItem
                )

                CoupleHubSection.QUIZ -> SeberapaKenalSection(
                    gameState = gameState,
                    currentUserId = currentUserId,
                    myName = myName,
                    partnerName = partnerName,
                    onSelectCategory = onSelectQuizCategory,
                    onStartNewRound = onStartNewQuizRound,
                    onSubmitChoice = onSubmitQuizChoice
                )

                CoupleHubSection.DRAW -> DrawGuessGameSection(
                    gameState = gameState,
                    currentUserId = currentUserId,
                    myName = myName,
                    partnerName = partnerName,
                    onStartNewRound = onStartNewDrawRound,
                    onSwapWord = onSwapDrawWord,
                    onUpdateStrokes = onUpdateDrawStrokes,
                    onUndoStroke = onUndoDrawStroke,
                    onClearCanvas = onClearDrawCanvas,
                    onSubmitGuess = onSubmitDrawGuess
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun iconForHubSection(section: CoupleHubSection): ImageVector = when (section) {
    CoupleHubSection.PET -> Icons.Rounded.Pets
    CoupleHubSection.POLAROID -> Icons.Rounded.PhotoLibrary
    CoupleHubSection.WHEEL -> Icons.Rounded.Casino
    CoupleHubSection.DAILY -> Icons.Rounded.QuestionAnswer
    CoupleHubSection.SPECIAL_DATES -> Icons.Rounded.CalendarMonth
    CoupleHubSection.BUCKET_LIST -> Icons.Rounded.Checklist
    CoupleHubSection.QUIZ -> Icons.Rounded.Psychology
    CoupleHubSection.DRAW -> Icons.Rounded.Brush
}

@Composable
private fun HubFeaturePill(
    section: CoupleHubSection,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("hub_section_${section.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = section.label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = section.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SeberapaKenalSection(
    gameState: CoupleGamesUiState,
    currentUserId: String,
    myName: String,
    partnerName: String,
    onSelectCategory: (QuizCategory?) -> Unit,
    onStartNewRound: () -> Unit,
    onSubmitChoice: (String) -> Unit
) {
    val activeRound = gameState.activeQuizRound
    val revealedCount = gameState.revealedQuizRounds.size
    val matchPercent = gameState.quizCompatibilityPercent
    val streak = gameState.quizCurrentStreak

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Skor Kekompakan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (revealedCount == 0) "Belum ada skor" else "$matchPercent% Kompak",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = "Streak cocok",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Streak $streak",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { if (revealedCount == 0) 0f else (matchPercent / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.8f)
                )

                Text(
                    text = if (revealedCount == 0) {
                        "Jawab pertanyaan secara rahasia — jawaban pasangan baru terbuka setelah kalian berdua memilih."
                    } else {
                        "${gameState.quizMatchedCount} cocok dari $revealedCount ronde selesai."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = gameState.selectedQuizCategory == null,
            onClick = { onSelectCategory(null) },
            label = { Text("Semua Topik") },
            modifier = Modifier.testTag("quiz_cat_all")
        )
        QuizCategory.entries.forEach { cat ->
            FilterChip(
                selected = gameState.selectedQuizCategory == cat,
                onClick = { onSelectCategory(cat) },
                label = { Text(cat.label) },
                modifier = Modifier.testTag("quiz_cat_${cat.name.lowercase()}")
            )
        }
    }

    if (activeRound == null) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Mulai Seberapa Kenal",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "Mulai Kuis Seberapa Kenal",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pilih satu dari dua opsi favoritmu tanpa mengintip pilihan $partnerName, lalu lihat seberapa cocok kalian!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onStartNewRound,
                    enabled = !gameState.busyAction,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("quiz_start_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Mulai Pertanyaan Pertama", fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        ActiveQuizRoundCard(
            round = activeRound,
            currentUserId = currentUserId,
            myName = myName,
            partnerName = partnerName,
            busyAction = gameState.busyAction,
            onSubmitChoice = onSubmitChoice,
            onNextQuestion = onStartNewRound
        )
    }

    val recentHistory = gameState.revealedQuizRounds.drop(if (activeRound?.resolvedStatus() == QuizRoundStatus.REVEALED) 1 else 0).take(5)
    if (recentHistory.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Riwayat Kuis Terakhir",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            recentHistory.forEach { round ->
                QuizHistoryRow(round = round)
            }
        }
    }
}

@Composable
private fun ActiveQuizRoundCard(
    round: CoupleQuizRound,
    currentUserId: String,
    myName: String,
    partnerName: String,
    busyAction: Boolean,
    onSubmitChoice: (String) -> Unit,
    onNextQuestion: () -> Unit
) {
    val myChoice = round.answerForUser(currentUserId)
    val partnerChoice = round.partnerAnswerForUser(currentUserId)
    val isRevealed = round.resolvedStatus() == QuizRoundStatus.REVEALED && round.bothAnswered()
    val isMatched = round.matched()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${round.resolvedCategory().label} • Ronde #${round.roundNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                val statusBadge = when {
                    isRevealed && isMatched -> "Cocok!"
                    isRevealed -> "Beda Pilihan"
                    myChoice != null -> "Menunggu $partnerName"
                    partnerChoice != null -> "$partnerName sudah jawab!"
                    else -> "Pilih Rahasia"
                }
                Text(
                    text = statusBadge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRevealed && isMatched) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = round.questionText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            QuizOptionCard(
                letter = "A",
                text = round.optionA,
                selectedByMe = myChoice == "A",
                selectedByPartner = isRevealed && partnerChoice == "A",
                myName = myName,
                partnerName = partnerName,
                enabled = myChoice == null && !isRevealed && !busyAction,
                testTag = "quiz_option_a",
                onClick = { onSubmitChoice("A") }
            )

            QuizOptionCard(
                letter = "B",
                text = round.optionB,
                selectedByMe = myChoice == "B",
                selectedByPartner = isRevealed && partnerChoice == "B",
                myName = myName,
                partnerName = partnerName,
                enabled = myChoice == null && !isRevealed && !busyAction,
                testTag = "quiz_option_b",
                onClick = { onSubmitChoice("B") }
            )

            if (isRevealed) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isMatched) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isMatched) Icons.Rounded.Favorite else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isMatched) {
                                "Kompak banget! Kalian berdua sepakat memilih Opsi $myChoice."
                            } else {
                                "Beda selera! $myName pilih $myChoice, sedangkan $partnerName pilih $partnerChoice."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (myChoice != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Pilihanmu terkunci! Menunggu $partnerName menjawab untuk membuka hasil…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onNextQuestion,
                enabled = !busyAction,
                shape = RoundedCornerShape(16.dp),
                colors = if (isRevealed) ButtonDefaults.buttonColors()
                else ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quiz_next_round_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isRevealed) "Pertanyaan Berikutnya" else "Ganti Pertanyaan",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun QuizOptionCard(
    letter: String,
    text: String,
    selectedByMe: Boolean,
    selectedByPartner: Boolean,
    myName: String,
    partnerName: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val highlighted = selectedByMe || selectedByPartner
    val borderColor = when {
        selectedByMe -> MaterialTheme.colorScheme.primary
        selectedByPartner -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        selectedByMe -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        selectedByPartner -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selectedByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selectedByMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selectedByMe || selectedByPartner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedByMe) MiniVoterPill(label = myName, isMine = true)
                        if (selectedByPartner) MiniVoterPill(label = partnerName, isMine = false)
                    }
                }
            }

            if (selectedByMe) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Pilihanmu",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun MiniVoterPill(label: String, isMine: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuizHistoryRow(round: CoupleQuizRound) {
    val matched = round.matched()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (matched) Icons.Rounded.Favorite else Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = if (matched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = round.questionText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (matched) "Kompak pilih Opsi ${round.player1Answer}" else "Beda pilihan (${round.player1Answer} vs ${round.player2Answer})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
