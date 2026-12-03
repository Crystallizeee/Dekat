package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DekatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val secureRandom = SecureRandom()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
        }
    }

    fun todayDateKey(timeMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(timeMillis))
    }

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val validUid = requireUserId()
            val docRef = db.collection("users").document(validUid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null) return Result.success(existing)
            }
            val safeName = displayName.trim().ifBlank { "Pasangan" }.take(60)
            val payload = mutableMapOf<String, Any?>(
                "userId" to validUid,
                "displayName" to safeName,
                "email" to email?.take(120),
                "coupleId" to "",
                "privacyMode" to PrivacyMode.PRECISE.name,
                "privacyRadiusMeters" to 1500L,
                "privacyUntilMillis" to 0L,
                "privacyScheduleEnabled" to false,
                "privacyScheduleMode" to PrivacyMode.APPROXIMATE.name,
                "privacyScheduleStartHour" to 22L,
                "privacyScheduleEndHour" to 6L,
                "powerMode" to PowerMode.BALANCED.name,
                "autoPowerSaverEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            val created = docRef.get().await().toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(userId = validUid, displayName = safeName)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        coupleId: String?,
        privacyMode: PrivacyMode,
        privacyRadiusMeters: Long,
        privacyUntilMillis: Long,
        privacyScheduleEnabled: Boolean,
        privacyScheduleMode: PrivacyMode,
        privacyScheduleStartHour: Int,
        privacyScheduleEndHour: Int,
        powerMode: PowerMode,
        autoPowerSaverEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val validUid = requireUserId()
            val clampedRadius = privacyRadiusMeters.coerceIn(500L, 5000L)
            val safeUntil = privacyUntilMillis.coerceAtLeast(0L)
            val safeScheduleMode = if (privacyScheduleMode == PrivacyMode.HIDDEN) PrivacyMode.HIDDEN else PrivacyMode.APPROXIMATE
            val safeStart = privacyScheduleStartHour.coerceIn(0, 23).toLong()
            val safeEnd = privacyScheduleEndHour.coerceIn(0, 23).toLong()

            val batch = db.batch()
            val userRef = db.collection("users").document(validUid)
            batch.update(
                userRef,
                mapOf(
                    "privacyMode" to privacyMode.name,
                    "privacyRadiusMeters" to clampedRadius,
                    "privacyUntilMillis" to safeUntil,
                    "privacyScheduleEnabled" to privacyScheduleEnabled,
                    "privacyScheduleMode" to safeScheduleMode.name,
                    "privacyScheduleStartHour" to safeStart,
                    "privacyScheduleEndHour" to safeEnd,
                    "powerMode" to powerMode.name,
                    "autoPowerSaverEnabled" to autoPowerSaverEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!coupleId.isNullOrBlank()) {
                val memberRef = db.collection("couples").document(coupleId)
                    .collection("members").document(validUid)
                val memberUpdates = mutableMapOf<String, Any>(
                    "privacyMode" to privacyMode.name,
                    "privacyRadiusMeters" to clampedRadius,
                    "privacyUntilMillis" to safeUntil,
                    "powerMode" to powerMode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (privacyMode == PrivacyMode.HIDDEN) {
                    memberUpdates["lat"] = FieldValue.delete()
                    memberUpdates["lng"] = FieldValue.delete()
                    memberUpdates["accuracyMeters"] = FieldValue.delete()
                    memberUpdates["locationLabel"] = FieldValue.delete()
                }
                batch.update(memberRef, memberUpdates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- COUPLE PAIRING ---

    suspend fun createCoupleRoom(
        displayName: String,
        batteryPercent: Int,
        charging: Boolean,
        initialPrivacyMode: PrivacyMode,
        initialPowerMode: PowerMode
    ): Result<CoupleRoom> {
        var path = "couples"
        return try {
            val uid = requireUserId()
            val coupleRef = db.collection("couples").document()
            val coupleId = coupleRef.id
            path = coupleRef.path
            val inviteCode = generateInviteCode()
            val inviteRef = db.collection("inviteCodes").document(inviteCode)
            val memberRef = coupleRef.collection("members").document(uid)
            val userRef = db.collection("users").document(uid)
            val safeName = displayName.trim().ifBlank { "Aku" }.take(60)
            val safeBattery = batteryPercent.coerceIn(0, 100).toLong()

            val batch = db.batch()
            batch.set(
                coupleRef,
                mapOf(
                    "creatorUid" to uid,
                    "memberUids" to listOf(uid),
                    "inviteCode" to inviteCode,
                    "maxSafeDistanceMeters" to 5000L,
                    "safeDistanceAlertEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "coupleId" to coupleId,
                    "creatorUid" to uid,
                    "claimed" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "userId" to uid,
                    "coupleId" to coupleId,
                    "displayName" to safeName,
                    "privacyMode" to initialPrivacyMode.name,
                    "privacyRadiusMeters" to 1500L,
                    "privacyUntilMillis" to 0L,
                    "powerMode" to initialPowerMode.name,
                    "batteryPercent" to safeBattery,
                    "charging" to charging,
                    "sosActive" to false,
                    "sosTriggeredAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            userRef.update(
                mapOf(
                    "coupleId" to coupleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                CoupleRoom(
                    id = coupleId,
                    creatorUid = uid,
                    memberUids = listOf(uid),
                    inviteCode = inviteCode,
                    maxSafeDistanceMeters = 5000L,
                    safeDistanceAlertEnabled = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCoupleByCode(
        rawCode: String,
        displayName: String,
        batteryPercent: Int,
        charging: Boolean,
        initialPrivacyMode: PrivacyMode,
        initialPowerMode: PowerMode
    ): Result<String> {
        val code = rawCode.trim().uppercase(Locale.US)
        var path = "inviteCodes/$code"
        return try {
            val uid = requireUserId()
            require(code.length == 6 && code.matches(Regex("^[A-Z0-9]{6}$"))) {
                "Kode undangan harus 6 huruf/angka."
            }
            val inviteRef = db.collection("inviteCodes").document(code)
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Kode undangan tidak ditemukan."))
            }
            val claimed = inviteSnap.getBoolean("claimed") ?: false
            val coupleId = inviteSnap.getString("coupleId").orEmpty()
            val creatorUid = inviteSnap.getString("creatorUid").orEmpty()
            if (coupleId.isBlank() || creatorUid.isBlank()) {
                return Result.failure(IllegalStateException("Data undangan tidak valid."))
            }
            if (creatorUid == uid) {
                return Result.failure(IllegalArgumentException("Ini adalah kode ruang pasangan milikmu sendiri."))
            }
            if (claimed) {
                return Result.failure(IllegalStateException("Kode undangan ini sudah digunakan."))
            }

            val coupleRef = db.collection("couples").document(coupleId)
            path = coupleRef.path
            val memberRef = coupleRef.collection("members").document(uid)
            val userRef = db.collection("users").document(uid)
            val safeName = displayName.trim().ifBlank { "Pasangan" }.take(60)
            val safeBattery = batteryPercent.coerceIn(0, 100).toLong()

            val batch = db.batch()
            batch.update(
                coupleRef,
                mapOf(
                    "memberUids" to listOf(creatorUid, uid),
                    "partnerUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                inviteRef,
                mapOf(
                    "claimed" to true,
                    "claimedBy" to uid
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "userId" to uid,
                    "coupleId" to coupleId,
                    "displayName" to safeName,
                    "privacyMode" to initialPrivacyMode.name,
                    "privacyRadiusMeters" to 1500L,
                    "privacyUntilMillis" to 0L,
                    "powerMode" to initialPowerMode.name,
                    "batteryPercent" to safeBattery,
                    "charging" to charging,
                    "sosActive" to false,
                    "sosTriggeredAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            userRef.update(
                mapOf(
                    "coupleId" to coupleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(coupleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveCoupleRoom(coupleId: String): Result<Unit> {
        val path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            if (coupleId.isNotBlank()) {
                val coupleRef = db.collection("couples").document(coupleId)
                val memberRef = coupleRef.collection("members").document(uid)
                val coupleSnap = coupleRef.get().await()
                batch.delete(memberRef)
                if (coupleSnap.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    // The partner slot is freed when the partner (not the creator) leaves.
                    if (coupleSnap.getString("partnerUid") == uid) {
                        updates["partnerUid"] = FieldValue.delete()
                    }
                    batch.update(coupleRef, updates)
                }
            }
            batch.update(
                userRef,
                mapOf(
                    "coupleId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fallback: still clear user's coupleId so the user isn't stuck in a broken room
            try {
                val uid = requireUserId()
                db.collection("users").document(uid).update(
                    mapOf(
                        "coupleId" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(Unit)
            } catch (_: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        }
    }

    // --- COUPLE ROOM & PRESENCE STREAMS ---

    fun observeCoupleRoom(coupleId: String, currentUserId: String): Flow<CoupleRoom?> = flow {
        require(coupleId.isNotBlank())
        val path = "couples/$coupleId"
        emitAll(
            db.collection("couples").document(coupleId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CoupleRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeMemberPresence(
        coupleId: String,
        memberUid: String,
        currentUserId: String
    ): Flow<MemberPresence?> = flow {
        require(coupleId.isNotBlank() && memberUid.isNotBlank())
        val path = "couples/$coupleId/members/$memberUid"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("members").document(memberUid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(MemberPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun updateSafeDistanceSettings(
        coupleId: String,
        maxSafeDistanceMeters: Long,
        enabled: Boolean
    ): Result<Unit> {
        val path = "couples/$coupleId"
        return try {
            requireUserId()
            val clamped = maxSafeDistanceMeters.coerceIn(100L, 100_000L)
            db.collection("couples").document(coupleId).update(
                mapOf(
                    "maxSafeDistanceMeters" to clamped,
                    "safeDistanceAlertEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishLiveLocation(
        coupleId: String,
        memberUids: List<String>,
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        charging: Boolean,
        privacyMode: PrivacyMode,
        privacyRadiusMeters: Long,
        powerMode: PowerMode,
        locationLabel: String?,
        recordHistory: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "couples/$coupleId/members/${uid ?: "unauthenticated"}"
        return try {
            val validUid = requireUserId()
            val clampedBattery = batteryPercent.coerceIn(0, 100).toLong()
            val memberRef = db.collection("couples").document(coupleId)
                .collection("members").document(validUid)

            val updates = mutableMapOf<String, Any>(
                "privacyMode" to privacyMode.name,
                "privacyRadiusMeters" to privacyRadiusMeters.coerceIn(500L, 5000L),
                "powerMode" to powerMode.name,
                "batteryPercent" to clampedBattery,
                "charging" to charging,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (privacyMode == PrivacyMode.HIDDEN) {
                updates["lat"] = FieldValue.delete()
                updates["lng"] = FieldValue.delete()
                updates["accuracyMeters"] = FieldValue.delete()
                updates["locationLabel"] = FieldValue.delete()
            } else {
                updates["lat"] = lat.coerceIn(-90.0, 90.0)
                updates["lng"] = lng.coerceIn(-180.0, 180.0)
                updates["accuracyMeters"] = accuracyMeters.coerceIn(0.0, 50_000.0)
                if (!locationLabel.isNullOrBlank()) {
                    updates["locationLabel"] = locationLabel.take(120)
                }
            }
            memberRef.update(updates).await()

            if (recordHistory && privacyMode != PrivacyMode.HIDDEN) {
                val safeMembers = memberUids.ifEmpty { listOf(validUid) }.distinct().take(2)
                val historyRef = db.collection("couples").document(coupleId)
                    .collection("locations").document()
                val historyPayload = mutableMapOf<String, Any?>(
                    "userId" to validUid,
                    "coupleId" to coupleId,
                    "memberUids" to safeMembers,
                    "dateKey" to todayDateKey(),
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50_000.0),
                    "placeLabel" to locationLabel?.takeIf { it.isNotBlank() }?.take(120),
                    "privacyApplied" to privacyMode.name,
                    "batteryPercent" to clampedBattery,
                    "recordedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                historyRef.set(historyPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SOS EMERGENCY SIGNAL ---

    suspend fun triggerSosAlert(
        coupleId: String,
        memberUids: List<String>,
        senderName: String,
        lat: Double,
        lng: Double,
        batteryPercent: Int,
        charging: Boolean,
        locationLabel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "couples/$coupleId/members/${uid ?: "unauthenticated"}"
        return try {
            val validUid = requireUserId()
            val nowMs = System.currentTimeMillis()
            val safeMembers = memberUids.ifEmpty { listOf(validUid) }.distinct().take(2)
            val safeName = senderName.trim().ifBlank { "Pasangan" }.take(60)
            val safeLabel = locationLabel.trim().ifBlank { String.format(Locale.US, "%.4f, %.4f", lat, lng) }.take(120)
            val safeBattery = batteryPercent.coerceIn(0, 100).toLong()

            val batch = db.batch()
            val memberRef = db.collection("couples").document(coupleId)
                .collection("members").document(validUid)
            batch.update(
                memberRef,
                mapOf(
                    "sosActive" to true,
                    "sosTriggeredAtMillis" to nowMs,
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "locationLabel" to safeLabel,
                    "batteryPercent" to safeBattery,
                    "charging" to charging,
                    "statusText" to "SOS Darurat Aktif!",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val msgRef = db.collection("couples").document(coupleId)
                .collection("messages").document()
            batch.set(
                msgRef,
                mapOf(
                    "coupleId" to coupleId,
                    "senderId" to validUid,
                    "senderName" to safeName,
                    "memberUids" to safeMembers,
                    "messageType" to ChatMessageType.SOS_ALERT.name,
                    "text" to "SOS DARURAT! Butuh bantuan segera di $safeLabel (Baterai $safeBattery%).",
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "locationLabel" to safeLabel,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearSosAlert(coupleId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "couples/$coupleId/members/${uid ?: "unauthenticated"}"
        return try {
            val validUid = requireUserId()
            db.collection("couples").document(coupleId)
                .collection("members").document(validUid)
                .update(
                    mapOf(
                        "sosActive" to false,
                        "statusText" to "Sudah aman",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- DAILY LOCATION HISTORY ---

    fun observeLocationHistory(coupleId: String, currentUserId: String): Flow<List<LocationHistoryPoint>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/locations"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("locations")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LocationHistoryPoint::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.recordedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    // --- SAFE ZONES ---

    fun observeSafeZones(coupleId: String, currentUserId: String): Flow<List<SafeZone>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/safeZones"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("safeZones")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SafeZone::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addSafeZone(
        coupleId: String,
        memberUids: List<String>,
        name: String,
        iconType: SafeZoneIcon,
        lat: Double,
        lng: Double,
        radiusMeters: Long,
        notifyOnEnter: Boolean,
        notifyOnExit: Boolean
    ): Result<Unit> {
        var path = "couples/$coupleId/safeZones"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama tempat aman tidak boleh kosong." }
            val docRef = db.collection("couples").document(coupleId)
                .collection("safeZones").document()
            path = docRef.path
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val payload = mapOf(
                "coupleId" to coupleId,
                "createdBy" to uid,
                "memberUids" to safeMembers,
                "name" to cleanName,
                "iconType" to iconType.name,
                "lat" to lat.coerceIn(-90.0, 90.0),
                "lng" to lng.coerceIn(-180.0, 180.0),
                "radiusMeters" to radiusMeters.coerceIn(100L, 5000L),
                "notifyOnEnter" to notifyOnEnter,
                "notifyOnExit" to notifyOnExit,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSafeZone(coupleId: String, zoneId: String): Result<Unit> {
        val path = "couples/$coupleId/safeZones/$zoneId"
        return try {
            requireUserId()
            require(zoneId.isNotBlank())
            db.collection("couples").document(coupleId)
                .collection("safeZones").document(zoneId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- SHARED MOMENTS ---

    fun observeSharedMoments(coupleId: String, currentUserId: String): Flow<List<SharedMoment>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/moments"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("moments")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SharedMoment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addSharedMoment(
        coupleId: String,
        memberUids: List<String>,
        title: String,
        note: String,
        category: MomentCategory,
        lat: Double,
        lng: Double,
        placeLabel: String?
    ): Result<Unit> {
        var path = "couples/$coupleId/moments"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(60)
            require(cleanTitle.isNotEmpty()) { "Judul momen tidak boleh kosong." }
            val docRef = db.collection("couples").document(coupleId)
                .collection("moments").document()
            path = docRef.path
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val payload = mutableMapOf<String, Any?>(
                "coupleId" to coupleId,
                "createdBy" to uid,
                "memberUids" to safeMembers,
                "title" to cleanTitle,
                "note" to note.trim().takeIf { it.isNotEmpty() }?.take(200),
                "category" to category.name,
                "lat" to lat.coerceIn(-90.0, 90.0),
                "lng" to lng.coerceIn(-180.0, 180.0),
                "placeLabel" to placeLabel?.takeIf { it.isNotBlank() }?.take(120),
                "dateKey" to todayDateKey(),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSharedMoment(coupleId: String, momentId: String): Result<Unit> {
        val path = "couples/$coupleId/moments/$momentId"
        return try {
            requireUserId()
            require(momentId.isNotBlank())
            db.collection("couples").document(coupleId)
                .collection("moments").document(momentId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- COUPLE CHAT (TEXT, QUICK STATUS, LOCATION PIN, PHOTO, VOICE NOTE, REACTIONS) ---

    fun observeMessages(coupleId: String, currentUserId: String): Flow<List<ChatMessage>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/messages"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("messages")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun sendChatMessage(
        coupleId: String,
        memberUids: List<String>,
        senderName: String,
        type: ChatMessageType,
        text: String,
        lat: Double? = null,
        lng: Double? = null,
        locationLabel: String? = null,
        mediaBase64: String? = null,
        audioDurationSec: Long? = null
    ): Result<Unit> {
        var path = "couples/$coupleId/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty()) { "Pesan tidak boleh kosong." }
            if (mediaBase64 != null) {
                require(mediaBase64.length <= 220_000) { "Ukuran media terlalu besar." }
            }
            val safeName = senderName.trim().ifBlank { "Aku" }.take(60)
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val docRef = db.collection("couples").document(coupleId)
                .collection("messages").document()
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "coupleId" to coupleId,
                "senderId" to uid,
                "senderName" to safeName,
                "memberUids" to safeMembers,
                "messageType" to type.name,
                "text" to cleanText,
                "lat" to lat?.coerceIn(-90.0, 90.0),
                "lng" to lng?.coerceIn(-180.0, 180.0),
                "locationLabel" to locationLabel?.takeIf { it.isNotBlank() }?.take(120),
                "mediaBase64" to mediaBase64,
                "audioDurationSec" to audioDurationSec?.coerceIn(0L, 15L),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()

            if (type == ChatMessageType.QUICK_STATUS) {
                db.collection("couples").document(coupleId)
                    .collection("members").document(uid)
                    .update(
                        mapOf(
                            "statusText" to cleanText.take(120),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reactToMessage(
        coupleId: String,
        messageId: String,
        reaction: String
    ): Result<Unit> {
        val path = "couples/$coupleId/messages/$messageId"
        return try {
            requireUserId()
            require(messageId.isNotBlank())
            val safeReaction = reaction.trim().take(16)
            db.collection("couples").document(coupleId)
                .collection("messages").document(messageId)
                .update(mapOf("reaction" to safeReaction))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPreExistingDocsWithPartner(
        coupleId: String,
        fullMemberUids: List<String>,
        safeZones: List<SafeZone>,
        moments: List<SharedMoment>,
        messages: List<ChatMessage>,
        locations: List<LocationHistoryPoint>
    ): Result<Unit> {
        if (fullMemberUids.size < 2) return Result.success(Unit)
        val path = "couples/$coupleId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            var ops = 0
            safeZones.filter { it.memberUids.size < 2 }.take(25).forEach { zone ->
                batch.update(
                    db.collection("couples").document(coupleId).collection("safeZones").document(zone.id),
                    mapOf("memberUids" to fullMemberUids, "updatedAt" to FieldValue.serverTimestamp())
                )
                ops++
            }
            moments.filter { it.createdBy == uid && it.memberUids.size < 2 }.take(25).forEach { m ->
                batch.update(
                    db.collection("couples").document(coupleId).collection("moments").document(m.id),
                    mapOf("memberUids" to fullMemberUids)
                )
                ops++
            }
            messages.filter { it.senderId == uid && it.memberUids.size < 2 }.take(35).forEach { msg ->
                batch.update(
                    db.collection("couples").document(coupleId).collection("messages").document(msg.id),
                    mapOf("memberUids" to fullMemberUids)
                )
                ops++
            }
            locations.filter { it.userId == uid && it.memberUids.size < 2 }.take(35).forEach { pt ->
                batch.update(
                    db.collection("couples").document(coupleId).collection("locations").document(pt.id),
                    mapOf("memberUids" to fullMemberUids)
                )
                ops++
            }
            if (ops > 0) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- WEBRTC VIDEO / VOICE CALL SIGNALING ---

    fun observeCoupleCalls(coupleId: String, currentUserId: String): Flow<List<VideoCallSession>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/calls"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("calls")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoCallSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeCallSession(
        coupleId: String,
        callId: String,
        currentUserId: String
    ): Flow<VideoCallSession?> = flow {
        require(coupleId.isNotBlank() && callId.isNotBlank())
        val path = "couples/$coupleId/calls/$callId"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(VideoCallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createCallSession(
        coupleId: String,
        memberUids: List<String>,
        callerName: String,
        callType: CallType,
        offerSdp: String
    ): Result<VideoCallSession> {
        var path = "couples/$coupleId/calls"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val safeName = callerName.trim().ifBlank { "Pasangan" }.take(60)
            val docRef = db.collection("couples").document(coupleId)
                .collection("calls").document()
            path = docRef.path
            val payload = mapOf(
                "coupleId" to coupleId,
                "memberUids" to safeMembers,
                "callerId" to uid,
                "callerName" to safeName,
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "offerSdp" to offerSdp.take(30_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                VideoCallSession(
                    id = docRef.id,
                    coupleId = coupleId,
                    memberUids = safeMembers,
                    callerId = uid,
                    callerName = safeName,
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    offerSdp = offerSdp
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun answerCallSession(
        coupleId: String,
        callId: String,
        answerSdp: String
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            val uid = requireUserId()
            db.collection("couples").document(coupleId)
                .collection("calls").document(callId)
                .update(
                    mapOf(
                        "calleeId" to uid,
                        "status" to CallStatus.CONNECTED.name,
                        "answerSdp" to answerSdp.take(30_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(
        coupleId: String,
        callId: String,
        status: CallStatus
    ): Result<Unit> {
        val path = "couples/$coupleId/calls/$callId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("calls").document(callId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeIceCandidates(
        coupleId: String,
        callId: String,
        currentUserId: String
    ): Flow<List<CallIceCandidate>> = flow {
        require(coupleId.isNotBlank() && callId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/calls/$callId/candidates"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("calls").document(callId)
                .collection("candidates")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CallIceCandidate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun addIceCandidate(
        coupleId: String,
        callId: String,
        memberUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        var path = "couples/$coupleId/calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val docRef = db.collection("couples").document(coupleId)
                .collection("calls").document(callId)
                .collection("candidates").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "coupleId" to coupleId,
                    "callId" to callId,
                    "senderId" to uid,
                    "memberUids" to safeMembers,
                    "sdpMid" to sdpMid.take(100),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 20).toLong(),
                    "candidate" to candidate.take(2000),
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

    // --- COUPLE MINI-GAMES: SEBERAPA KENAL (QUIZ ROUNDS) ---

    fun observeQuizRounds(
        coupleId: String,
        currentUserId: String
    ): Flow<List<CoupleQuizRound>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/quizRounds"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("quizRounds")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CoupleQuizRound::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createQuizRound(
        coupleId: String,
        memberUids: List<String>,
        category: QuizCategory,
        questionId: String,
        questionText: String,
        optionA: String,
        optionB: String,
        roundNumber: Long
    ): Result<String> {
        var path = "couples/$coupleId/quizRounds"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val partnerUid = safeMembers.firstOrNull { it != uid }
            val docRef = db.collection("couples").document(coupleId)
                .collection("quizRounds").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "coupleId" to coupleId,
                "memberUids" to safeMembers,
                "createdBy" to uid,
                "category" to category.name,
                "questionId" to questionId.take(40),
                "questionText" to questionText.take(200),
                "optionA" to optionA.take(100),
                "optionB" to optionB.take(100),
                "player1Uid" to uid,
                "roundNumber" to roundNumber.coerceIn(1L, 10000L),
                "status" to QuizRoundStatus.PLAYING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!partnerUid.isNullOrBlank()) {
                payload["player2Uid"] = partnerUid
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitQuizAnswer(
        coupleId: String,
        round: CoupleQuizRound,
        choice: String
    ): Result<Unit> {
        val path = "couples/$coupleId/quizRounds/${round.id}"
        return try {
            val uid = requireUserId()
            val safeChoice = if (choice == "A") "A" else "B"
            val isPlayer1 = uid == round.player1Uid
            val otherAnswered = if (isPlayer1) {
                !round.player2Answer.isNullOrBlank()
            } else {
                !round.player1Answer.isNullOrBlank()
            }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isPlayer1) {
                updates["player1Answer"] = safeChoice
            } else {
                updates["player2Uid"] = uid
                updates["player2Answer"] = safeChoice
            }
            if (otherAnswered) {
                updates["status"] = QuizRoundStatus.REVEALED.name
            }
            db.collection("couples").document(coupleId)
                .collection("quizRounds").document(round.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- COUPLE MINI-GAMES: TEBAK GAMBAR LIVE (DRAW ROUNDS) ---

    fun observeDrawRounds(
        coupleId: String,
        currentUserId: String
    ): Flow<List<DrawGuessRound>> = flow {
        require(coupleId.isNotBlank() && currentUserId.isNotBlank())
        val path = "couples/$coupleId/drawRounds"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("drawRounds")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DrawGuessRound::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createDrawRound(
        coupleId: String,
        memberUids: List<String>,
        drawerName: String,
        secretWord: String,
        hintCategory: String,
        durationMillis: Long = 60_000L
    ): Result<String> {
        var path = "couples/$coupleId/drawRounds"
        return try {
            val uid = requireUserId()
            val safeMembers = memberUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val guesserUid = safeMembers.firstOrNull { it != uid }
            val docRef = db.collection("couples").document(coupleId)
                .collection("drawRounds").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "coupleId" to coupleId,
                "memberUids" to safeMembers,
                "drawerUid" to uid,
                "drawerName" to drawerName.trim().ifBlank { "Pasangan" }.take(60),
                "secretWord" to secretWord.trim().take(60),
                "hintCategory" to hintCategory.trim().take(40),
                "strokesJson" to "",
                "guessCount" to 0L,
                "status" to DrawGuessStatus.DRAWING.name,
                "roundEndsAtMillis" to (System.currentTimeMillis() + durationMillis),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!guesserUid.isNullOrBlank()) {
                payload["guesserUid"] = guesserUid
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDrawStrokes(
        coupleId: String,
        roundId: String,
        strokesJson: String
    ): Result<Unit> {
        val path = "couples/$coupleId/drawRounds/$roundId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("drawRounds").document(roundId)
                .update(
                    mapOf(
                        "strokesJson" to strokesJson.take(120000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun swapDrawWord(
        coupleId: String,
        roundId: String,
        newSecretWord: String,
        newHintCategory: String,
        durationMillis: Long = 60_000L
    ): Result<Unit> {
        val path = "couples/$coupleId/drawRounds/$roundId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("drawRounds").document(roundId)
                .update(
                    mapOf(
                        "secretWord" to newSecretWord.trim().take(60),
                        "hintCategory" to newHintCategory.trim().take(40),
                        "strokesJson" to "",
                        "roundEndsAtMillis" to (System.currentTimeMillis() + durationMillis),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitDrawGuess(
        coupleId: String,
        round: DrawGuessRound,
        guessText: String,
        isCorrect: Boolean
    ): Result<Unit> {
        val path = "couples/$coupleId/drawRounds/${round.id}"
        return try {
            val uid = requireUserId()
            val cleaned = guessText.trim().take(80)
            require(cleaned.isNotEmpty()) { "Tebakan tidak boleh kosong." }
            val nextCount = (round.guessCount + 1L).coerceAtMost(200L)
            val updates = mutableMapOf<String, Any>(
                "guesserUid" to uid,
                "lastGuess" to cleaned,
                "lastGuessBy" to uid,
                "guessCount" to nextCount,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCorrect) {
                updates["winnerUid"] = uid
                updates["status"] = DrawGuessStatus.GUESSED.name
            }
            db.collection("couples").document(coupleId)
                .collection("drawRounds").document(round.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finishDrawRoundTimeout(
        coupleId: String,
        roundId: String
    ): Result<Unit> {
        val path = "couples/$coupleId/drawRounds/$roundId"
        return try {
            requireUserId()
            db.collection("couples").document(coupleId)
                .collection("drawRounds").document(roundId)
                .update(
                    mapOf(
                        "status" to DrawGuessStatus.TIMEOUT.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
