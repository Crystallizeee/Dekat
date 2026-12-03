package com.example.hub

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CoupleHubRepository(
    private val db: FirebaseFirestore
) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String =
        requireNotNull(auth.currentUser?.uid) { "Pengguna belum masuk." }

    // 1. COUPLE PET
    fun observePetState(coupleId: String, currentUserId: String): Flow<CouplePetState?> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/petState"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("petState")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CouplePetState::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).firstOrNull()
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createOrUpdatePet(
        coupleId: String,
        memberUids: List<String>,
        existingPet: CouplePetState?,
        name: String,
        species: PetSpecies,
        hunger: Long,
        happiness: Long,
        energy: Long,
        cleanliness: Long,
        xp: Long,
        level: Long,
        coins: Long,
        ownedBeds: List<String>,
        equippedBedId: String,
        totalWalks: Long,
        totalWalkMeters: Long,
        lastWalkPlace: String?,
        totalBaths: Long,
        actionText: String
    ): Result<Unit> {
        val path = "couples/$coupleId/petState/main"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val safeBeds = (ownedBeds + PetBedType.NONE.name).distinct().take(10)
            val safeEquipped = PetBedType.fromRaw(equippedBedId).name
            val safeWalkPlace = lastWalkPlace?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val docRef = db.collection("couples").document(coupleId)
                .collection("petState").document("main")
            if (existingPet == null) {
                val payload = mutableMapOf<String, Any>(
                    "coupleId" to coupleId,
                    "memberUids" to safeMembers,
                    "name" to name.trim().ifBlank { species.defaultName }.take(40),
                    "species" to species.name,
                    "hunger" to hunger.coerceIn(0L, 100L),
                    "happiness" to happiness.coerceIn(0L, 100L),
                    "energy" to energy.coerceIn(0L, 100L),
                    "cleanliness" to cleanliness.coerceIn(0L, 100L),
                    "xp" to xp.coerceIn(0L, 100_000L),
                    "level" to level.coerceIn(1L, 100L),
                    "coins" to coins.coerceIn(0L, 100_000L),
                    "ownedBeds" to safeBeds,
                    "equippedBedId" to safeEquipped,
                    "totalWalks" to totalWalks.coerceIn(0L, 100_000L),
                    "totalWalkMeters" to totalWalkMeters.coerceIn(0L, 10_000_000L),
                    "totalBaths" to totalBaths.coerceIn(0L, 100_000L),
                    "lastActionText" to actionText.take(120),
                    "lastActionBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeWalkPlace != null) {
                    payload["lastWalkPlace"] = safeWalkPlace
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "memberUids" to safeMembers,
                    "name" to name.trim().ifBlank { existingPet.name }.take(40),
                    "species" to species.name,
                    "hunger" to hunger.coerceIn(0L, 100L),
                    "happiness" to happiness.coerceIn(0L, 100L),
                    "energy" to energy.coerceIn(0L, 100L),
                    "cleanliness" to cleanliness.coerceIn(0L, 100L),
                    "xp" to xp.coerceIn(0L, 100_000L),
                    "level" to level.coerceIn(1L, 100L),
                    "coins" to coins.coerceIn(0L, 100_000L),
                    "ownedBeds" to safeBeds,
                    "equippedBedId" to safeEquipped,
                    "totalWalks" to totalWalks.coerceIn(0L, 100_000L),
                    "totalWalkMeters" to totalWalkMeters.coerceIn(0L, 10_000_000L),
                    "totalBaths" to totalBaths.coerceIn(0L, 100_000L),
                    "lastActionText" to actionText.take(120),
                    "lastActionBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeWalkPlace != null) {
                    updates["lastWalkPlace"] = safeWalkPlace
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingPet == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // 2. POLAROID ALBUM
    fun observePolaroids(coupleId: String, currentUserId: String): Flow<List<PolaroidMemory>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/polaroids"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("polaroids")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PolaroidMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addPolaroid(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        story: String,
        dateLabel: String,
        photoBase64: String?,
        moodTag: String?,
        rotationDeg: Double
    ): Result<Unit> {
        var path = "couples/$coupleId/polaroids"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val docRef = db.collection("couples").document(coupleId)
                .collection("polaroids").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "coupleId" to coupleId,
                "createdBy" to uid,
                "memberUids" to safeMembers,
                "title" to title.trim().ifBlank { "Kenangan Kita" }.take(80),
                "story" to story.trim().take(400),
                "dateLabel" to dateLabel.trim().ifBlank { CoupleHubCatalog.todayReadableLabel() }.take(30),
                "rotationDeg" to rotationDeg.coerceIn(-6.0, 6.0),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!photoBase64.isNullOrBlank()) {
                payload["photoBase64"] = photoBase64.take(220_000)
            }
            if (!moodTag.isNullOrBlank()) {
                payload["moodTag"] = moodTag.trim().take(30)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePolaroid(coupleId: String, polaroidId: String): Result<Unit> {
        val path = "couples/$coupleId/polaroids/$polaroidId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("polaroids").document(polaroidId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // 3. SPIN THE WHEEL
    fun observeWheelSpins(coupleId: String, currentUserId: String): Flow<List<WheelSpinRecord>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/wheelSpins"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("wheelSpins")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WheelSpinRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun recordWheelSpin(
        coupleId: String,
        memberUids: List<String>,
        spunByName: String,
        category: WheelCategory,
        options: List<String>,
        winnerOption: String
    ): Result<Unit> {
        var path = "couples/$coupleId/wheelSpins"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val safeOptions = options.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(12)
            require(safeOptions.size >= 2) { "Minimal 2 pilihan untuk memutar roda." }
            val docRef = db.collection("couples").document(coupleId)
                .collection("wheelSpins").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "coupleId" to coupleId,
                    "spunBy" to uid,
                    "spunByName" to spunByName.trim().ifBlank { "Pasangan" }.take(60),
                    "memberUids" to safeMembers,
                    "category" to category.name,
                    "options" to safeOptions,
                    "winnerOption" to winnerOption.trim().take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // 4. DAILY QUESTION & STREAK
    fun observeDailyQuestions(coupleId: String, currentUserId: String): Flow<List<DailyQuestionEntry>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/dailyQuestions"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("dailyQuestions")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyQuestionEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun submitDailyAnswer(
        coupleId: String,
        memberUids: List<String>,
        dateKey: String,
        prompt: DailyPrompt,
        existingEntry: DailyQuestionEntry?,
        answerText: String
    ): Result<Unit> {
        val path = "couples/$coupleId/dailyQuestions/$dateKey"
        return try {
            val uid = requireUserId()
            val cleaned = answerText.trim().take(400)
            require(cleaned.isNotEmpty()) { "Jawaban tidak boleh kosong." }
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val partnerUid = safeMembers.firstOrNull { it != uid }
            val docRef = db.collection("couples").document(coupleId)
                .collection("dailyQuestions").document(dateKey)

            if (existingEntry == null) {
                val payload = mutableMapOf<String, Any>(
                    "coupleId" to coupleId,
                    "memberUids" to safeMembers,
                    "dateKey" to dateKey,
                    "questionId" to prompt.id.take(40),
                    "questionText" to prompt.text.take(240),
                    "player1Uid" to uid,
                    "player1Answer" to cleaned,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!partnerUid.isNullOrBlank()) {
                    payload["player2Uid"] = partnerUid
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "memberUids" to safeMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (uid == existingEntry.player1Uid) {
                    updates["player1Answer"] = cleaned
                } else {
                    updates["player2Uid"] = uid
                    updates["player2Answer"] = cleaned
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingEntry == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // 5. SPECIAL DATES (ANNIVERSARY COUNTER)
    fun observeSpecialDates(coupleId: String, currentUserId: String): Flow<List<SpecialDateEvent>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/specialDates"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("specialDates")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SpecialDateEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.primaryAnniversary }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addSpecialDate(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        eventType: SpecialDateType,
        dateKey: String,
        recurringYearly: Boolean,
        primaryAnniversary: Boolean,
        note: String?
    ): Result<Unit> {
        var path = "couples/$coupleId/specialDates"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val docRef = db.collection("couples").document(coupleId)
                .collection("specialDates").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "coupleId" to coupleId,
                "createdBy" to uid,
                "memberUids" to safeMembers,
                "title" to title.trim().ifBlank { eventType.label }.take(80),
                "eventType" to eventType.name,
                "dateKey" to dateKey.trim(),
                "recurringYearly" to recurringYearly,
                "primaryAnniversary" to primaryAnniversary,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!note.isNullOrBlank()) {
                payload["note"] = note.trim().take(160)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSpecialDate(coupleId: String, eventId: String): Result<Unit> {
        val path = "couples/$coupleId/specialDates/$eventId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("specialDates").document(eventId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // 6. BUCKET LIST
    fun observeBucketItems(coupleId: String, currentUserId: String): Flow<List<BucketListItem>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/bucketItems"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("bucketItems")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BucketListItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<BucketListItem> { it.completed }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addBucketItem(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        category: BucketCategory,
        note: String?
    ): Result<Unit> {
        var path = "couples/$coupleId/bucketItems"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val docRef = db.collection("couples").document(coupleId)
                .collection("bucketItems").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "coupleId" to coupleId,
                "createdBy" to uid,
                "memberUids" to safeMembers,
                "title" to title.trim().take(100),
                "category" to category.name,
                "completed" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!note.isNullOrBlank()) {
                payload["note"] = note.trim().take(200)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleBucketItem(
        coupleId: String,
        item: BucketListItem,
        newCompleted: Boolean
    ): Result<Unit> {
        val path = "couples/$coupleId/bucketItems/${item.id}"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "completed" to newCompleted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newCompleted) {
                updates["completedBy"] = uid
                updates["completedDateLabel"] = CoupleHubCatalog.todayReadableLabel()
            } else {
                updates["completedDateLabel"] = ""
            }
            db.collection("couples").document(coupleId)
                .collection("bucketItems").document(item.id)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBucketItem(coupleId: String, itemId: String): Result<Unit> {
        val path = "couples/$coupleId/bucketItems/$itemId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("bucketItems").document(itemId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
