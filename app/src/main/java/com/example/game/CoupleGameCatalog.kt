package com.example.game

import com.example.data.QuizCategory
import java.util.Locale

data class QuizQuestionItem(
    val id: String,
    val category: QuizCategory,
    val question: String,
    val optionA: String,
    val optionB: String
)

data class DrawWordPrompt(
    val word: String,
    val category: String
)

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class DrawStroke(
    val colorHex: String,
    val strokeWidth: Float,
    val points: List<NormalizedPoint>
)

object CoupleGameCatalog {

    val quizQuestions: List<QuizQuestionItem> = listOf(
        // SANTAI
        QuizQuestionItem("santai_01", QuizCategory.SANTAI, "Minuman favorit buat nemenin pagi hari?", "Kopi susu gula aren", "Teh hangat atau matcha"),
        QuizQuestionItem("santai_02", QuizCategory.SANTAI, "Kalau lagi hujan deras, paling enak ngapain?", "Makan mie kuah + telur", "Selimutan sambil rebahan"),
        QuizQuestionItem("santai_03", QuizCategory.SANTAI, "Tim mana saat makan bubur ayam?", "Diaduk sampai rata", "Tidak diaduk sama sekali"),
        QuizQuestionItem("santai_04", QuizCategory.SANTAI, "Kebiasaan tidur yang paling menggambarkanmu?", "Begadang sampai larut", "Tidur cepat bangun pagi"),
        QuizQuestionItem("santai_05", QuizCategory.SANTAI, "Kalau nonton serial bareng, preferensi kamu?", "Maraton langsung tamat", "Nonton santai 1-2 episode"),
        QuizQuestionItem("santai_06", QuizCategory.SANTAI, "Pilihan camilan wajib waktu nonton film?", "Popcorn karamel manis", "Keripik gurih atau pedas"),
        QuizQuestionItem("santai_07", QuizCategory.SANTAI, "Kalau lagi capek banget, kamu lebih butuh?", "Curhat panjang lebar", "Dipeluk diam tanpa banyak kata"),
        QuizQuestionItem("santai_08", QuizCategory.SANTAI, "Cara komunikasi favorit saat lagi kangen?", "Telepon atau video call", "Chat panjang + kirim foto"),
        QuizQuestionItem("santai_09", QuizCategory.SANTAI, "Hewan peliharaan impian untuk dipelihara bareng?", "Kucing gemas manja", "Anjing ceria suka main"),

        // ROMANTIS
        QuizQuestionItem("rom_01", QuizCategory.ROMANTIS, "Bahasa cinta yang paling bikin hati meleleh?", "Pelukan & genggaman tangan", "Kata-kata manis & pujian"),
        QuizQuestionItem("rom_02", QuizCategory.ROMANTIS, "Kejutan kecil apa yang paling bikin kamu senyum?", "Surat tulisan tangan tulus", "Dibawakan makanan favorit tiba-tiba"),
        QuizQuestionItem("rom_03", QuizCategory.ROMANTIS, "Momen romantis favorit kita berdua?", "Menonton matahari terbenam", "Ngobrol tengah malam di bawah bintang"),
        QuizQuestionItem("rom_04", QuizCategory.ROMANTIS, "Kalau lagi jalan kaki berdua, kamu lebih suka?", "Gandengan tangan erat", "Rangkulan hangat di bahu"),
        QuizQuestionItem("rom_05", QuizCategory.ROMANTIS, "Cara terbaik merayakan hari jadi (anniversary)?", "Makan malam intim berdua", "Liburan singkat keluar kota"),
        QuizQuestionItem("rom_06", QuizCategory.ROMANTIS, "Hadiah ulang tahun yang paling berkesan?", "Pengalaman seru bareng", "Barang personal yang dipakai harian"),
        QuizQuestionItem("rom_07", QuizCategory.ROMANTIS, "Saat lagi beda pendapat, kamu lebih suka?", "Langsung dibahas sampai tuntas", "Tenangkan diri sebentar lalu pelukan"),
        QuizQuestionItem("rom_08", QuizCategory.ROMANTIS, "Panggilan sayang favoritmu?", "Panggilan lucu & unik", "Sayang atau nama panggilan lembut"),
        QuizQuestionItem("rom_09", QuizCategory.ROMANTIS, "Foto kenangan mana yang lebih kamu suka?", "Foto candid natural ketawa bareng", "Foto estetik rapi di tempat bagus"),

        // KENCAN
        QuizQuestionItem("kencan_01", QuizCategory.KENCAN, "Malam minggu paling ideal menurutmu?", "Nonton film santai di rumah", "Kulineran malam cari jajanan kaki lima"),
        QuizQuestionItem("kencan_02", QuizCategory.KENCAN, "Destinasi liburan impian kita selanjutnya?", "Pantai santai dengar ombak", "Pegunungan sejuk dan berkabut"),
        QuizQuestionItem("kencan_03", QuizCategory.KENCAN, "Ide kencan sore yang paling seru?", "Piknik cantik di taman", "Ngopi estetik sambil main game"),
        QuizQuestionItem("kencan_04", QuizCategory.KENCAN, "Menu makan malam kencan pilihanmu?", "Makanan Jepang / BBQ grill", "Makanan Nusantara / seafood hangat"),
        QuizQuestionItem("kencan_05", QuizCategory.KENCAN, "Aktivitas akhir pekan yang pengen dicoba bareng?", "Masak resep baru bareng di dapur", "Road trip spontan tanpa rencana"),
        QuizQuestionItem("kencan_06", QuizCategory.KENCAN, "Kalau ke kafe baru, kamu pilih duduk di?", "Indoor ber-AC yang cozy", "Outdoor sambil lihat pemandangan"),
        QuizQuestionItem("kencan_07", QuizCategory.KENCAN, "Kencan pertama yang paling bikin nostalgia?", "Jalan sore keliling kota", "Nonton bioskop terus makan bareng"),
        QuizQuestionItem("kencan_08", QuizCategory.KENCAN, "Kalau jalan-jalan ke luar negeri bareng?", "Jelajah kuliner & kota modern", "Nikmati alam & desa yang tenang"),
        QuizQuestionItem("kencan_09", QuizCategory.KENCAN, "Playlist mobil saat road trip berdua?", "Lagu galau/romantis buat karaoke", "Lagu ceria upbeat penuh energi"),

        // SERU
        QuizQuestionItem("seru_01", QuizCategory.SERU, "Kalau dapat tiket liburan gratis besok pagi?", "Langsung berangkat tanpa ragu", "Bikin itinerary rapi dulu"),
        QuizQuestionItem("seru_02", QuizCategory.SERU, "Siapa yang biasanya lebih lama memilih mau makan apa?", "Aku yang sering bilang terserah", "Pasanganku yang paling bingung"),
        QuizQuestionItem("seru_03", QuizCategory.SERU, "Kalau ada taman hiburan, kamu bakal naik?", "Roller coaster paling ekstrem", "Bianglala santai lihat pemandangan"),
        QuizQuestionItem("seru_04", QuizCategory.SERU, "Kalau bisa punya kekuatan super sehari?", "Teleportasi ke mana saja", "Baca pikiran pasangan"),
        QuizQuestionItem("seru_05", QuizCategory.SERU, "Kalau terjebak macet bareng 2 jam, kita bakal?", "Karaoke keras-keras di dalam mobil", "Ngobrol random & main tebak-tebakan"),
        QuizQuestionItem("seru_06", QuizCategory.SERU, "Lebih suka menang dalam game atau mengalah demi pasangan?", "Main serius biar makin seru!", "Biarin pasangan menang biar senang"),
        QuizQuestionItem("seru_07", QuizCategory.SERU, "Tipe foto profil pasangan yang kamu pilih?", "Foto bareng yang lucu & konyol", "Foto estetik romantis"),
        QuizQuestionItem("seru_08", QuizCategory.SERU, "Kalau bisa makan satu makanan gratis seumur hidup?", "Nasi goreng & sate", "Bakso & mie ayam"),
        QuizQuestionItem("seru_09", QuizCategory.SERU, "Kalau harus bertahan di pulau terpencil, bawa?", "Musik & kamera kenangan", "Alat masak & tenda nyaman")
    )

