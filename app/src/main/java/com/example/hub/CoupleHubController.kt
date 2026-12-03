package com.example.hub

import android.content.Context
import android.net.Uri
import com.example.media.ChatPhotoCompressor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CoupleHubSection(val label: String) {
    PET("Pet Kita"),
    POLAROID("Polaroid"),
    WHEEL("Roda Putar"),
    DAILY("Tanya Harian"),
    SPECIAL_DATES("Hari Spesial"),
    BUCKET_LIST("Bucket List"),
    QUIZ("Seberapa Kenal"),
    DRAW("Tebak Gambar")
}

data class CoupleHubUiState(
    val selectedSection: CoupleHubSection = CoupleHubSection.PET,
    val pet: CouplePetState? = null,
    val polaroids: List<PolaroidMemory> = emptyList(),
    val wheelSpins: List<WheelSpinRecord> = emptyList(),
    val wheelCategory: WheelCategory = WheelCategory.MAKAN,
    val wheelOptions: List<String> = CoupleHubCatalog.wheelPresets[WheelCategory.MAKAN].orEmpty(),
    val dailyQuestions: List<DailyQuestionEntry> = emptyList(),
    val specialDates: List<SpecialDateEvent> = emptyList(),
    val bucketItems: List<BucketListItem> = emptyList(),
    val bucketCategoryFilter: BucketCategory? = null,
    val busyAction: Boolean = false
) {
    val todayDateKey: String
        get() = CoupleHubCatalog.todayDateKey()

    val todayPrompt: DailyPrompt
        get() = CoupleHubCatalog.promptForDateKey(todayDateKey)

    val todayDailyEntry: DailyQuestionEntry?
        get() = dailyQuestions.firstOrNull { it.dateKey == todayDateKey }

    val dailyStreak: Int
        get() = CoupleHubCatalog.computeDailyStreak(dailyQuestions)

    val primaryAnniversaryEvent: SpecialDateEvent?
        get() = specialDates.firstOrNull { it.primaryAnniversary }
            ?: specialDates.firstOrNull { it.resolvedType() == SpecialDateType.ANNIVERSARY }

    val daysTogether: Long?
        get() = primaryAnniversaryEvent?.let { CoupleHubCatalog.computeDaysSince(it.dateKey) }

    val nextCountdownEvent: Pair<SpecialDateEvent, Long>?
        get() = specialDates.mapNotNull { evt ->
            val days = CoupleHubCatalog.computeDaysUntilNextOccurrence(evt.dateKey, evt.recurringYearly)
            if (days != null && days >= 0L) evt to days else null
        }.minByOrNull { it.second }

    val completedBucketCount: Int
        get() = bucketItems.count { it.completed }
}

