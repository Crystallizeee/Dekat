package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.DrawGuessRound
import com.example.data.DrawGuessStatus
import com.example.game.CoupleGameCatalog
import com.example.game.CoupleGamesUiState
import com.example.game.DrawStroke
import com.example.game.NormalizedPoint

private val INK_PALETTE = listOf(
    "#2D2322", // Espresso Charcoal
    "#C85A3F", // Dekat Coral
    "#2E7D6B", // Forest Teal
    "#D99026", // Warm Honey Gold
    "#3B6EB5", // Coastal Blue
    "#9E427A"  // Berry Rose
)

private val BRUSH_WIDTHS = listOf(5f, 10f, 16f)

@Composable
fun DrawGuessGameSection(
    gameState: CoupleGamesUiState,
    currentUserId: String,
    myName: String,
    partnerName: String,
    onStartNewRound: () -> Unit,
    onSwapWord: () -> Unit,
    onUpdateStrokes: (List<DrawStroke>, Boolean) -> Unit,
    onUndoStroke: () -> Unit,
    onClearCanvas: () -> Unit,
    onSubmitGuess: (String) -> Unit
) {
    val activeRound = gameState.activeDrawRound
    val myWins = gameState.myDrawWins(currentUserId)
    val partnerWins = gameState.partnerDrawWins(currentUserId)

    // Scoreboard Card
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = "Skor Tebak Gambar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp).size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Skor Tebak Gambar",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${gameState.drawTotalWins} ronde berhasil ditebak",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScorePill(label = myName, score = myWins, highlight = true)
                ScorePill(label = partnerName, score = partnerWins, highlight = false)
            }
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
                    imageVector = Icons.Rounded.Brush,
                    contentDescription = "Mulai Tebak Gambar",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "Tebak Gambar Live",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Satu orang menggambar petunjuk rahasia di kanvas selama 60 detik, dan pasangan menebak langsung secara real-time!",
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
                        .testTag("draw_start_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Mulai Giliranku Menggambar", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    ActiveDrawRoundCard(
        round = activeRound,
        strokes = gameState.localDraftStrokes,
        remainingSeconds = gameState.drawRemainingSeconds,
        currentUserId = currentUserId,
        partnerName = partnerName,
        busyAction = gameState.busyAction,
        onStartNewRound = onStartNewRound,
        onSwapWord = onSwapWord,
        onUpdateStrokes = onUpdateStrokes,
        onUndoStroke = onUndoStroke,
        onClearCanvas = onClearCanvas,
        onSubmitGuess = onSubmitGuess
    )
}