    val drawPrompts: List<DrawWordPrompt> = listOf(
        // Makanan & Minuman
        DrawWordPrompt("Kopi Susu", "Makanan & Minuman"),
        DrawWordPrompt("Mie Ayam", "Makanan & Minuman"),
        DrawWordPrompt("Es Krim", "Makanan & Minuman"),
        DrawWordPrompt("Pizza", "Makanan & Minuman"),
        DrawWordPrompt("Sate Ayam", "Makanan & Minuman"),
        DrawWordPrompt("Donat", "Makanan & Minuman"),
        DrawWordPrompt("Semangka", "Makanan & Minuman"),
        DrawWordPrompt("Boba", "Makanan & Minuman"),
        DrawWordPrompt("Kue Ulang Tahun", "Makanan & Minuman"),
        DrawWordPrompt("Burger", "Makanan & Minuman"),
        DrawWordPrompt("Nasi Goreng", "Makanan & Minuman"),
        DrawWordPrompt("Alpukat", "Makanan & Minuman"),

        // Romantis & Pasangan
        DrawWordPrompt("Cincin", "Romantis"),
        DrawWordPrompt("Bunga Mawar", "Romantis"),
        DrawWordPrompt("Surat Cinta", "Romantis"),
        DrawWordPrompt("Balon Hati", "Romantis"),
        DrawWordPrompt("Payung Berdua", "Romantis"),
        DrawWordPrompt("Lilin Makan Malam", "Romantis"),
        DrawWordPrompt("Hadiah Kado", "Romantis"),
        DrawWordPrompt("Pelangi", "Romantis"),

        // Hewan
        DrawWordPrompt("Kucing", "Hewan"),
        DrawWordPrompt("Kelinci", "Hewan"),
        DrawWordPrompt("Pinguin", "Hewan"),
        DrawWordPrompt("Kupu-Kupu", "Hewan"),
        DrawWordPrompt("Paus", "Hewan"),
        DrawWordPrompt("Panda", "Hewan"),
        DrawWordPrompt("Burung Hantu", "Hewan"),
        DrawWordPrompt("Jerapah", "Hewan"),
        DrawWordPrompt("Gajah", "Hewan"),
        DrawWordPrompt("Kura-Kura", "Hewan"),

        // Alam & Liburan
        DrawWordPrompt("Gunung", "Alam & Liburan"),
        DrawWordPrompt("Pantai", "Alam & Liburan"),
        DrawWordPrompt("Tenda Kemah", "Alam & Liburan"),
        DrawWordPrompt("Pesawat", "Alam & Liburan"),
        DrawWordPrompt("Kapal Layar", "Alam & Liburan"),
        DrawWordPrompt("Matahari Terbenam", "Alam & Liburan"),
        DrawWordPrompt("Bintang Jatuh", "Alam & Liburan"),

        // Benda Harian
        DrawWordPrompt("Kamera", "Benda Harian"),
        DrawWordPrompt("Gitar", "Benda Harian"),
        DrawWordPrompt("Sepeda", "Benda Harian"),
        DrawWordPrompt("Kacamata", "Benda Harian"),
        DrawWordPrompt("Jam Tangan", "Benda Harian"),
        DrawWordPrompt("Headphone", "Benda Harian"),
        DrawWordPrompt("Lampu Tidur", "Benda Harian"),
        DrawWordPrompt("Bantal", "Benda Harian")
    )

