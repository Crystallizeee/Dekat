package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PrivacyMode(val label: String, val shortLabel: String, val description: String) {
    PRECISE(
        label = "Lokasi Akurat",
        shortLabel = "Akurat",
        description = "Bagikan posisi tepat secara real-time kepada pasanganmu."
    ),
    APPROXIMATE(
        label = "Area Perkiraan",
        shortLabel = "Perkiraan",
        description = "Tampilkan radius kabur sekitar 1,5–2 km agar privasi titik tepat terjaga."
    ),
    HIDDEN(
        label = "Sembunyikan Total",
        shortLabel = "Privat",
        description = "Hentikan siaran koordinat dan sembunyikan pin di peta pasangan."
    );

    companion object {
        fun fromRaw(raw: String?): PrivacyMode =
            entries.firstOrNull { it.name == raw } ?: PRECISE
    }
}

enum class PowerMode(
    val label: String,
    val description: String,
    val intervalMs: Long,
    val minDistanceMeters: Float,
    val historyMinDistanceMeters: Double,
    val historyMinIntervalMs: Long
) {
    POWER_SAVER(
        label = "Hemat Baterai",
        description = "Pembaruan tiap ~60 dtk atau pindah >50 m. Sangat irit daya.",
        intervalMs = 60_000L,
        minDistanceMeters = 50f,
        historyMinDistanceMeters = 120.0,
        historyMinIntervalMs = 5 * 60_000L
    ),
    BALANCED(
        label = "Seimbang (Disarankan)",
        description = "Pembaruan tiap ~20 dtk atau pindah >25 m. Optimal harian.",
        intervalMs = 20_000L,
        minDistanceMeters = 25f,
        historyMinDistanceMeters = 60.0,
        historyMinIntervalMs = 2 * 60_000L
    ),
    HIGH_ACCURACY(
        label = "Presisi Tinggi",
        description = "Pembaruan cepat tiap ~10 dtk atau pindah >10 m saat di perjalanan.",
        intervalMs = 10_000L,
        minDistanceMeters = 10f,
        historyMinDistanceMeters = 35.0,
        historyMinIntervalMs = 60_000L
    );

    companion object {
        fun fromRaw(raw: String?): PowerMode =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class SafeZoneIcon(val label: String) {
    HOME("Rumah"),
    WORK("Kantor"),
    SCHOOL("Kampus"),
    CAFE("Kafe"),
    HEART("Favorit");

    companion object {
        fun fromRaw(raw: String?): SafeZoneIcon =
            entries.firstOrNull { it.name == raw } ?: HEART
    }
}

enum class MomentCategory(val label: String) {
    DATE("Kencan"),
    ANNIVERSARY("Anniversary"),
    TRAVEL("Liburan"),
    FOOD("Kuliner"),
    MEMORY("Kenangan");

    companion object {
        fun fromRaw(raw: String?): MomentCategory =
            entries.firstOrNull { it.name == raw } ?: MEMORY
    }
}

enum class ChatMessageType {
    TEXT,
    QUICK_STATUS,
    LOCATION_PIN,
    SOS_ALERT,
    PHOTO,
    VOICE_NOTE;

    companion object {
        fun fromRaw(raw: String?): ChatMessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val coupleId: String = "",
    val privacyMode: String = PrivacyMode.PRECISE.name,
    val privacyRadiusMeters: Long = 1500L,
    val privacyUntilMillis: Long = 0L,
    val privacyScheduleEnabled: Boolean = false,
    val privacyScheduleMode: String = PrivacyMode.APPROXIMATE.name,
    val privacyScheduleStartHour: Long = 22L,
    val privacyScheduleEndHour: Long = 6L,
    val powerMode: String = PowerMode.BALANCED.name,
    val autoPowerSaverEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPrivacyMode(): PrivacyMode = PrivacyMode.fromRaw(privacyMode)
    fun resolvedScheduleMode(): PrivacyMode {
        val m = PrivacyMode.fromRaw(privacyScheduleMode)
        return if (m == PrivacyMode.HIDDEN) PrivacyMode.HIDDEN else PrivacyMode.APPROXIMATE
    }
    fun resolvedPowerMode(): PowerMode = PowerMode.fromRaw(powerMode)
}

@Keep
@IgnoreExtraProperties
data class CoupleRoom(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val partnerUid: String? = null,
    val memberUids: List<String> = emptyList(),
    val inviteCode: String = "",
    val maxSafeDistanceMeters: Long = 5000L,
    val safeDistanceAlertEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberPresence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val coupleId: String = "",
    val displayName: String = "",
    val privacyMode: String = PrivacyMode.PRECISE.name,
    val privacyRadiusMeters: Long = 1500L,
    val privacyUntilMillis: Long = 0L,
    val powerMode: String = PowerMode.BALANCED.name,
    val batteryPercent: Long = 100L,
    val charging: Boolean = false,
    val sosActive: Boolean = false,
    val sosTriggeredAtMillis: Long = 0L,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyMeters: Double? = null,
    val locationLabel: String? = null,
    val statusText: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPrivacyMode(): PrivacyMode = PrivacyMode.fromRaw(privacyMode)
    fun resolvedPowerMode(): PowerMode = PowerMode.fromRaw(powerMode)
    fun hasCoordinates(): Boolean = lat != null && lng != null && (resolvedPrivacyMode() != PrivacyMode.HIDDEN || sosActive)
}

@Keep
@IgnoreExtraProperties
data class LocationHistoryPoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val dateKey: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val placeLabel: String? = null,
    val privacyApplied: String = PrivacyMode.PRECISE.name,
    val batteryPercent: Long = 100L,
    @ServerTimestamp val recordedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafeZone(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val iconType: String = SafeZoneIcon.HOME.name,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val radiusMeters: Long = 300L,
    val notifyOnEnter: Boolean = true,
    val notifyOnExit: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedIcon(): SafeZoneIcon = SafeZoneIcon.fromRaw(iconType)
}

@Keep
@IgnoreExtraProperties
data class SharedMoment(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val note: String? = null,
    val category: String = MomentCategory.DATE.name,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val placeLabel: String? = null,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedCategory(): MomentCategory = MomentCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = ChatMessageType.TEXT.name,
    val text: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val locationLabel: String? = null,
    val mediaBase64: String? = null,
    val audioDurationSec: Long? = null,
    val reaction: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedType(): ChatMessageType = ChatMessageType.fromRaw(messageType)
}

enum class CallType(val label: String) {
    VIDEO("Video Call"),
    VOICE("Panggilan Suara");

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: VIDEO
    }
}

enum class CallStatus(val label: String) {
    RINGING("Berdering…"),
    CONNECTED("Terhubung"),
    ENDED("Panggilan Berakhir"),
    DECLINED("Ditolak"),
    MISSED("Tidak Terjawab");

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class VideoCallSession(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String? = null,
    val callType: String = CallType.VIDEO.name,
    val status: String = CallStatus.RINGING.name,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): CallType = CallType.fromRaw(callType)
    fun resolvedStatus(): CallStatus = CallStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class CallIceCandidate(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val callId: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class QuizCategory(val label: String) {
    SANTAI("Santai"),
    ROMANTIS("Romantis"),
    KENCAN("Kencan"),
    SERU("Seru");

    companion object {
        fun fromRaw(raw: String?): QuizCategory =
            entries.firstOrNull { it.name == raw } ?: SANTAI
    }
}

enum class QuizRoundStatus {
    PLAYING,
    REVEALED;

    companion object {
        fun fromRaw(raw: String?): QuizRoundStatus =
            entries.firstOrNull { it.name == raw } ?: PLAYING
    }
}

@Keep
@IgnoreExtraProperties
data class CoupleQuizRound(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val category: String = QuizCategory.SANTAI.name,
    val questionId: String = "",
    val questionText: String = "",
    val optionA: String = "",
    val optionB: String = "",
    val player1Uid: String = "",
    val player1Answer: String? = null,
    val player2Uid: String? = null,
    val player2Answer: String? = null,
    val roundNumber: Long = 1L,
    val status: String = QuizRoundStatus.PLAYING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): QuizCategory = QuizCategory.fromRaw(category)
    fun resolvedStatus(): QuizRoundStatus = QuizRoundStatus.fromRaw(status)

    fun answerForUser(uid: String): String? = when (uid) {
        player1Uid -> player1Answer
        else -> player2Answer
    }

    fun partnerAnswerForUser(uid: String): String? = when (uid) {
        player1Uid -> player2Answer
        else -> player1Answer
    }

    fun bothAnswered(): Boolean = !player1Answer.isNullOrBlank() && !player2Answer.isNullOrBlank()
    fun matched(): Boolean = bothAnswered() && player1Answer == player2Answer
}

enum class DrawGuessStatus(val label: String) {
    DRAWING("Sedang Menggambar"),
    GUESSED("Tertebak!"),
    TIMEOUT("Waktu Habis");

    companion object {
        fun fromRaw(raw: String?): DrawGuessStatus =
            entries.firstOrNull { it.name == raw } ?: DRAWING
    }
}

@Keep
@IgnoreExtraProperties
data class DrawGuessRound(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val drawerUid: String = "",
    val drawerName: String = "",
    val guesserUid: String? = null,
    val secretWord: String = "",
    val hintCategory: String = "",
    val strokesJson: String = "",
    val lastGuess: String? = null,
    val lastGuessBy: String? = null,
    val guessCount: Long = 0L,
    val winnerUid: String? = null,
    val status: String = DrawGuessStatus.DRAWING.name,
    val roundEndsAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): DrawGuessStatus = DrawGuessStatus.fromRaw(status)
}