@Composable
private fun ScorePill(label: String, score: Int, highlight: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label.take(8),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActiveDrawRoundCard(
    round: DrawGuessRound,
    strokes: List<DrawStroke>,
    remainingSeconds: Int,
    currentUserId: String,
    partnerName: String,
    busyAction: Boolean,
    onStartNewRound: () -> Unit,
    onSwapWord: () -> Unit,
    onUpdateStrokes: (List<DrawStroke>, Boolean) -> Unit,
    onUndoStroke: () -> Unit,
    onClearCanvas: () -> Unit,
    onSubmitGuess: (String) -> Unit
) {
    val isDrawer = round.drawerUid == currentUserId
    val status = round.resolvedStatus()
    val isDrawingActive = status == DrawGuessStatus.DRAWING

    var activeColorHex by remember { mutableStateOf(INK_PALETTE.first()) }
    var activeBrushWidth by remember { mutableFloatStateOf(BRUSH_WIDTHS[1]) }
    var guessInput by remember(round.id) { mutableStateOf("") }

    val latestStrokes by rememberUpdatedState(strokes)
    val latestColorHex by rememberUpdatedState(activeColorHex)
    val latestBrushWidth by rememberUpdatedState(activeBrushWidth)
    val latestOnUpdateStrokes by rememberUpdatedState(onUpdateStrokes)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header: Role & Countdown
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
                        text = if (isDrawer) "Giliranmu Menggambar" else "${round.drawerName} Menggambar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isDrawingActive && remainingSeconds <= 10) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Sisa waktu",
                            tint = if (isDrawingActive && remainingSeconds <= 10) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isDrawingActive) "${remainingSeconds}d" else status.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isDrawingActive && remainingSeconds <= 10) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }

            // Secret Word Banner (Drawer sees word; Guesser sees category + blanks until round ends)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kategori: ${round.hintCategory}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isDrawer || !isDrawingActive) {
                                round.secretWord
                            } else {
                                CoupleGameCatalog.buildWordMask(round.secretWord)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (isDrawer && isDrawingActive) {
                        OutlinedButton(
                            onClick = onSwapWord,
                            enabled = !busyAction,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("draw_swap_word_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ganti Kata", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Drawing Canvas (1:1 aspect ratio so normalized coordinates stay faithful across phones)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFFFFCF7),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f)
                    .clip(RoundedCornerShape(20.dp))
                    .testTag("draw_canvas_box")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(round.id, isDrawer, isDrawingActive) {
                                if (!isDrawer || !isDrawingActive) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val startPt = NormalizedPoint(
                                        x = (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        y = (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                    val activePoints = mutableListOf(startPt)
                                    val baseStrokes = latestStrokes
                                    latestOnUpdateStrokes(
                                        baseStrokes + DrawStroke(latestColorHex, latestBrushWidth, activePoints.toList()),
                                        false
                                    )

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val nextPt = NormalizedPoint(
                                            x = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            y = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                        val prev = activePoints.last()
                                        val dx = nextPt.x - prev.x
                                        val dy = nextPt.y - prev.y
                                        if (dx * dx + dy * dy >= 0.00014f && activePoints.size < 160) {
                                            activePoints.add(nextPt)
                                            latestOnUpdateStrokes(
                                                baseStrokes + DrawStroke(latestColorHex, latestBrushWidth, activePoints.toList()),
                                                false
                                            )
                                        }
                                        change.consume()
                                    }

                                    latestOnUpdateStrokes(
                                        baseStrokes + DrawStroke(latestColorHex, latestBrushWidth, activePoints.toList()),
                                        true
                                    )
                                }
                            }
                    ) {
                        strokes.forEach { stroke ->
                            val strokeColor = parseHexColor(stroke.colorHex)
                            val strokePx = stroke.strokeWidth.dp.toPx() * 0.65f
                            if (stroke.points.size == 1) {
                                val pt = stroke.points.first()
                                drawCircle(
                                    color = strokeColor,
                                    radius = strokePx / 2f,
                                    center = Offset(pt.x * size.width, pt.y * size.height)
                                )
                            } else if (stroke.points.size >= 2) {
                                val path = Path().apply {
                                    val first = stroke.points.first()
                                    moveTo(first.x * size.width, first.y * size.height)
                                    for (i in 1 until stroke.points.size) {
                                        val pt = stroke.points[i]
                                        lineTo(pt.x * size.width, pt.y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = strokeColor,
                                    style = Stroke(
                                        width = strokePx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }

                    if (strokes.isEmpty() && isDrawingActive) {
                        Text(
                            text = if (isDrawer) "Coret jarimu di sini untuk menggambar…"
                            else "Menunggu ${round.drawerName} mulai menggambar…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }

            // Drawer Tools (Palette + Brush Sizes + Undo + Clear)
            if (isDrawer && isDrawingActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        INK_PALETTE.forEach { hex ->
                            val isSelected = activeColorHex == hex
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable { activeColorHex = hex }
                                    .testTag("draw_color_${hex.removePrefix("#")}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = onUndoStroke,
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier.size(40.dp).testTag("draw_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Batalkan goresan",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onClearCanvas,
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier.size(40.dp).testTag("draw_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Bersihkan kanvas",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Brush thickness selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tebal kuas:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BRUSH_WIDTHS.forEachIndexed { idx, w ->
                        val selected = activeBrushWidth == w
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { activeBrushWidth = w }
                                .testTag("draw_brush_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size((w * 0.9f).dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(activeColorHex))
                                )
                            }
                        }
                    }
                }
            }

            // Latest Guess Feedback Bubble (visible to both)
            if (!round.lastGuess.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (status == DrawGuessStatus.GUESSED) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (status == DrawGuessStatus.GUESSED) {
                            "Tebakan benar: \"${round.lastGuess}\" (${round.guessCount} percobaan)!"
                        } else {
                            "Tebakan terakhir (#${round.guessCount}): \"${round.lastGuess}\" — belum tepat!"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Guesser Input Field while round is active
            if (!isDrawer && isDrawingActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = guessInput,
                        onValueChange = { guessInput = it },
                        placeholder = { Text("Ketik tebakanmu…") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (guessInput.isNotBlank()) {
                                    onSubmitGuess(guessInput)
                                    guessInput = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("draw_guess_input")
                    )
                    IconButton(
                        onClick = {
                            if (guessInput.isNotBlank()) {
                                onSubmitGuess(guessInput)
                                guessInput = ""
                            }
                        },
                        enabled = guessInput.isNotBlank() && !busyAction,
                        colors = IconButtonDefaults.filledIconButtonColors(),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("draw_guess_submit")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim tebakan"
                        )
                    }
                }
            }

            // Round Finished Result + Swap Turn CTA
            if (!isDrawingActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (status == DrawGuessStatus.GUESSED) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (status == DrawGuessStatus.GUESSED) {
                                "Hore! Gambar Berhasil Ditebak!"
                            } else {
                                "Waktu Habis!"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Kata rahasianya adalah \"${round.secretWord}\". Yuk tukar giliran biar makin seru bareng $partnerName!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Button(
                    onClick = onStartNewRound,
                    enabled = !busyAction,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("draw_next_round_button")
                ) {
                    Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isDrawer) "Gambar Lagi Ronde Baru" else "Giliranku Menggambar!",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun parseHexColor(hex: String): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(Color(0xFF2D2322))
}