    fun pickNextQuizQuestion(
        category: QuizCategory?,
        usedIds: Set<String>
    ): QuizQuestionItem {
        val pool = if (category == null) quizQuestions else quizQuestions.filter { it.category == category }
        val fresh = pool.filterNot { it.id in usedIds }
        val candidates = fresh.ifEmpty { pool }
        return candidates.random()
    }

    fun pickNextDrawPrompt(usedWords: Set<String>): DrawWordPrompt {
        val fresh = drawPrompts.filterNot { normalizeWord(it.word) in usedWords }
        val candidates = fresh.ifEmpty { drawPrompts }
        return candidates.random()
    }

    fun normalizeWord(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
    }

    fun isGuessMatch(guess: String, secretWord: String): Boolean {
        val g = normalizeWord(guess)
        val s = normalizeWord(secretWord)
        if (g.isBlank() || s.isBlank()) return false
        return g == s
    }

    fun buildWordMask(secretWord: String): String {
        return secretWord.map { ch ->
            when {
                ch == ' ' -> "   "
                ch == '-' -> " - "
                else -> "_ "
            }
        }.joinToString("").trim()
    }

    fun encodeStrokes(strokes: List<DrawStroke>): String {
        if (strokes.isEmpty()) return ""
        return strokes.joinToString("\n") { stroke ->
            val pts = stroke.points.joinToString(";") { pt ->
                String.format(
                    Locale.US,
                    "%.3f,%.3f",
                    pt.x.coerceIn(0f, 1f),
                    pt.y.coerceIn(0f, 1f)
                )
            }
            "${stroke.colorHex}|${stroke.strokeWidth.toInt().coerceIn(2, 24)}|$pts"
        }.take(120_000)
    }

    fun decodeStrokes(raw: String): List<DrawStroke> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 3) return@mapNotNull null
                val colorHex = parts[0].ifBlank { "#2D2322" }
                val width = parts[1].toFloatOrNull()?.coerceIn(2f, 24f) ?: 6f
                val points = parts[2].split(";").mapNotNull { token ->
                    val coords = token.split(",")
                    if (coords.size != 2) return@mapNotNull null
                    val x = coords[0].toFloatOrNull() ?: return@mapNotNull null
                    val y = coords[1].toFloatOrNull() ?: return@mapNotNull null
                    NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
                }
                if (points.isEmpty()) null else DrawStroke(colorHex, width, points)
            }
            .toList()
    }
}