class CoupleHubController(
    private val appContext: Context,
    private val repository: CoupleHubRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope,
    private val onNotifyMessage: (String) -> Unit,
    private val onNotifyError: (String) -> Unit
) {
    private val _hubState = MutableStateFlow(CoupleHubUiState())
    val hubState: StateFlow<CoupleHubUiState> = _hubState.asStateFlow()

    private var observedCoupleId = ""
    private val jobs = mutableListOf<Job>()

    fun observeCoupleHub(coupleId: String) {
        if (coupleId == observedCoupleId) return
        observedCoupleId = coupleId
        jobs.forEach { it.cancel() }
        jobs.clear()

        if (coupleId.isBlank()) {
            _hubState.value = CoupleHubUiState()
            return
        }

        jobs += scope.launch {
            repository.observePetState(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { pet -> _hubState.update { it.copy(pet = pet) } }
        }
        jobs += scope.launch {
            repository.observePolaroids(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list -> _hubState.update { it.copy(polaroids = list) } }
        }
        jobs += scope.launch {
            repository.observeWheelSpins(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list -> _hubState.update { it.copy(wheelSpins = list) } }
        }
        jobs += scope.launch {
            repository.observeDailyQuestions(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list -> _hubState.update { it.copy(dailyQuestions = list) } }
        }
        jobs += scope.launch {
            repository.observeSpecialDates(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list -> _hubState.update { it.copy(specialDates = list) } }
        }
        jobs += scope.launch {
            repository.observeBucketItems(coupleId, currentUserId)
                .catch { if (it is CancellationException) throw it }
                .collect { list -> _hubState.update { it.copy(bucketItems = list) } }
        }
    }

    fun selectSection(section: CoupleHubSection) {
        _hubState.update { it.copy(selectedSection = section) }
    }

    fun adoptPet(coupleId: String, memberUids: List<String>, actorName: String, name: String, species: PetSpecies) {
        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            val safeName = name.trim().ifBlank { species.defaultName }
            val existing = _hubState.value.pet
            repository.createOrUpdatePet(
                coupleId = coupleId,
                memberUids = memberUids,
                existingPet = existing,
                name = safeName,
                species = species,
                hunger = existing?.hunger ?: 80L,
                happiness = existing?.happiness ?: 85L,
                energy = existing?.energy ?: 90L,
                cleanliness = existing?.cleanliness ?: 90L,
                xp = existing?.xp ?: 10L,
                level = existing?.level ?: 1L,
                coins = existing?.coins ?: 120L,
                ownedBeds = existing?.ownedBeds ?: listOf(PetBedType.NONE.name),
                equippedBedId = existing?.equippedBedId ?: PetBedType.NONE.name,
                totalWalks = existing?.totalWalks ?: 0L,
                totalWalkMeters = existing?.totalWalkMeters ?: 0L,
                lastWalkPlace = existing?.lastWalkPlace,
                totalBaths = existing?.totalBaths ?: 0L,
                actionText = "$actorName mengadopsi $safeName!"
            ).onSuccess {
                onNotifyMessage("$safeName sekarang resmi jadi peliharaan kalian!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal mengadopsi peliharaan.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun interactWithPet(coupleId: String, memberUids: List<String>, actorName: String, action: String) {
        val pet = _hubState.value.pet ?: return
        val bed = pet.resolvedEquippedBed()
        val (dHunger, dHappy, dEnergy, dClean, dXp, dCoins, verb) = when (action) {
            "FEED" -> PetDelta(25L, 8L, 5L, -2L, 18L, 12L, "memberi makan")
            "PET" -> PetDelta(-2L, 20L, 4L, 0L, 14L, 10L, "mengelus manja")
            "PLAY" -> PetDelta(-12L, 26L, -18L, -8L, 25L, 15L, "mengajak main")
            "REST" -> PetDelta(
                hunger = -5L,
                happiness = 6L + bed.restHappinessBonus,
                energy = 35L + bed.restEnergyBonus,
                cleanliness = 0L,
                xp = 10L,
                coins = 8L,
                verb = if (bed != PetBedType.NONE) "menidurkan di ${bed.label}" else "menidurkan"
            )
            else -> PetDelta(0L, 10L, 0L, 0L, 10L, 8L, "menyapa")
        }
        val nextXp = (pet.xp + dXp).coerceAtMost(100_000L)
        val nextLevel = ((nextXp / 100L) + 1L).coerceIn(1L, 100L)
        val nextCoins = (pet.coins + dCoins).coerceIn(0L, 100_000L)
        val leveledUp = nextLevel > pet.level

        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.createOrUpdatePet(
                coupleId = coupleId,
                memberUids = memberUids,
                existingPet = pet,
                name = pet.name,
                species = pet.resolvedSpecies(),
                hunger = (pet.hunger + dHunger).coerceIn(0L, 100L),
                happiness = (pet.happiness + dHappy).coerceIn(0L, 100L),
                energy = (pet.energy + dEnergy).coerceIn(0L, 100L),
                cleanliness = (pet.cleanliness + dClean).coerceIn(0L, 100L),
                xp = nextXp,
                level = nextLevel,
                coins = nextCoins,
                ownedBeds = pet.ownedBeds,
                equippedBedId = pet.equippedBedId,
                totalWalks = pet.totalWalks,
                totalWalkMeters = pet.totalWalkMeters,
                lastWalkPlace = pet.lastWalkPlace,
                totalBaths = pet.totalBaths,
                actionText = "$actorName $verb ${pet.name} (+${dCoins} Koin)"
            ).onSuccess {
                if (leveledUp) onNotifyMessage("Yeay! ${pet.name} naik ke Level $nextLevel!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal merawat peliharaan.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun buyOrEquipPetBed(coupleId: String, memberUids: List<String>, actorName: String, bed: PetBedType) {
        val pet = _hubState.value.pet ?: return
        val alreadyOwned = pet.ownsBed(bed)
        if (!alreadyOwned && pet.coins < bed.price) {
            val kurang = bed.price - pet.coins
            onNotifyError("Koin belum cukup! Kurang $kurang koin lagi — rawat ${pet.name} untuk dapat koin.")
            return
        }
        val nextCoins = if (alreadyOwned) pet.coins else (pet.coins - bed.price).coerceAtLeast(0L)
        val nextOwned = (pet.ownedBeds + PetBedType.NONE.name + bed.name).distinct()
        val nextHappy = if (alreadyOwned) pet.happiness else (pet.happiness + 12L).coerceAtMost(100L)
        val actionText = if (alreadyOwned) {
            "$actorName memasang ${bed.label} untuk ${pet.name}"
        } else {
            "$actorName membelikan ${bed.label} untuk ${pet.name}!"
        }

        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.createOrUpdatePet(
                coupleId = coupleId,
                memberUids = memberUids,
                existingPet = pet,
                name = pet.name,
                species = pet.resolvedSpecies(),
                hunger = pet.hunger,
                happiness = nextHappy,
                energy = pet.energy,
                cleanliness = pet.cleanliness,
                xp = (pet.xp + if (alreadyOwned) 0L else 20L).coerceAtMost(100_000L),
                level = pet.level,
                coins = nextCoins,
                ownedBeds = nextOwned,
                equippedBedId = bed.name,
                totalWalks = pet.totalWalks,
                totalWalkMeters = pet.totalWalkMeters,
                lastWalkPlace = pet.lastWalkPlace,
                totalBaths = pet.totalBaths,
                actionText = actionText
            ).onSuccess {
                if (alreadyOwned) {
                    onNotifyMessage("${bed.label} sekarang dipasang untuk ${pet.name}!")
                } else {
                    onNotifyMessage("Yeay! ${bed.label} berhasil dibeli & langsung dipakai ${pet.name}!")
                }
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal membeli atau memasang kasur.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun completePetWalk(coupleId: String, memberUids: List<String>, actorName: String, result: PetWalkResult) {
        val pet = _hubState.value.pet ?: return
        val dest = result.destination
        val ratio = (result.distanceMeters.toFloat() / dest.distanceMeters.coerceAtLeast(1)).coerceIn(0.25f, 1f)
        val earnedCoins = ((dest.baseCoins * ratio).toLong() + result.bonusCoins).coerceAtLeast(5L)
        val earnedXp = (dest.baseXp * ratio).toLong().coerceAtLeast(8L)
        val energyUsed = (dest.energyCost * ratio).toLong()
        val hungerUsed = (dest.hungerCost * ratio).toLong()
        val dirtUsed = (dest.dirtCost * ratio).toLong()
        val nextXp = (pet.xp + earnedXp).coerceAtMost(100_000L)
        val nextLevel = ((nextXp / 100L) + 1L).coerceIn(1L, 100L)
        val leveledUp = nextLevel > pet.level

        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.createOrUpdatePet(
                coupleId = coupleId,
                memberUids = memberUids,
                existingPet = pet,
                name = pet.name,
                species = pet.resolvedSpecies(),
                hunger = (pet.hunger - hungerUsed).coerceIn(0L, 100L),
                happiness = (pet.happiness + (dest.happinessGain * ratio).toLong() + result.bonusHappiness).coerceIn(0L, 100L),
                energy = (pet.energy - energyUsed + result.bonusEnergy).coerceIn(0L, 100L),
                cleanliness = (pet.cleanliness - dirtUsed).coerceIn(0L, 100L),
                xp = nextXp,
                level = nextLevel,
                coins = (pet.coins + earnedCoins).coerceIn(0L, 100_000L),
                ownedBeds = pet.ownedBeds,
                equippedBedId = pet.equippedBedId,
                totalWalks = (pet.totalWalks + 1L).coerceAtMost(100_000L),
                totalWalkMeters = (pet.totalWalkMeters + result.distanceMeters.toLong()).coerceAtMost(10_000_000L),
                lastWalkPlace = dest.label,
                totalBaths = pet.totalBaths,
                actionText = "$actorName mengajak ${pet.name} jalan ke ${dest.label} (${result.distanceMeters}m, +${earnedCoins} Koin)"
            ).onSuccess {
                if (leveledUp) {
                    onNotifyMessage("Seru banget! ${pet.name} naik ke Level $nextLevel (+${earnedCoins} Koin)!")
                } else {
                    onNotifyMessage("Jalan-jalan selesai! +${earnedCoins} Koin Cinta & +${earnedXp} XP")
                }
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan hasil jalan-jalan.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun completePetBath(coupleId: String, memberUids: List<String>, actorName: String, result: PetBathResult) {
        val pet = _hubState.value.pet ?: return
        val soap = result.soapType
        val earnedCoins = (soap.baseCoins + result.bonusCoins).coerceAtLeast(12L)
        val earnedXp = 28L
        val nextXp = (pet.xp + earnedXp).coerceAtMost(100_000L)
        val nextLevel = ((nextXp / 100L) + 1L).coerceIn(1L, 100L)
        val leveledUp = nextLevel > pet.level

        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.createOrUpdatePet(
                coupleId = coupleId,
                memberUids = memberUids,
                existingPet = pet,
                name = pet.name,
                species = pet.resolvedSpecies(),
                hunger = (pet.hunger - 3L).coerceIn(0L, 100L),
                happiness = (pet.happiness + soap.happinessBonus).coerceIn(0L, 100L),
                energy = (pet.energy + 6L).coerceIn(0L, 100L),
                cleanliness = 100L,
                xp = nextXp,
                level = nextLevel,
                coins = (pet.coins + earnedCoins).coerceIn(0L, 100_000L),
                ownedBeds = pet.ownedBeds,
                equippedBedId = pet.equippedBedId,
                totalWalks = pet.totalWalks,
                totalWalkMeters = pet.totalWalkMeters,
                lastWalkPlace = pet.lastWalkPlace,
                totalBaths = (pet.totalBaths + 1L).coerceAtMost(100_000L),
                actionText = "$actorName memandikan ${pet.name} pakai ${soap.label} (+${earnedCoins} Koin)"
            ).onSuccess {
                if (leveledUp) {
                    onNotifyMessage("Wangi banget! ${pet.name} bersih kinclong & naik Level $nextLevel!")
                } else {
                    onNotifyMessage("${pet.name} sekarang wangi & bersih 100%! (+${earnedCoins} Koin)")
                }
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan sesi mandi.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun addPolaroidMemory(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        story: String,
        dateLabel: String,
        moodTag: String?,
        photoUri: Uri?
    ) {
        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            val compressed = photoUri?.let { uri ->
                ChatPhotoCompressor.compressUriToBase64(appContext, uri)
            }
            val tilt = listOf(-3.2, -1.8, 1.5, 2.8, -2.4, 2.1).random()
            repository.addPolaroid(
                coupleId = coupleId,
                memberUids = memberUids,
                title = title,
                story = story,
                dateLabel = dateLabel,
                photoBase64 = compressed,
                moodTag = moodTag,
                rotationDeg = tilt
            ).onSuccess {
                onNotifyMessage("Kenangan polaroid berhasil disimpan!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan polaroid.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun deletePolaroid(coupleId: String, polaroidId: String) {
        scope.launch {
            repository.deletePolaroid(coupleId, polaroidId)
                .onSuccess { onNotifyMessage("Polaroid dihapus.") }
                .onFailure { onNotifyError(it.localizedMessage ?: "Gagal menghapus polaroid.") }
        }
    }

    fun selectWheelCategory(category: WheelCategory) {
        _hubState.update {
            it.copy(
                wheelCategory = category,
                wheelOptions = CoupleHubCatalog.wheelPresets[category].orEmpty()
            )
        }
    }

    fun addWheelOption(option: String) {
        val cleaned = option.trim().take(50)
        if (cleaned.isBlank()) return
        _hubState.update { state ->
            if (state.wheelOptions.size >= 10) state
            else state.copy(wheelOptions = state.wheelOptions + cleaned)
        }
    }

    fun removeWheelOption(index: Int) {
        _hubState.update { state ->
            if (state.wheelOptions.size <= 2 || index !in state.wheelOptions.indices) state
            else state.copy(wheelOptions = state.wheelOptions.filterIndexed { i, _ -> i != index })
        }
    }

    fun recordWheelSpin(
        coupleId: String,
        memberUids: List<String>,
        spunByName: String,
        winner: String
    ) {
        val state = _hubState.value
        scope.launch {
            repository.recordWheelSpin(
                coupleId = coupleId,
                memberUids = memberUids,
                spunByName = spunByName,
                category = state.wheelCategory,
                options = state.wheelOptions,
                winnerOption = winner
            ).onSuccess {
                onNotifyMessage("Hasil roda putar: $winner!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan hasil roda.")
            }
        }
    }

    fun submitTodayDailyAnswer(
        coupleId: String,
        memberUids: List<String>,
        answerText: String
    ) {
        val state = _hubState.value
        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.submitDailyAnswer(
                coupleId = coupleId,
                memberUids = memberUids,
                dateKey = state.todayDateKey,
                prompt = state.todayPrompt,
                existingEntry = state.todayDailyEntry,
                answerText = answerText
            ).onSuccess {
                onNotifyMessage("Jawaban harianmu tersimpan!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan jawaban harian.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun addSpecialDate(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        type: SpecialDateType,
        dateKey: String,
        recurringYearly: Boolean,
        primaryAnniversary: Boolean,
        note: String?
    ) {
        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.addSpecialDate(
                coupleId = coupleId,
                memberUids = memberUids,
                title = title,
                eventType = type,
                dateKey = dateKey,
                recurringYearly = recurringYearly,
                primaryAnniversary = primaryAnniversary,
                note = note
            ).onSuccess {
                onNotifyMessage("Hari spesial \"$title\" ditambahkan!")
            }.onFailure {
                onNotifyError(it.localizedMessage ?: "Gagal menyimpan tanggal spesial.")
            }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun deleteSpecialDate(coupleId: String, eventId: String) {
        scope.launch {
            repository.deleteSpecialDate(coupleId, eventId)
                .onSuccess { onNotifyMessage("Hari spesial dihapus.") }
                .onFailure { onNotifyError(it.localizedMessage ?: "Gagal menghapus tanggal spesial.") }
        }
    }

    fun selectBucketCategoryFilter(category: BucketCategory?) {
        _hubState.update { it.copy(bucketCategoryFilter = category) }
    }

    fun addBucketItem(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        category: BucketCategory,
        note: String?
    ) {
        if (title.trim().isEmpty()) return
        scope.launch {
            _hubState.update { it.copy(busyAction = true) }
            repository.addBucketItem(coupleId, memberUids, title, category, note)
                .onSuccess { onNotifyMessage("Ditambahkan ke Bucket List berdua!") }
                .onFailure { onNotifyError(it.localizedMessage ?: "Gagal menambahkan bucket list.") }
            _hubState.update { it.copy(busyAction = false) }
        }
    }

    fun toggleBucketItem(coupleId: String, item: BucketListItem) {
        scope.launch {
            val next = !item.completed
            repository.toggleBucketItem(coupleId, item, next)
                .onSuccess {
                    if (next) onNotifyMessage("Yeay! \"${item.title}\" berhasil tercapai!")
                }
                .onFailure { onNotifyError(it.localizedMessage ?: "Gagal memperbarui bucket list.") }
        }
    }

    fun deleteBucketItem(coupleId: String, itemId: String) {
        scope.launch {
            repository.deleteBucketItem(coupleId, itemId)
                .onSuccess { onNotifyMessage("Item dihapus dari Bucket List.") }
                .onFailure { onNotifyError(it.localizedMessage ?: "Gagal menghapus item.") }
        }
    }

    fun shutdown() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        observedCoupleId = ""
    }

    private data class PetDelta(
        val hunger: Long,
        val happiness: Long,
        val energy: Long,
        val cleanliness: Long,
        val xp: Long,
        val coins: Long,
        val verb: String
    )
}
