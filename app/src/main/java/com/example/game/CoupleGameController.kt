package com.example.game

import com.example.data.CoupleQuizRound
import com.example.data.DekatRepository
import com.example.data.DrawGuessRound
import com.example.data.DrawGuessStatus
import com.example.data.QuizCategory
import com.example.data.QuizRoundStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CoupleGameMode(val label: String) {
    QUIZ("Seberapa Kenal"),
    DRAW("Tebak Gambar")
}

data class CoupleGamesUiState(
    val selectedGame: CoupleGameMode = CoupleGameMode.QUIZ,
    val selectedQuizCategory: QuizCategory? = null,
    val quizRounds: List<CoupleQuizRound> = emptyList(),
    val drawRounds: List<DrawGuessRound> = emptyList(),
    val localDraftStrokes: List<DrawStroke> = emptyList(),
    val drawRemainingSeconds: Int = 0,
    val busyAction: Boolean = false
) {
    val activeQuizRound: CoupleQuizRound?
        get() = quizRounds.firstOrNull()

    val revealedQuizRounds: List<CoupleQuizRound>
        get() = quizRounds.filter { it.resolvedStatus() == QuizRoundStatus.REVEALED && it.bothAnswered() }

    val quizMatchedCount: Int
        get() = revealedQuizRounds.count { it.matched() }

    val quizCompatibilityPercent: Int
        get() {
            val total = revealedQuizRounds.size
            if (total == 0) return 0
            return ((quizMatchedCount * 100.0) / total).toInt().coerceIn(0, 100)
        }

    val quizCurrentStreak: Int
        get() {
            var streak = 0
            for (round in revealedQuizRounds) {
                if (round.matched()) streak++ else break
            }
            return streak
        }

    val activeDrawRound: DrawGuessRound?
        get() = drawRounds.firstOrNull()

    val drawTotalWins: Int
        get() = drawRounds.count { it.resolvedStatus() == DrawGuessStatus.GUESSED && !it.winnerUid.isNullOrBlank() }

    fun myDrawWins(uid: String): Int =
        drawRounds.count { it.resolvedStatus() == DrawGuessStatus.GUESSED && it.winnerUid == uid }

    fun partnerDrawWins(uid: String): Int =
        drawRounds.count {
            it.resolvedStatus() == DrawGuessStatus.GUESSED &&
                !it.winnerUid.isNullOrBlank() &&
                it.winnerUid != uid
        }
}

