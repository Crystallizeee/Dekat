package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hub.CoupleHubCatalog
import com.example.hub.CoupleHubUiState
import com.example.hub.DailyQuestionEntry
import com.example.hub.WheelCategory
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val WHEEL_SLICE_COLORS = listOf(
    Color(0xFFC85A3F), // Warm Coral
    Color(0xFFE8A87C), // Peach Terracotta
    Color(0xFF419D78), // Sage Teal
    Color(0xFFE0B145), // Warm Honey
    Color(0xFF7B6D8D), // Soft Plum
    Color(0xFF4B82A6), // Coastal Blue
    Color(0xFFD96C8A), // Dusty Rose
    Color(0xFF7FA650)  // Olive Green
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpinWheelSection(
    hubState: CoupleHubUiState,
    onSelectCategory: (WheelCategory) -> Unit,
    onAddOption: (String) -> Unit,
    onRemoveOption: (Int) -> Unit,
    onSpinCompleted: (String) -> Unit
) {
    val options = hubState.wheelOptions
    var newOptionText by remember { mutableStateOf("") }
    var targetRotation by remember { mutableFloatStateOf(0f) }
    var isSpinning by remember { mutableStateOf(false) }
    var pendingWinner by remember { mutableStateOf<String?>(null) }

    val animatedRotation by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = tween(
            durationMillis = 3200,
            easing = CubicBezierEasing(0.14f, 0.88f, 0.22f, 1.0f)
        ),
        finishedListener = {
            if (isSpinning) {
                isSpinning = false
                pendingWinner?.let { win ->
                    onSpinCompleted(win)
                    pendingWinner = null
                }
            }
        },
        label = "wheel_rotation"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        // Category Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WheelCategory.entries.forEach { cat ->
                FilterChip(
                    selected = hubState.wheelCategory == cat,
                    onClick = { if (!isSpinning) onSelectCategory(cat) },
                    label = { Text(cat.label) },
                    modifier = Modifier.testTag("wheel_cat_${cat.name.lowercase()}")
                )
            }
        }

        // Interactive Wheel Card
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Roda Putar anti-\"Terserah\"",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // Spinning Wheel Canvas + Top Pointer
                Box(
                    modifier = Modifier.size(268.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        val count = options.size.coerceAtLeast(2)
                        val sweep = 360f / count
                        val diameter = size.minDimension
                        val radius = diameter / 2f
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

                        rotate(degrees = animatedRotation) {
                            options.forEachIndexed { index, label ->
                                val startAngle = -90f + index * sweep
                                drawArc(
                                    color = WHEEL_SLICE_COLORS[index % WHEEL_SLICE_COLORS.size],
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = true,
                                    topLeft = topLeft,
                                    size = Size(diameter, diameter)
                                )

                                // Slice Text
                                val midAngleRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
                                val textR = radius * 0.62f
                                val tx = center.x + (textR * cos(midAngleRad)).toFloat()
                                val ty = center.y + (textR * sin(midAngleRad)).toFloat()
                                drawContext.canvas.nativeCanvas.apply {
                                    save()
                                    rotate((startAngle + sweep / 2f) + 90f, tx, ty)
                                    val paint = Paint().apply {
                                        color = android.graphics.Color.WHITE
                                        textSize = if (count <= 6) 30f else 24f
                                        textAlign = Paint.Align.CENTER
                                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                        isAntiAlias = true
                                    }
                                    val shortLabel = if (label.length > 13) label.take(12) + "…" else label
                                    drawText(shortLabel, tx, ty + 8f, paint)
                                    restore()
                                }
                            }
                        }

                        // Center hub circle
                        drawCircle(
                            color = Color(0xFFFFFDF9),
                            radius = radius * 0.16f,
                            center = center
                        )
                        drawCircle(
                            color = Color(0xFFC85A3F),
                            radius = radius * 0.08f,
                            center = center
                        )
                    }

                    // Top indicator pointer triangle
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .size(28.dp)
                    ) {
                        val pointer = Path().apply {
                            moveTo(size.width / 2f, size.height)
                            lineTo(2f, 2f)
                            lineTo(size.width - 2f, 2f)
                            close()
                        }
                        drawPath(pointer, color = Color(0xFF2D2322))
                    }
                }

                Button(
                    onClick = {
                        if (isSpinning || options.size < 2) return@Button
                        val chosenIndex = Random.nextInt(options.size)
                        val sweep = 360f / options.size
                        // Center of chosenIndex starts at (chosenIndex + 0.5) * sweep clockwise from top (-90 deg)
                        // To align it with top (0 deg clockwise), target mod 360 = (360 - (chosenIndex + 0.5) * sweep)
                        val desiredMod = ((360f - (chosenIndex + 0.5f) * sweep) % 360f + 360f) % 360f
                        val currentMod = ((targetRotation % 360f) + 360f) % 360f
                        val delta = ((desiredMod - currentMod) + 360f) % 360f
                        val extraSpins = (4 + Random.nextInt(3)) * 360f
                        pendingWinner = options[chosenIndex]
                        isSpinning = true
                        targetRotation += extraSpins + delta
                    },
                    enabled = !isSpinning && options.size >= 2,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("wheel_spin_button")
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSpinning) "Sedang Memutar…" else "Putar Roda Sekarang!",
                        fontWeight = FontWeight.Bold
                    )
                }

                // Latest Spin Winner Banner
                val latestSpin = hubState.wheelSpins.firstOrNull()
                if (latestSpin != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Terpilih: ${latestSpin.winnerOption}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Diputar oleh ${latestSpin.spunByName} • ${latestSpin.resolvedCategory().label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Customize Options Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Daftar Pilihan (${options.size}/10)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    options.forEachIndexed { idx, opt ->
                        InputChip(
                            selected = false,
                            onClick = { if (!isSpinning && options.size > 2) onRemoveOption(idx) },
                            label = { Text(opt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (options.size > 2) {
                                { Icon(Icons.Rounded.Close, contentDescription = "Hapus $opt", modifier = Modifier.size(15.dp)) }
                            } else null
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newOptionText,
                        onValueChange = { newOptionText = it },
                        placeholder = { Text("Tambah pilihan baru…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("wheel_add_option_input")
                    )
                    IconButton(
                        onClick = {
                            if (newOptionText.isNotBlank()) {
                                onAddOption(newOptionText)
                                newOptionText = ""
                            }
                        },
                        enabled = newOptionText.isNotBlank() && options.size < 10 && !isSpinning,
                        colors = IconButtonDefaults.filledIconButtonColors(),
                        modifier = Modifier.size(50.dp).testTag("wheel_add_option_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah pilihan")
                    }
                }
            }
        }
    }
}

// --- PERTANYAAN HARIAN & STREAK PASANGAN ---

@Composable
fun DailyQuestionSection(
    hubState: CoupleHubUiState,
    currentUserId: String,
    myName: String,
    partnerName: String,
    onSubmitAnswer: (String) -> Unit
) {
    val todayEntry = hubState.todayDailyEntry
    val todayPrompt = hubState.todayPrompt
    val myAnswer = todayEntry?.myAnswer(currentUserId)
    val partnerAnswer = todayEntry?.partnerAnswer(currentUserId)
    val bothAnswered = todayEntry?.bothAnswered() == true

    var draftAnswer by remember(hubState.todayDateKey) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        // Streak Header Banner
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Streak Harian Berdua",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${hubState.dailyStreak} Hari Berturut-turut",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Jawab pertanyaan setiap hari supaya streak terus menyala!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = "Api streak harian",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp).size(28.dp)
                    )
                }
            }
        }

        // Today's Question Card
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
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Pertanyaan Hari Ini • ${CoupleHubCatalog.todayReadableLabel()}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.QuestionAnswer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = todayEntry?.questionText ?: todayPrompt.text,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (myAnswer.isNullOrBlank()) {
                    OutlinedTextField(
                        value = draftAnswer,
                        onValueChange = { draftAnswer = it },
                        label = { Text("Jawaban tulusmu untuk $partnerName") },
                        placeholder = { Text("Tulis jawabanmu di sini…") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("daily_answer_input")
                    )
                    Button(
                        onClick = {
                            if (draftAnswer.isNotBlank()) {
                                onSubmitAnswer(draftAnswer)
                                draftAnswer = ""
                            }
                        },
                        enabled = draftAnswer.isNotBlank() && !hubState.busyAction,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("daily_answer_submit")
                    ) {
                        Text("Kunci Jawabanku", fontWeight = FontWeight.Bold)
                    }
                } else {
                    DailyAnswerBubble(author = myName, text = myAnswer, isMine = true)

                    if (bothAnswered && !partnerAnswer.isNullOrBlank()) {
                        DailyAnswerBubble(author = partnerName, text = partnerAnswer, isMine = false)
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (partnerAnswer.isNullOrBlank()) Icons.Rounded.HourglassTop else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Jawaban $partnerName akan terbuka otomatis begitu dia selesai menjawab hari ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Past Completed Daily Reflections
        val pastEntries = hubState.dailyQuestions.filter { it.dateKey != hubState.todayDateKey && it.bothAnswered() }.take(5)
        if (pastEntries.isNotEmpty()) {
            Text(
                text = "Arsip Jawaban Sebelumnya",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            pastEntries.forEach { entry ->
                PastDailyCard(entry = entry, currentUserId = currentUserId, myName = myName, partnerName = partnerName)
            }
        }
    }
}

@Composable
private fun DailyAnswerBubble(author: String, text: String, isMine: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isMine) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = author,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PastDailyCard(
    entry: DailyQuestionEntry,
    currentUserId: String,
    myName: String,
    partnerName: String
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = CoupleHubCatalog.formatDateKeyReadable(entry.dateKey),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = entry.questionText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            entry.myAnswer(currentUserId)?.let { ans ->
                Text("$myName: $ans", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            entry.partnerAnswer(currentUserId)?.let { ans ->
                Text("$partnerName: $ans", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
