package com.example.hub

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class PetSpecies(val label: String, val defaultName: String) {
    DOG("Anjing Corgi", "Boba"),
    CAT("Kucing", "Mochi"),
    BUNNY("Kelinci", "Milo");

    companion object {
        fun fromRaw(raw: String?): PetSpecies =
            entries.firstOrNull { it.name == raw } ?: DOG
    }
}

enum class PetBedType(
    val label: String,
    val price: Long,
    val restEnergyBonus: Long,
    val restHappinessBonus: Long,
    val description: String,
    val badgeEmoji: String
) {
    NONE(
        label = "Lantai Hangat",
        price = 0L,
        restEnergyBonus = 0L,
        restHappinessBonus = 0L,
        description = "Alas standar tanpa kasur",
        badgeEmoji = "🏠"
    ),
    KNIT_RUG(
        label = "Karpet Rajut Hangat",
        price = 40L,
        restEnergyBonus = 6L,
        restHappinessBonus = 2L,
        description = "Rajutan lembut (+6 energi & +2 bahagia saat tidur)",
        badgeEmoji = "🧶"
    ),
    DONUT_PLUSH(
        label = "Kasur Donat Empuk",
        price = 80L,
        restEnergyBonus = 12L,
        restHappinessBonus = 4L,
        description = "Bantal donat fluffy (+12 energi & +4 bahagia)",
        badgeEmoji = "🍩"
    ),
    CLOUD_PILLOW(
        label = "Bantal Awan Lembut",
        price = 120L,
        restEnergyBonus = 16L,
        restHappinessBonus = 6L,
        description = "Empuk seperti awan (+16 energi & +6 bahagia)",
        badgeEmoji = "☁️"
    ),
    WOODEN_CRIB(
        label = "Ranjang Kayu Estetik",
        price = 170L,
        restEnergyBonus = 20L,
        restHappinessBonus = 8L,
        description = "Kayu oak hangat + kasur empuk (+20 energi & +8 bahagia)",
        badgeEmoji = "🛏️"
    ),
    ROYAL_CANOPY(
        label = "Singgasana Sultan",
        price = 250L,
        restEnergyBonus = 28L,
        restHappinessBonus = 12L,
        description = "Kasur beludru mewah bermahkota (+28 energi & +12 bahagia)",
        badgeEmoji = "👑"
    );

    companion object {
        fun fromRaw(raw: String?): PetBedType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class PetWalkDestination(
    val label: String,
    val subtitle: String,
    val distanceMeters: Int,
    val energyCost: Long,
    val hungerCost: Long,
    val dirtCost: Long,
    val baseCoins: Long,
    val baseXp: Long,
    val happinessGain: Long,
    val emoji: String
) {
    TAMAN_KOTA(
        label = "Taman Kota Pagi",
        subtitle = "Rumput hijau, kupu-kupu & angin sejuk",
        distanceMeters = 150,
        energyCost = 14L,
        hungerCost = 8L,
        dirtCost = 12L,
        baseCoins = 25L,
        baseXp = 24L,
        happinessGain = 18L,
        emoji = "🌳"
    ),
    PANTAI_SENJA(
        label = "Pantai Senja",
        subtitle = "Ombak hangat, pasir keemasan & sunset",
        distanceMeters = 200,
        energyCost = 18L,
        hungerCost = 10L,
        dirtCost = 18L,
        baseCoins = 34L,
        baseXp = 30L,
        happinessGain = 22L,
        emoji = "🏖️"
    ),
    KAFE_SORE(
        label = "Jalanan Kafe Sore",
        subtitle = "Lampu temaram, aroma kopi & trotoar estetik",
        distanceMeters = 250,
        energyCost = 22L,
        hungerCost = 12L,
        dirtCost = 10L,
        baseCoins = 42L,
        baseXp = 36L,
        happinessGain = 25L,
        emoji = "☕"
    ),
    BUKIT_BINTANG(
        label = "Bukit Bintang Malam",
        subtitle = "Langit berbintang, kunang-kunang & sepoi malam",
        distanceMeters = 300,
        energyCost = 26L,
        hungerCost = 15L,
        dirtCost = 16L,
        baseCoins = 52L,
        baseXp = 44L,
        happinessGain = 30L,
        emoji = "✨"
    )
}

data class PetWalkResult(
    val destination: PetWalkDestination,
    val distanceMeters: Int,
    val bonusCoins: Long,
    val bonusHappiness: Long,
    val bonusEnergy: Long,
    val discoveriesCount: Int
)

enum class PetBathSoapType(
    val label: String,
    val shortLabel: String,
    val emoji: String,
    val happinessBonus: Long,
    val baseCoins: Long,
    val description: String
) {
    LAVENDER(
        label = "Shampo Lavender Lembut",
        shortLabel = "Lavender",
        emoji = "🫧",
        happinessBonus = 18L,
        baseCoins = 18L,
        description = "Wangi tenang & bulu super lembut"
    ),
    STRAWBERRY(
        label = "Busa Stroberi Manis",
        shortLabel = "Stroberi",
        emoji = "🍓",
        happinessBonus = 22L,
        baseCoins = 20L,
        description = "Busa melimpah & aroma buah segar"
    ),
    OAT_HONEY(
        label = "Spa Oat & Madu",
        shortLabel = "Oat Madu",
        emoji = "🍯",
        happinessBonus = 24L,
        baseCoins = 22L,
        description = "Perawatan ekstra bikin bulu berkilau"
    )
}

data class PetBathResult(
    val soapType: PetBathSoapType,
    val bubblesPopped: Int,
    val bonusCoins: Long
)

@Keep
@IgnoreExtraProperties
data class CouplePetState(
    @DocumentId val id: String = "main",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "Boba",
    val species: String = PetSpecies.DOG.name,
    val hunger: Long = 80L,
    val happiness: Long = 80L,
    val energy: Long = 85L,
    val cleanliness: Long = 85L,
    val xp: Long = 0L,
    val level: Long = 1L,
    val coins: Long = 120L,
    val ownedBeds: List<String> = listOf(PetBedType.NONE.name),
    val equippedBedId: String = PetBedType.NONE.name,
    val totalWalks: Long = 0L,
    val totalWalkMeters: Long = 0L,
    val lastWalkPlace: String? = null,
    val totalBaths: Long = 0L,
    val lastActionText: String? = null,
    val lastActionBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSpecies(): PetSpecies = PetSpecies.fromRaw(species)

    fun resolvedEquippedBed(): PetBedType = PetBedType.fromRaw(equippedBedId)

    fun ownsBed(bed: PetBedType): Boolean =
        bed == PetBedType.NONE || ownedBeds.contains(bed.name)

    fun moodLabel(): String = when {
        hunger < 30L -> "Lapar banget, minta makan!"
        energy < 25L -> "Ngantuk, butuh istirahat…"
        cleanliness < 35L -> "Agak kotor nih, yuk dimandiin! 🛁"
        happiness >= 85L -> "Bahagia banget disayang kalian!"
        happiness >= 55L -> "Ceria dan siap diajak main"
        else -> "Lagi kangen dielus nih"
    }

    fun xpIntoCurrentLevel(): Int = (xp % 100L).toInt()
}

@Keep
@IgnoreExtraProperties
data class PolaroidMemory(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val story: String = "",
    val dateLabel: String = "",
    val photoBase64: String? = null,
    val moodTag: String? = null,
    val rotationDeg: Double = -2.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class WheelCategory(val label: String) {
    MAKAN("Makan Apa?"),
    KENCAN("Kencan Ke Mana?"),
    FILM("Nonton Apa?"),
    CUSTOM("Pilihan Sendiri");

    companion object {
        fun fromRaw(raw: String?): WheelCategory =
            entries.firstOrNull { it.name == raw } ?: MAKAN
    }
}

@Keep
@IgnoreExtraProperties
data class WheelSpinRecord(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val spunBy: String = "",
    val spunByName: String = "",
    val memberUids: List<String> = emptyList(),
    val category: String = WheelCategory.MAKAN.name,
    val options: List<String> = emptyList(),
    val winnerOption: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedCategory(): WheelCategory = WheelCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class DailyQuestionEntry(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val dateKey: String = "",
    val questionId: String = "",
    val questionText: String = "",
    val player1Uid: String = "",
    val player1Answer: String? = null,
    val player2Uid: String? = null,
    val player2Answer: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun myAnswer(uid: String): String? = if (uid == player1Uid) player1Answer else player2Answer
    fun partnerAnswer(uid: String): String? = if (uid == player1Uid) player2Answer else player1Answer
    fun bothAnswered(): Boolean = !player1Answer.isNullOrBlank() && !player2Answer.isNullOrBlank()
}

enum class SpecialDateType(val label: String) {
    ANNIVERSARY("Anniversary"),
    BIRTHDAY("Ulang Tahun"),
    MEETUP("Ketemuan"),
    TRIP("Liburan"),
    OTHER("Momen Spesial");

    companion object {
        fun fromRaw(raw: String?): SpecialDateType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class SpecialDateEvent(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val eventType: String = SpecialDateType.ANNIVERSARY.name,
    val dateKey: String = "",
    val recurringYearly: Boolean = true,
    val primaryAnniversary: Boolean = false,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): SpecialDateType = SpecialDateType.fromRaw(eventType)
}

enum class BucketCategory(val label: String) {
    KULINER("Kuliner"),
    KENCAN("Ide Kencan"),
    LIBURAN("Liburan"),
    FILM("Film & Seru"),
    LAINNYA("Lainnya");

    companion object {
        fun fromRaw(raw: String?): BucketCategory =
            entries.firstOrNull { it.name == raw } ?: KENCAN
    }
}

@Keep
@IgnoreExtraProperties
data class BucketListItem(
    @DocumentId val id: String = "",
    val coupleId: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = BucketCategory.KENCAN.name,
    val note: String? = null,
    val completed: Boolean = false,
    val completedBy: String? = null,
    val completedDateLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): BucketCategory = BucketCategory.fromRaw(category)
}

data class DailyPrompt(
    val id: String,
    val text: String
)

object CoupleHubCatalog {

    val wheelPresets: Map<WheelCategory, List<String>> = mapOf(
        WheelCategory.MAKAN to listOf("Ramen Hangat", "Sate Ayam", "Sushi", "Nasi Padang", "BBQ Grill", "Bakso & Mie"),
        WheelCategory.KENCAN to listOf("Ngopi Estetik", "Piknik Taman", "Nonton Bioskop", "Kuliner Malam", "Jalan Sore", "Masak Bareng"),
        WheelCategory.FILM to listOf("Romcom Santai", "Animasi Ghibli", "Thriller Seru", "Drama Korea", "Komedi Lokal", "Sci-Fi"),
        WheelCategory.CUSTOM to listOf("Pilihan 1", "Pilihan 2", "Pilihan 3", "Pilihan 4")
    )

    val dailyPrompts: List<DailyPrompt> = listOf(
        DailyPrompt("dq_01", "Hal kecil apa dari pasanganmu yang paling kamu syukuri hari ini?"),
        DailyPrompt("dq_02", "Kalau kita bisa teleportasi sore ini, kamu ingin kita pergi ke mana berdua?"),
        DailyPrompt("dq_03", "Kenangan mana bersama pasanganmu yang selalu bikin kamu tersenyum sendiri?"),
        DailyPrompt("dq_04", "Satu hal sederhana apa yang bikin kamu merasa paling disayang minggu ini?"),
        DailyPrompt("dq_05", "Lagu apa yang paling mengingatkanmu pada pasanganmu akhir-akhir ini?"),
        DailyPrompt("dq_06", "Kencan sederhana seperti apa yang lagi paling pengen kamu lakukan bareng?"),
        DailyPrompt("dq_07", "Kebiasaan unik pasanganmu apa yang diam-diam bikin kamu gemas?"),
        DailyPrompt("dq_08", "Kalau kita punya 1 hari penuh tanpa HP, kita enaknya ngapain saja?"),
        DailyPrompt("dq_09", "Apa satu pujian tulus yang ingin kamu sampaikan ke pasanganmu hari ini?"),
        DailyPrompt("dq_10", "Makanan apa yang paling pengen kita masak atau coba bareng dalam waktu dekat?"),
        DailyPrompt("dq_11", "Momen pertama kali kamu sadar kalau pasanganmu itu spesial buatmu?"),
        DailyPrompt("dq_12", "Satu impian bersama apa yang paling kamu tunggu-tunggu di tahun ini?"),
        DailyPrompt("dq_13", "Kalau suasana hatimu lagi kurang baik, cara ternyaman pasanganmu menghiburmu bagaimana?"),
        DailyPrompt("dq_14", "Hal baru apa yang pengen banget kita pelajari atau coba bersama?"),
        DailyPrompt("dq_15", "Menurutmu, apa kekuatan terbesar dari hubungan kita berdua saat ini?"),
        DailyPrompt("dq_16", "Tempat mana yang jadi saksi momen favorit kita sejauh ini?"),
        DailyPrompt("dq_17", "Satu kalimat semangat untuk pasanganmu menghadapi aktivitas besok?"),
        DailyPrompt("dq_18", "Hal lucu apa yang pernah terjadi waktu kita lagi jalan berdua?")
    )

    fun promptForDateKey(dateKey: String): DailyPrompt {
        val hash = abs(dateKey.hashCode())
        return dailyPrompts[hash % dailyPrompts.size]
    }

    fun todayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun todayReadableLabel(): String {
        val sdf = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
        return sdf.format(Date())
    }

    fun formatDateKeyReadable(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
        return runCatching {
            val d = parser.parse(dateKey) ?: return dateKey
            out.format(d)
        }.getOrDefault(dateKey)
    }

    fun computeDaysSince(dateKey: String): Long? {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = runCatching { parser.parse(dateKey) }.getOrNull() ?: return null
        val start = zeroTimeCal(parsed)
        val today = zeroTimeCal(Date())
        val diffMs = today.timeInMillis - start.timeInMillis
        return (diffMs / 86_400_000L).coerceAtLeast(0L)
    }

    fun computeDaysUntilNextOccurrence(dateKey: String, recurringYearly: Boolean): Long? {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = runCatching { parser.parse(dateKey) }.getOrNull() ?: return null
        val today = zeroTimeCal(Date())
        val target = zeroTimeCal(parsed)
        if (recurringYearly) {
            target.set(Calendar.YEAR, today.get(Calendar.YEAR))
            if (target.timeInMillis < today.timeInMillis) {
                target.add(Calendar.YEAR, 1)
            }
        }
        val diffMs = target.timeInMillis - today.timeInMillis
        return diffMs / 86_400_000L
    }

    fun computeDailyStreak(entries: List<DailyQuestionEntry>): Int {
        val completedKeys = entries
            .filter { it.bothAnswered() }
            .map { it.dateKey }
            .toSet()
        if (completedKeys.isEmpty()) return 0

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val todayStr = sdf.format(cal.time)
        // If today isn't completed yet, allow streak to continue from yesterday
        if (todayStr !in completedKeys) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (true) {
            val key = sdf.format(cal.time)
            if (key in completedKeys) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    private fun zeroTimeCal(date: Date): Calendar {
        return Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