class CoupleGameController(
    private val repository: DekatRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope,
    private val onNotifyMessage: (String) -> Unit,
    private val onNotifyError: (String) -> Unit
) {
    private val _gameState = MutableStateFlow(CoupleGamesUiState())
    val gameState: StateFlow<CoupleGamesUiState> = _gameState.asStateFlow()

    private var observedCoupleId: String = ""
    private var quizObserveJob: Job? = null
    private var drawObserveJob: Job? = null
    private var drawTimerJob: Job? = null
    private var strokeSyncJob: Job? = null
    private var lastSyncedDrawRoundId: String? = null
    private var lastTimedOutRoundId: String? = null

    fun observeCoupleGames(coupleId: String) {
        if (coupleId == observedCoupleId) return
        observedCoupleId = coupleId
        quizObserveJob?.cancel()
        drawObserveJob?.cancel()
        drawTimerJob?.cancel()
        strokeSyncJob?.cancel()
        lastSyncedDrawRoundId = null
        lastTimedOutRoundId = null

        if (coupleId.isBlank()) {
            _gameState.value = CoupleGamesUiState()
            return
        }

        quizObserveJob = scope.launch {
            repository.observeQuizRounds(coupleId, currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    onNotifyError("Gagal menyinkronkan kuis pasangan.")
                }
                .collect { rounds ->
                    _gameState.update { it.copy(quizRounds = rounds) }
                }
        }

        drawObserveJob = scope.launch {
            repository.observeDrawRounds(coupleId, currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    onNotifyError("Gagal menyinkronkan Tebak Gambar Live.")
                }
                .collect { rounds ->
                    val latest = rounds.firstOrNull()
                    val remoteStrokes = latest?.strokesJson?.let { CoupleGameCatalog.decodeStrokes(it) }.orEmpty()
                    val roundChanged = latest?.id != lastSyncedDrawRoundId
                    if (roundChanged) {
                        lastSyncedDrawRoundId = latest?.id
                    }
                    _gameState.update { state ->
                        val isDrawer = latest != null && latest.drawerUid == currentUserId && latest.resolvedStatus() == DrawGuessStatus.DRAWING
                        val updatedStrokes = when {
                            latest == null -> emptyList()
                            !isDrawer -> remoteStrokes
                            roundChanged -> remoteStrokes
                            remoteStrokes.isEmpty() && state.localDraftStrokes.isNotEmpty() && latest.strokesJson.isBlank() -> state.localDraftStrokes
                            else -> state.localDraftStrokes
                        }
                        state.copy(
                            drawRounds = rounds,
                            localDraftStrokes = updatedStrokes
                        )
                    }
                    syncDrawCountdown(coupleId, latest)
                }
        }
    }

    private fun syncDrawCountdown(coupleId: String, round: DrawGuessRound?) {
        drawTimerJob?.cancel()
        if (round == null || round.resolvedStatus() != DrawGuessStatus.DRAWING || round.roundEndsAtMillis <= 0L) {
            _gameState.update { it.copy(drawRemainingSeconds = 0) }
            return
        }

        drawTimerJob = scope.launch {
            while (true) {
                val remainingMs = round.roundEndsAtMillis - System.currentTimeMillis()
                val sec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                _gameState.update { it.copy(drawRemainingSeconds = sec) }
                if (remainingMs <= 0L) {
                    if (lastTimedOutRoundId != round.id) {
                        lastTimedOutRoundId = round.id
                        repository.finishDrawRoundTimeout(coupleId, round.id)
                    }
                    break
                }
                delay(500L)
            }
        }
    }

    fun selectGame(mode: CoupleGameMode) {
        _gameState.update { it.copy(selectedGame = mode) }
    }

    fun selectQuizCategory(category: QuizCategory?) {
        _gameState.update { it.copy(selectedQuizCategory = category) }
    }

    fun startNewQuizRound(
        coupleId: String,
        memberUids: List<String>,
        categoryOverride: QuizCategory? = null
    ) {
        if (coupleId.isBlank()) return
        scope.launch {
            _gameState.update { it.copy(busyAction = true) }
            val currentRounds = _gameState.value.quizRounds
            val chosenCategory = categoryOverride ?: _gameState.value.selectedQuizCategory
            val usedIds = currentRounds.map { it.questionId }.toSet()
            val question = CoupleGameCatalog.pickNextQuizQuestion(chosenCategory, usedIds)
            val nextRoundNumber = (currentRounds.maxOfOrNull { it.roundNumber } ?: 0L) + 1L

            repository.createQuizRound(
                coupleId = coupleId,
                memberUids = memberUids,
                category = question.category,
                questionId = question.id,
                questionText = question.question,
                optionA = question.optionA,
                optionB = question.optionB,
                roundNumber = nextRoundNumber
            ).onFailure { err ->
                onNotifyError(err.localizedMessage ?: "Gagal memulai ronde Seberapa Kenal.")
            }
            _gameState.update { it.copy(busyAction = false) }
        }
    }

    fun submitQuizChoice(coupleId: String, choice: String) {
        val round = _gameState.value.activeQuizRound ?: return
        if (round.resolvedStatus() == QuizRoundStatus.REVEALED) return
        if (!round.answerForUser(currentUserId).isNullOrBlank()) return

        scope.launch {
            _gameState.update { it.copy(busyAction = true) }
            repository.submitQuizAnswer(coupleId, round, choice)
                .onSuccess {
                    val partnerAlreadyAnswered = !round.partnerAnswerForUser(currentUserId).isNullOrBlank()
                    if (partnerAlreadyAnswered) {
                        val isMatch = round.partnerAnswerForUser(currentUserId) == choice
                        onNotifyMessage(
                            if (isMatch) "Kompak banget! Jawaban kalian cocok!"
                            else "Beda selera! Seru nih buat dibahas."
                        )
                    } else {
                        onNotifyMessage("Jawabanmu terkunci! Menunggu jawaban pasangan…")
                    }
                }
                .onFailure { err ->
                    onNotifyError(err.localizedMessage ?: "Gagal menyimpan jawaban.")
                }
            _gameState.update { it.copy(busyAction = false) }
        }
    }

    fun startNewDrawRound(
        coupleId: String,
        memberUids: List<String>,
        drawerName: String
    ) {
        if (coupleId.isBlank()) return
        scope.launch {
            _gameState.update { it.copy(busyAction = true, localDraftStrokes = emptyList()) }
            val usedWords = _gameState.value.drawRounds
                .take(15)
                .map { CoupleGameCatalog.normalizeWord(it.secretWord) }
                .toSet()
            val prompt = CoupleGameCatalog.pickNextDrawPrompt(usedWords)

            repository.createDrawRound(
                coupleId = coupleId,
                memberUids = memberUids,
                drawerName = drawerName,
                secretWord = prompt.word,
                hintCategory = prompt.category,
                durationMillis = 60_000L
            ).onSuccess {
                onNotifyMessage("Giliranmu menggambar! Pasangan sedang menebak live.")
            }.onFailure { err ->
                onNotifyError(err.localizedMessage ?: "Gagal memulai ronde Tebak Gambar.")
            }
            _gameState.update { it.copy(busyAction = false) }
        }
    }

    fun swapCurrentDrawWord(coupleId: String) {
        val round = _gameState.value.activeDrawRound ?: return
        if (round.drawerUid != currentUserId || round.resolvedStatus() != DrawGuessStatus.DRAWING) return
        scope.launch {
            _gameState.update { it.copy(busyAction = true, localDraftStrokes = emptyList()) }
            val usedWords = _gameState.value.drawRounds
                .take(15)
                .map { CoupleGameCatalog.normalizeWord(it.secretWord) }
                .toSet() + CoupleGameCatalog.normalizeWord(round.secretWord)
            val prompt = CoupleGameCatalog.pickNextDrawPrompt(usedWords)

            repository.swapDrawWord(
                coupleId = coupleId,
                roundId = round.id,
                newSecretWord = prompt.word,
                newHintCategory = prompt.category,
                durationMillis = 60_000L
            ).onSuccess {
                onNotifyMessage("Kata diganti & kanvas dibersihkan!")
            }.onFailure { err ->
                onNotifyError(err.localizedMessage ?: "Gagal mengganti kata.")
            }
            _gameState.update { it.copy(busyAction = false) }
        }
    }

    fun updateLocalStrokesAndSync(
        coupleId: String,
        strokes: List<DrawStroke>,
        immediate: Boolean
    ) {
        val round = _gameState.value.activeDrawRound ?: return
        if (round.drawerUid != currentUserId || round.resolvedStatus() != DrawGuessStatus.DRAWING) return

        _gameState.update { it.copy(localDraftStrokes = strokes) }
        val encoded = CoupleGameCatalog.encodeStrokes(strokes)

        strokeSyncJob?.cancel()
        strokeSyncJob = scope.launch {
            if (!immediate) {
                delay(180L)
            }
            repository.updateDrawStrokes(coupleId, round.id, encoded)
        }
    }

    fun undoLastStroke(coupleId: String) {
        val current = _gameState.value.localDraftStrokes
        if (current.isEmpty()) return
        updateLocalStrokesAndSync(coupleId, current.dropLast(1), immediate = true)
    }

    fun clearCanvas(coupleId: String) {
        if (_gameState.value.localDraftStrokes.isEmpty()) return
        updateLocalStrokesAndSync(coupleId, emptyList(), immediate = true)
    }

    fun submitDrawGuess(coupleId: String, guessText: String) {
        val round = _gameState.value.activeDrawRound ?: return
        if (round.drawerUid == currentUserId || round.resolvedStatus() != DrawGuessStatus.DRAWING) return
        val cleaned = guessText.trim()
        if (cleaned.isEmpty()) return

        val isCorrect = CoupleGameCatalog.isGuessMatch(cleaned, round.secretWord)
        scope.launch {
            _gameState.update { it.copy(busyAction = true) }
            repository.submitDrawGuess(coupleId, round, cleaned, isCorrect)
                .onSuccess {
                    if (isCorrect) {
                        onNotifyMessage("Tepat sekali! Jawabannya \"${round.secretWord}\"!")
                    } else {
                        onNotifyMessage("Belum tepat, coba tebak lagi!")
                    }
                }
                .onFailure { err ->
                    onNotifyError(err.localizedMessage ?: "Gagal mengirim tebakan.")
                }
            _gameState.update { it.copy(busyAction = false) }
        }
    }

    fun shutdown() {
        quizObserveJob?.cancel()
        drawObserveJob?.cancel()
        drawTimerJob?.cancel()
        strokeSyncJob?.cancel()
        observedCoupleId = ""
    }
}
