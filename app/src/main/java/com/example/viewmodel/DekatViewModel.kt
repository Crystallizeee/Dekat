package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.call.CallUiState
import com.example.call.CoupleCallController
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.ChatMessageType
import com.example.data.CoupleRoom
import com.example.data.DekatRepository
import com.example.data.LocationHistoryPoint
import com.example.data.MemberPresence
import com.example.data.MomentCategory
import com.example.data.PowerMode
import com.example.data.PrivacyMode
import com.example.data.QuizCategory
import com.example.data.SafeZone
import com.example.data.SafeZoneIcon
import com.example.data.SharedMoment
import com.example.data.UserProfile
import com.example.game.CoupleGameController
import com.example.game.CoupleGameMode
import com.example.game.CoupleGamesUiState
import com.example.game.DrawStroke
import com.example.hub.BucketCategory
import com.example.hub.BucketListItem
import com.example.hub.CoupleHubController
import com.example.hub.CoupleHubRepository
import com.example.hub.CoupleHubSection
import com.example.hub.CoupleHubUiState
import com.example.hub.PetSpecies
import com.example.hub.SpecialDateType
import com.example.hub.WheelCategory
import com.example.location.BatteryAwareLocationTracker
import com.example.location.DeviceTelemetryFix
import com.example.location.GeoMath
import com.example.location.ReverseGeocoderHelper
import com.example.location.SafeAlertBanner
import com.example.location.SafeDistanceAlertManager
import com.example.media.ChatPhotoCompressor
import com.example.ui.map.HighlightedPin
import com.example.ui.map.MapCameraState
import com.example.widget.DekatAppWidgetProvider
import com.example.widget.DekatWidgetSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MainTab {
    MAP, HISTORY, CHAT, GAMES, PRIVACY
}

enum class HistoryOwnerFilter(val label: String) {
    ALL("Semua"),
    ME("Kamu"),
    PARTNER("Pasangan")
}

data class WeeklySummaryStats(
    val totalDistanceMeters: Double,
    val totalPoints: Int,
    val topPlaceLabel: String,
    val momentsCount: Int
)

data class DekatDashboardUiState(
    val isLoadingProfile: Boolean = true,
    val profile: UserProfile? = null,
    val coupleRoom: CoupleRoom? = null,
    val myPresence: MemberPresence? = null,
    val partnerPresence: MemberPresence? = null,
    val safeZones: List<SafeZone> = emptyList(),
    val sharedMoments: List<SharedMoment> = emptyList(),
    val allHistory: List<LocationHistoryPoint> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val selectedTab: MainTab = MainTab.MAP,
    val selectedDateKey: String = "",
    val availableDateKeys: List<String> = emptyList(),
    val historyFilter: HistoryOwnerFilter = HistoryOwnerFilter.ALL,
    val cameraState: MapCameraState = MapCameraState(),
    val highlightedPin: HighlightedPin? = null,
    val hasLocationPermission: Boolean = false,
    val deviceBatteryPercent: Int = 100,
    val deviceCharging: Boolean = false,
    val lowBatteryAutoThrottled: Boolean = false,
    val latestFix: DeviceTelemetryFix? = null,
    val activeAlertBanner: SafeAlertBanner? = null,
    val actionInProgress: Boolean = false,
    val userMessage: String? = null,
    val errorMessage: String? = null
) {
    val isPairedRoomCreated: Boolean
        get() = coupleRoom != null

    val hasPartnerJoined: Boolean
        get() = (coupleRoom?.memberUids?.size ?: 0) >= 2

    val isPrivacyScheduleCurrentlyActive: Boolean
        get() {
            val prof = profile ?: return false
            if (!prof.privacyScheduleEnabled) return false
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return GeoMath.isWithinScheduleHour(
                currentHour,
                prof.privacyScheduleStartHour.toInt(),
                prof.privacyScheduleEndHour.toInt()
            )
        }

    val effectivePrivacyMode: PrivacyMode
        get() {
            val prof = profile ?: return PrivacyMode.PRECISE
            val manual = prof.resolvedPrivacyMode()
            return if (isPrivacyScheduleCurrentlyActive && manual == PrivacyMode.PRECISE) {
                prof.resolvedScheduleMode()
            } else {
                manual
            }
        }

    val partnerDistanceMeters: Double?
        get() {
            val my = myPresence ?: return null
            val partner = partnerPresence ?: return null
            if (!my.hasCoordinates() || !partner.hasCoordinates()) return null
            return GeoMath.haversineMeters(my.lat!!, my.lng!!, partner.lat!!, partner.lng!!)
        }

    val isOutsideSafeDistance: Boolean
        get() {
            val room = coupleRoom ?: return false
            if (!room.safeDistanceAlertEnabled) return false
            val dist = partnerDistanceMeters ?: return false
            return dist > room.maxSafeDistanceMeters.toDouble()
        }

    fun filteredHistory(currentUserId: String): List<LocationHistoryPoint> {
        return allHistory.filter { pt ->
            val dateMatches = pt.dateKey == selectedDateKey
            val ownerMatches = when (historyFilter) {
                HistoryOwnerFilter.ALL -> true
                HistoryOwnerFilter.ME -> pt.userId == currentUserId
                HistoryOwnerFilter.PARTNER -> pt.userId != currentUserId
            }
            dateMatches && ownerMatches
        }
    }

    fun computeWeeklySummary(): WeeklySummaryStats {
        val recentSet = availableDateKeys.toSet()
        val weekPoints = allHistory.filter { it.dateKey in recentSet }
        val byUser = weekPoints.groupBy { it.userId }
        val totalDist = byUser.values.sumOf { pts -> GeoMath.totalRouteDistanceMeters(pts) }
        val placeCounts = weekPoints
            .mapNotNull { it.placeLabel?.trim()?.takeIf { lbl -> lbl.isNotEmpty() && !lbl.startsWith("Area Perkiraan") } }
            .groupingBy { it }
            .eachCount()
        val topPlace = placeCounts.maxByOrNull { it.value }?.key ?: "Belum tercatat"
        return WeeklySummaryStats(
            totalDistanceMeters = totalDist,
            totalPoints = weekPoints.size,
            topPlaceLabel = topPlace,
            momentsCount = sharedMoments.size
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DekatViewModel(
    private val appContext: Context,
    private val repository: DekatRepository,
    private val hubRepository: CoupleHubRepository,
    private val locationTracker: BatteryAwareLocationTracker,
    private val geocoderHelper: ReverseGeocoderHelper,
    private val alertManager: SafeDistanceAlertManager,
    val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String?
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MainTab.MAP)
    private val _selectedDateKey = MutableStateFlow(repository.todayDateKey())
    private val _historyFilter = MutableStateFlow(HistoryOwnerFilter.ALL)
    private val _cameraState = MutableStateFlow(MapCameraState())
    private val _highlightedPin = MutableStateFlow<HighlightedPin?>(null)
    private val _hasLocationPermission = MutableStateFlow(locationTracker.hasLocationPermission())
    private val _latestFix = MutableStateFlow<DeviceTelemetryFix?>(null)
    private val initialBatt = locationTracker.readBatteryStatus()
    private val _deviceBattery = MutableStateFlow(initialBatt.percent)
    private val _deviceCharging = MutableStateFlow(initialBatt.charging)
    private val _activeAlertBanner = MutableStateFlow<SafeAlertBanner?>(null)
    private val _actionInProgress = MutableStateFlow(false)
    private val _userMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private var hasAutoCenteredCamera = false
    private var lastHistoryRecordedAtMs = 0L
    private var lastHistoryLat: Double? = null
    private var lastHistoryLng: Double? = null
    private var lastPublishedAtMs = 0L
    private var lastSyncedPartnerCount = 0
    private var locationCollectionJob: Job? = null

    private val callController = CoupleCallController(
        appContext = appContext,
        repository = repository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onNotifyMessage = { msg -> _userMessage.value = msg },
        onNotifyError = { err -> _errorMessage.value = err }
    )
    val callState: StateFlow<CallUiState> = callController.callState

    private val gameController = CoupleGameController(
        repository = repository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onNotifyMessage = { msg -> _userMessage.value = msg },
        onNotifyError = { err -> _errorMessage.value = err }
    )
    val gameState: StateFlow<CoupleGamesUiState> = gameController.gameState

    private val hubController = CoupleHubController(
        appContext = appContext,
        repository = hubRepository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onNotifyMessage = { msg -> _userMessage.value = msg },
        onNotifyError = { err -> _errorMessage.value = err }
    )
    val hubState: StateFlow<CoupleHubUiState> = hubController.hubState

    private val _callAutoEndRemainingSec = MutableStateFlow<Long?>(null)
    val callAutoEndRemainingSec: StateFlow<Long?> = _callAutoEndRemainingSec
    private var callAutoEndJob: Job? = null

    private val dateKeys: List<String> = buildRecentDateKeys(7)

    private val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Profile observe error", root)
                emit(UiState.Error(root.localizedMessage ?: "Gagal memuat profil."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val coupleIdFlow = profileState
        .map { state -> (state as? UiState.Success)?.data?.coupleId.orEmpty() }
        .distinctUntilChanged()

    private val coupleRoomFlow: StateFlow<CoupleRoom?> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeCoupleRoom(coupleId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    _errorMessage.value = firestoreError?.localizedMessage ?: "Gagal memuat ruang pasangan."
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val verifiedCoupleIdFlow = coupleRoomFlow
        .map { room -> room?.id.orEmpty() }
        .distinctUntilChanged()

    private val myPresenceFlow: StateFlow<MemberPresence?> = verifiedCoupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeMemberPresence(coupleId, currentUserId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val partnerPresenceFlow: StateFlow<MemberPresence?> = coupleRoomFlow
        .map { room ->
            if (room == null) Pair("", "")
            else {
                val partnerId = room.memberUids.firstOrNull { it != currentUserId }.orEmpty()
                Pair(room.id, partnerId)
            }
        }
        .distinctUntilChanged()
        .flatMapLatest { (coupleId, partnerId) ->
            if (coupleId.isBlank() || partnerId.isBlank()) flowOf(null)
            else repository.observeMemberPresence(coupleId, partnerId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val safeZonesFlow: StateFlow<List<SafeZone>> = verifiedCoupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeSafeZones(coupleId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val momentsFlow: StateFlow<List<SharedMoment>> = verifiedCoupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeSharedMoments(coupleId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val historyFlow: StateFlow<List<LocationHistoryPoint>> = verifiedCoupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeLocationHistory(coupleId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val messagesFlow: StateFlow<List<ChatMessage>> = verifiedCoupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeMessages(coupleId, currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val coreDataFlow = combine(
        profileState,
        coupleRoomFlow,
        myPresenceFlow,
        partnerPresenceFlow,
        safeZonesFlow
    ) { prof, room, myPres, partnerPres, zones ->
        CoreBundle(prof, room, myPres, partnerPres, zones)
    }

    private val secondaryDataFlow = combine(
        historyFlow,
        messagesFlow,
        momentsFlow,
        _selectedTab,
        _selectedDateKey
    ) { hist, msgs, moments, tab, dateKey ->
        SecondaryBundle(hist, msgs, moments, tab, dateKey)
    }

    private val deviceUiFlow = combine(
        _cameraState,
        _highlightedPin,
        _hasLocationPermission,
        _latestFix,
        combine(_deviceBattery, _deviceCharging, _historyFilter) { b, c, f -> Triple(b, c, f) }
    ) { cam, pin, hasPerm, fix, battFilter ->
        DeviceBundle(cam, pin, hasPerm, fix, battFilter.first, battFilter.second, battFilter.third)
    }

    private val statusFlow = combine(
        _activeAlertBanner,
        _actionInProgress,
        _userMessage,
        _errorMessage
    ) { alert, busy, msg, err ->
        StatusBundle(alert, busy, msg, err)
    }

    val uiState: StateFlow<DekatDashboardUiState> = combine(
        coreDataFlow,
        secondaryDataFlow,
        deviceUiFlow,
        statusFlow
    ) { core, sec, dev, st ->
        val profile = (core.profileState as? UiState.Success)?.data
        val profErr = (core.profileState as? UiState.Error)?.message
        DekatDashboardUiState(
            isLoadingProfile = core.profileState is UiState.Loading,
            profile = profile,
            coupleRoom = core.coupleRoom,
            myPresence = core.myPresence,
            partnerPresence = core.partnerPresence,
            safeZones = core.safeZones,
            sharedMoments = sec.moments,
            allHistory = sec.history,
            messages = sec.messages,
            selectedTab = sec.selectedTab,
            selectedDateKey = sec.selectedDateKey,
            availableDateKeys = dateKeys,
            historyFilter = dev.historyFilter,
            cameraState = dev.cameraState,
            highlightedPin = dev.highlightedPin,
            hasLocationPermission = dev.hasLocationPermission,
            deviceBatteryPercent = dev.batteryPercent,
            deviceCharging = dev.charging,
            lowBatteryAutoThrottled = dev.latestFix?.lowBatteryAutoThrottled == true,
            latestFix = dev.latestFix,
            activeAlertBanner = st.alertBanner,
            actionInProgress = st.actionInProgress,
            userMessage = st.userMessage,
            errorMessage = st.errorMessage ?: profErr
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DekatDashboardUiState(
            selectedDateKey = repository.todayDateKey(),
            availableDateKeys = dateKeys
        )
    )

    init {
        ensureProfileInitialized()
        observeLocationPipeline()
        observeSafetyEvaluationAndWidget()
        observePartnerJoinBackfill()
        observeCoupleIncomingCalls()
        observeCallAutoEndCleanup()
    }

    private fun observeCallAutoEndCleanup() {
        viewModelScope.launch {
            callState
                .map { it.isInCall }
                .distinctUntilChanged()
                .collect { inCall ->
                    if (!inCall) {
                        callAutoEndJob?.cancel()
                        callAutoEndJob = null
                        _callAutoEndRemainingSec.value = null
                    }
                }
        }
    }

    private fun observeCoupleIncomingCalls() {
        viewModelScope.launch {
            verifiedCoupleIdFlow.collect { coupleId ->
                callController.observeIncomingCalls(coupleId)
                gameController.observeCoupleGames(coupleId)
                hubController.observeCoupleHub(coupleId)
            }
        }
    }

    private fun ensureProfileInitialized() {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName, initialEmail)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Gagal menginisialisasi akun."
                }
        }
    }

    private fun observeLocationPipeline() {
        viewModelScope.launch {
            combine(
                _hasLocationPermission,
                profileState.map { (it as? UiState.Success)?.data },
                coupleRoomFlow
            ) { hasPerm, profile, room ->
                Triple(hasPerm, profile, room)
            }
                .distinctUntilChanged { a, b ->
                    a.first == b.first &&
                        a.second?.powerMode == b.second?.powerMode &&
                        a.second?.autoPowerSaverEnabled == b.second?.autoPowerSaverEnabled &&
                        a.second?.privacyMode == b.second?.privacyMode &&
                        a.second?.privacyRadiusMeters == b.second?.privacyRadiusMeters &&
                        a.second?.privacyUntilMillis == b.second?.privacyUntilMillis &&
                        a.second?.privacyScheduleEnabled == b.second?.privacyScheduleEnabled &&
                        a.second?.privacyScheduleMode == b.second?.privacyScheduleMode &&
                        a.second?.privacyScheduleStartHour == b.second?.privacyScheduleStartHour &&
                        a.second?.privacyScheduleEndHour == b.second?.privacyScheduleEndHour &&
                        a.third?.id == b.third?.id
                }
                .collect { (hasPerm, profile, room) ->
                    locationCollectionJob?.cancel()
                    if (!hasPerm || profile == null || room == null) return@collect

                    val requestedPower = profile.resolvedPowerMode()
                    locationCollectionJob = viewModelScope.launch {
                        locationTracker.observeLocationUpdates(
                            requestedPowerMode = requestedPower,
                            autoPowerSaverEnabled = profile.autoPowerSaverEnabled
                        ).collect { fix ->
                            _latestFix.value = fix
                            _deviceBattery.value = fix.batteryPercent
                            _deviceCharging.value = fix.charging

                            if (!hasAutoCenteredCamera) {
                                hasAutoCenteredCamera = true
                                _cameraState.value = MapCameraState(fix.lat, fix.lng, 14.5f)
                            }

                            handleNewTelemetryFix(fix, profile, room)
                        }
                    }
                }
        }
    }

    private suspend fun handleNewTelemetryFix(
        fix: DeviceTelemetryFix,
        profile: UserProfile,
        room: CoupleRoom
    ) {
        val now = System.currentTimeMillis()
        var manualPrivacy = profile.resolvedPrivacyMode()
        if (manualPrivacy != PrivacyMode.PRECISE &&
            profile.privacyUntilMillis > 0L &&
            now >= profile.privacyUntilMillis
        ) {
            manualPrivacy = PrivacyMode.PRECISE
            repository.updateUserPreferences(
                coupleId = room.id,
                privacyMode = PrivacyMode.PRECISE,
                privacyRadiusMeters = profile.privacyRadiusMeters,
                privacyUntilMillis = 0L,
                privacyScheduleEnabled = profile.privacyScheduleEnabled,
                privacyScheduleMode = profile.resolvedScheduleMode(),
                privacyScheduleStartHour = profile.privacyScheduleStartHour.toInt(),
                privacyScheduleEndHour = profile.privacyScheduleEndHour.toInt(),
                powerMode = profile.resolvedPowerMode(),
                autoPowerSaverEnabled = profile.autoPowerSaverEnabled
            )
        }

        // Apply automatic daily privacy schedule when active
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val scheduleActive = profile.privacyScheduleEnabled && GeoMath.isWithinScheduleHour(
            currentHour,
            profile.privacyScheduleStartHour.toInt(),
            profile.privacyScheduleEndHour.toInt()
        )
        val effectivePrivacy = if (scheduleActive && manualPrivacy == PrivacyMode.PRECISE) {
            profile.resolvedScheduleMode()
        } else {
            manualPrivacy
        }

        val minPublishMs = (fix.effectivePowerMode.intervalMs / 2).coerceAtLeast(8_000L)
        if (now - lastPublishedAtMs < minPublishMs && lastPublishedAtMs != 0L) return
        lastPublishedAtMs = now

        if (effectivePrivacy == PrivacyMode.HIDDEN) {
            repository.publishLiveLocation(
                coupleId = room.id,
                memberUids = room.memberUids,
                lat = 0.0,
                lng = 0.0,
                accuracyMeters = 0.0,
                batteryPercent = fix.batteryPercent,
                charging = fix.charging,
                privacyMode = PrivacyMode.HIDDEN,
                privacyRadiusMeters = profile.privacyRadiusMeters,
                powerMode = fix.effectivePowerMode,
                locationLabel = null,
                recordHistory = false
            )
            return
        }

        val (broadcastLat, broadcastLng) = if (effectivePrivacy == PrivacyMode.APPROXIMATE) {
            GeoMath.applyApproximatePrivacy(
                fix.lat,
                fix.lng,
                profile.privacyRadiusMeters,
                currentUserId
            )
        } else {
            Pair(fix.lat, fix.lng)
        }

        val matchedZone = GeoMath.findMatchingZone(broadcastLat, broadcastLng, safeZonesFlow.value)
        val locationLabel = when {
            effectivePrivacy == PrivacyMode.APPROXIMATE -> {
                val approxPlace = geocoderHelper.resolvePlaceLabel(broadcastLat, broadcastLng)
                if (approxPlace != null) "Sekitar $approxPlace"
                else "Area Perkiraan (~${profile.privacyRadiusMeters / 1000.0} km)"
            }
            matchedZone != null -> matchedZone.name
            else -> geocoderHelper.resolvePlaceLabel(broadcastLat, broadcastLng)
                ?: String.format(Locale.US, "%.4f, %.4f", broadcastLat, broadcastLng)
        }

        val distFromLastHistory = if (lastHistoryLat != null && lastHistoryLng != null) {
            GeoMath.haversineMeters(lastHistoryLat!!, lastHistoryLng!!, broadcastLat, broadcastLng)
        } else {
            Double.MAX_VALUE
        }
        val shouldRecordHistory = distFromLastHistory >= fix.effectivePowerMode.historyMinDistanceMeters ||
            (now - lastHistoryRecordedAtMs) >= fix.effectivePowerMode.historyMinIntervalMs

        if (shouldRecordHistory) {
            lastHistoryLat = broadcastLat
            lastHistoryLng = broadcastLng
            lastHistoryRecordedAtMs = now
        }

        repository.publishLiveLocation(
            coupleId = room.id,
            memberUids = room.memberUids,
            lat = broadcastLat,
            lng = broadcastLng,
            accuracyMeters = fix.accuracyMeters,
            batteryPercent = fix.batteryPercent,
            charging = fix.charging,
            privacyMode = effectivePrivacy,
            privacyRadiusMeters = profile.privacyRadiusMeters,
            powerMode = fix.effectivePowerMode,
            locationLabel = locationLabel,
            recordHistory = shouldRecordHistory
        )
    }

    private fun observeSafetyEvaluationAndWidget() {
        viewModelScope.launch {
            combine(
                myPresenceFlow,
                partnerPresenceFlow,
                coupleRoomFlow,
                safeZonesFlow
            ) { my, partner, room, zones ->
                QuadBundle(my, partner, room, zones)
            }.collect { (my, partner, room, zones) ->
                // Update Home Screen AppWidget snapshot cleanly
                if (room != null) {
                    val myLat = my?.takeIf { it.hasCoordinates() }?.lat ?: _latestFix.value?.lat
                    val myLng = my?.takeIf { it.hasCoordinates() }?.lng ?: _latestFix.value?.lng
                    val pLat = partner?.takeIf { it.hasCoordinates() }?.lat
                    val pLng = partner?.takeIf { it.hasCoordinates() }?.lng
                    val dist = if (myLat != null && myLng != null && pLat != null && pLng != null) {
                        GeoMath.haversineMeters(myLat, myLng, pLat, pLng)
                    } else null
                    val outside = dist != null && room.safeDistanceAlertEnabled && dist > room.maxSafeDistanceMeters
                    val distanceText = when {
                        partner == null -> "Menunggu Pasangan"
                        partner.sosActive -> "SOS DARURAT!"
                        partner.resolvedPrivacyMode() == PrivacyMode.HIDDEN -> "Mode Privat"
                        dist != null -> GeoMath.formatDistance(dist)
                        else -> "Mencari GPS…"
                    }
                    val badge = when {
                        partner?.sosActive == true -> "SOS!"
                        outside -> "Di Luar Batas"
                        partner != null -> "Aman"
                        else -> "Kode: ${room.inviteCode}"
                    }
                    val partnerSummary = if (partner != null) {
                        val chargeIcon = if (partner.charging) "⚡" else ""
                        val place = partner.locationLabel?.takeIf { it.isNotBlank() } ?: "Terhubung"
                        "${partner.displayName} • $chargeIcon${partner.batteryPercent}% • $place"
                    } else {
                        "Bagikan kode ${room.inviteCode} ke pasanganmu"
                    }
                    DekatAppWidgetProvider.saveAndRefresh(
                        appContext,
                        DekatWidgetSnapshot(distanceText, badge, partnerSummary)
                    )
                }

                if (room == null || partner == null) return@collect
                val myLat = my?.takeIf { it.hasCoordinates() }?.lat ?: _latestFix.value?.lat
                val myLng = my?.takeIf { it.hasCoordinates() }?.lng ?: _latestFix.value?.lng
                val banner = alertManager.evaluatePartnerSafety(
                    myLat = myLat,
                    myLng = myLng,
                    partnerName = partner.displayName.ifBlank { "Pasangan" },
                    partnerLat = partner.takeIf { it.hasCoordinates() }?.lat,
                    partnerLng = partner.takeIf { it.hasCoordinates() }?.lng,
                    partnerBatteryPercent = partner.batteryPercent.toInt(),
                    partnerCharging = partner.charging,
                    partnerSosActive = partner.sosActive,
                    partnerSosTriggeredAtMs = partner.sosTriggeredAtMillis,
                    partnerLocationLabel = partner.locationLabel,
                    maxSafeDistanceMeters = room.maxSafeDistanceMeters,
                    distanceAlertsEnabled = room.safeDistanceAlertEnabled,
                    safeZones = zones
                )
                if (banner != null) {
                    _activeAlertBanner.value = banner
                }
            }
        }
    }

    private fun observePartnerJoinBackfill() {
        viewModelScope.launch {
            coupleRoomFlow.collect { room ->
                if (room != null && room.memberUids.size == 2 && lastSyncedPartnerCount < 2) {
                    lastSyncedPartnerCount = 2
                    repository.syncPreExistingDocsWithPartner(
                        coupleId = room.id,
                        fullMemberUids = room.memberUids,
                        safeZones = safeZonesFlow.value,
                        moments = momentsFlow.value,
                        messages = messagesFlow.value,
                        locations = historyFlow.value
                    )
                }
            }
        }
    }

    // --- PUBLIC USER ACTIONS ---

    fun onLocationPermissionResult(granted: Boolean) {
        _hasLocationPermission.value = granted || locationTracker.hasLocationPermission()
        val batt = locationTracker.readBatteryStatus()
        _deviceBattery.value = batt.percent
        _deviceCharging.value = batt.charging
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun selectHistoryDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun selectHistoryFilter(filter: HistoryOwnerFilter) {
        _historyFilter.value = filter
    }

    fun updateCamera(cameraState: MapCameraState) {
        _cameraState.value = cameraState
    }

    fun zoomBy(delta: Float) {
        _cameraState.update { it.copy(zoom = (it.zoom + delta).coerceIn(4f, 18f)) }
    }

    fun focusOnLocation(lat: Double, lng: Double, label: String? = null, zoom: Float = 15.5f) {
        _cameraState.value = MapCameraState(lat, lng, zoom)
        if (!label.isNullOrBlank()) {
            _highlightedPin.value = HighlightedPin(lat, lng, label)
        }
        _selectedTab.value = MainTab.MAP
    }

    fun focusOnBothOrSelf() {
        val my = myPresenceFlow.value
        val partner = partnerPresenceFlow.value
        val fix = _latestFix.value
        val myLat = my?.takeIf { it.hasCoordinates() }?.lat ?: fix?.lat
        val myLng = my?.takeIf { it.hasCoordinates() }?.lng ?: fix?.lng
        val pLat = partner?.takeIf { it.hasCoordinates() }?.lat
        val pLng = partner?.takeIf { it.hasCoordinates() }?.lng

        when {
            myLat != null && myLng != null && pLat != null && pLng != null -> {
                val midLat = (myLat + pLat) / 2.0
                val midLng = (myLng + pLng) / 2.0
                val dist = GeoMath.haversineMeters(myLat, myLng, pLat, pLng)
                val targetZoom = when {
                    dist < 500 -> 15.5f
                    dist < 2_500 -> 14f
                    dist < 10_000 -> 12f
                    dist < 50_000 -> 10f
                    else -> 8f
                }
                _cameraState.value = MapCameraState(midLat, midLng, targetZoom)
            }
            myLat != null && myLng != null -> _cameraState.value = MapCameraState(myLat, myLng, 15f)
            pLat != null && pLng != null -> _cameraState.value = MapCameraState(pLat, pLng, 15f)
        }
    }

    fun clearHighlightedPin() {
        _highlightedPin.value = null
    }

    fun dismissAlertBanner() {
        _activeAlertBanner.value = null
    }

    fun consumeMessages() {
        _userMessage.value = null
        _errorMessage.value = null
    }

    fun createCoupleRoom() {
        val profile = (profileState.value as? UiState.Success)?.data
        val name = profile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName
        val batt = locationTracker.readBatteryStatus()
        viewModelScope.launch {
            _actionInProgress.value = true
            repository.createCoupleRoom(
                displayName = name,
                batteryPercent = batt.percent,
                charging = batt.charging,
                initialPrivacyMode = profile?.resolvedPrivacyMode() ?: PrivacyMode.PRECISE,
                initialPowerMode = profile?.resolvedPowerMode() ?: PowerMode.BALANCED
            ).onSuccess { room ->
                _userMessage.value = "Ruang pasangan siap! Bagikan kode ${room.inviteCode} ke pasanganmu."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal membuat ruang pasangan."
            }
            _actionInProgress.value = false
        }
    }

    fun joinCoupleByCode(code: String) {
        val profile = (profileState.value as? UiState.Success)?.data
        val name = profile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName
        val batt = locationTracker.readBatteryStatus()
        viewModelScope.launch {
            _actionInProgress.value = true
            repository.joinCoupleByCode(
                rawCode = code,
                displayName = name,
                batteryPercent = batt.percent,
                charging = batt.charging,
                initialPrivacyMode = profile?.resolvedPrivacyMode() ?: PrivacyMode.PRECISE,
                initialPowerMode = profile?.resolvedPowerMode() ?: PowerMode.BALANCED
            ).onSuccess {
                _userMessage.value = "Berhasil terhubung dengan pasanganmu!"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal bergabung dengan kode tersebut."
            }
            _actionInProgress.value = false
        }
    }

    fun leaveCoupleRoom() {
        val coupleId = (profileState.value as? UiState.Success)?.data?.coupleId.orEmpty()
        viewModelScope.launch {
            _actionInProgress.value = true
            repository.leaveCoupleRoom(coupleId)
                .onSuccess {
                    _selectedTab.value = MainTab.MAP
                    _userMessage.value = "Berhasil keluar dari ruang pasangan."
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Gagal keluar dari ruang pasangan."
                }
            _actionInProgress.value = false
        }
    }

    fun updatePrivacySettings(
        privacyMode: PrivacyMode,
        privacyRadiusMeters: Long,
        durationMinutes: Int?
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val roomId = coupleRoomFlow.value?.id
        val untilMillis = if (privacyMode == PrivacyMode.PRECISE || durationMinutes == null || durationMinutes <= 0) {
            0L
        } else {
            System.currentTimeMillis() + durationMinutes * 60_000L
        }
        viewModelScope.launch {
            repository.updateUserPreferences(
                coupleId = roomId,
                privacyMode = privacyMode,
                privacyRadiusMeters = privacyRadiusMeters,
                privacyUntilMillis = untilMillis,
                privacyScheduleEnabled = profile.privacyScheduleEnabled,
                privacyScheduleMode = profile.resolvedScheduleMode(),
                privacyScheduleStartHour = profile.privacyScheduleStartHour.toInt(),
                privacyScheduleEndHour = profile.privacyScheduleEndHour.toInt(),
                powerMode = profile.resolvedPowerMode(),
                autoPowerSaverEnabled = profile.autoPowerSaverEnabled
            ).onSuccess {
                _userMessage.value = "Mode privasi diubah ke ${privacyMode.label}."
                if (privacyMode != PrivacyMode.HIDDEN) lastPublishedAtMs = 0L
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal memperbarui mode privasi."
            }
        }
    }

    fun updatePrivacySchedule(
        enabled: Boolean,
        mode: PrivacyMode,
        startHour: Int,
        endHour: Int
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val roomId = coupleRoomFlow.value?.id
        viewModelScope.launch {
            repository.updateUserPreferences(
                coupleId = roomId,
                privacyMode = profile.resolvedPrivacyMode(),
                privacyRadiusMeters = profile.privacyRadiusMeters,
                privacyUntilMillis = profile.privacyUntilMillis,
                privacyScheduleEnabled = enabled,
                privacyScheduleMode = mode,
                privacyScheduleStartHour = startHour,
                privacyScheduleEndHour = endHour,
                powerMode = profile.resolvedPowerMode(),
                autoPowerSaverEnabled = profile.autoPowerSaverEnabled
            ).onSuccess {
                _userMessage.value = if (enabled) {
                    "Jadwal privat aktif (${String.format("%02d:00–%02d:00", startHour, endHour)})."
                } else {
                    "Jadwal mode privat dinonaktifkan."
                }
                lastPublishedAtMs = 0L
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal menyimpan jadwal privat."
            }
        }
    }

    fun updatePowerSettings(powerMode: PowerMode, autoPowerSaverEnabled: Boolean) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val roomId = coupleRoomFlow.value?.id
        viewModelScope.launch {
            repository.updateUserPreferences(
                coupleId = roomId,
                privacyMode = profile.resolvedPrivacyMode(),
                privacyRadiusMeters = profile.privacyRadiusMeters,
                privacyUntilMillis = profile.privacyUntilMillis,
                privacyScheduleEnabled = profile.privacyScheduleEnabled,
                privacyScheduleMode = profile.resolvedScheduleMode(),
                privacyScheduleStartHour = profile.privacyScheduleStartHour.toInt(),
                privacyScheduleEndHour = profile.privacyScheduleEndHour.toInt(),
                powerMode = powerMode,
                autoPowerSaverEnabled = autoPowerSaverEnabled
            ).onSuccess {
                _userMessage.value = "Mode efisiensi baterai: ${powerMode.label}."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal memperbarui mode baterai."
            }
        }
    }

    fun updateSafeDistanceSettings(maxDistanceMeters: Long, enabled: Boolean) {
        val room = coupleRoomFlow.value ?: return
        viewModelScope.launch {
            repository.updateSafeDistanceSettings(room.id, maxDistanceMeters, enabled)
                .onSuccess { _userMessage.value = "Pengaturan jarak aman disimpan." }
                .onFailure { err -> _errorMessage.value = err.localizedMessage ?: "Gagal menyimpan jarak aman." }
        }
    }

    // --- SOS ACTIONS ---

    fun triggerSosEmergency() {
        val room = coupleRoomFlow.value ?: return
        val profile = (profileState.value as? UiState.Success)?.data
        val senderName = profile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName
        val fix = _latestFix.value
        val myPres = myPresenceFlow.value
        val lat = fix?.lat ?: myPres?.lat ?: _cameraState.value.centerLat
        val lng = fix?.lng ?: myPres?.lng ?: _cameraState.value.centerLng
        val batt = locationTracker.readBatteryStatus()

        viewModelScope.launch {
            val label = geocoderHelper.resolvePlaceLabel(lat, lng)
                ?: String.format(Locale.US, "%.4f, %.4f", lat, lng)
            repository.triggerSosAlert(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                lat = lat,
                lng = lng,
                batteryPercent = batt.percent,
                charging = batt.charging,
                locationLabel = label
            ).onSuccess {
                _userMessage.value = "Sinyal SOS Darurat telah dikirim ke pasanganmu!"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim sinyal SOS."
            }
        }
    }

    fun clearMySos() {
        val room = coupleRoomFlow.value ?: return
        viewModelScope.launch {
            repository.clearSosAlert(room.id)
                .onSuccess { _userMessage.value = "Status SOS dimatikan. Senang kamu sudah aman!" }
                .onFailure { err -> _errorMessage.value = err.localizedMessage ?: "Gagal menonaktifkan SOS." }
        }
    }

    // --- SAFE ZONES & SHARED MOMENTS ---

    fun addSafeZone(
        name: String,
        icon: SafeZoneIcon,
        radiusMeters: Long,
        notifyOnEnter: Boolean,
        notifyOnExit: Boolean,
        useCurrentLocation: Boolean
    ) {
        val room = coupleRoomFlow.value ?: return
        val targetLat = if (useCurrentLocation && _latestFix.value != null) _latestFix.value!!.lat else _cameraState.value.centerLat
        val targetLng = if (useCurrentLocation && _latestFix.value != null) _latestFix.value!!.lng else _cameraState.value.centerLng
        viewModelScope.launch {
            _actionInProgress.value = true
            repository.addSafeZone(
                coupleId = room.id,
                memberUids = room.memberUids,
                name = name,
                iconType = icon,
                lat = targetLat,
                lng = targetLng,
                radiusMeters = radiusMeters,
                notifyOnEnter = notifyOnEnter,
                notifyOnExit = notifyOnExit
            ).onSuccess {
                _userMessage.value = "Zona aman \"$name\" ditambahkan."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal menambahkan zona aman."
            }
            _actionInProgress.value = false
        }
    }

    fun deleteSafeZone(zoneId: String) {
        val room = coupleRoomFlow.value ?: return
        viewModelScope.launch {
            repository.deleteSafeZone(room.id, zoneId)
                .onSuccess { _userMessage.value = "Zona aman dihapus." }
                .onFailure { err -> _errorMessage.value = err.localizedMessage ?: "Gagal menghapus zona aman." }
        }
    }

    fun addSharedMoment(
        title: String,
        note: String,
        category: MomentCategory,
        useCurrentLocation: Boolean
    ) {
        val room = coupleRoomFlow.value ?: return
        val targetLat = if (useCurrentLocation && _latestFix.value != null) _latestFix.value!!.lat else _cameraState.value.centerLat
        val targetLng = if (useCurrentLocation && _latestFix.value != null) _latestFix.value!!.lng else _cameraState.value.centerLng
        viewModelScope.launch {
            _actionInProgress.value = true
            val place = geocoderHelper.resolvePlaceLabel(targetLat, targetLng)
                ?: GeoMath.findMatchingZone(targetLat, targetLng, safeZonesFlow.value)?.name
                ?: String.format(Locale.US, "%.4f, %.4f", targetLat, targetLng)
            repository.addSharedMoment(
                coupleId = room.id,
                memberUids = room.memberUids,
                title = title,
                note = note,
                category = category,
                lat = targetLat,
                lng = targetLng,
                placeLabel = place
            ).onSuccess {
                _userMessage.value = "Momen \"$title\" tersimpan di peta pasangan!"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal menyimpan momen."
            }
            _actionInProgress.value = false
        }
    }

    fun deleteSharedMoment(momentId: String) {
        val room = coupleRoomFlow.value ?: return
        viewModelScope.launch {
            repository.deleteSharedMoment(room.id, momentId)
                .onSuccess { _userMessage.value = "Momen dihapus." }
                .onFailure { err -> _errorMessage.value = err.localizedMessage ?: "Gagal menghapus momen." }
        }
    }

    // --- CHAT (TEXT, QUICK STATUS, LOCATION PIN, PHOTO, VOICE NOTE, REACTIONS) ---

    fun sendTextMessage(text: String) {
        val room = coupleRoomFlow.value ?: return
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: initialDisplayName
        viewModelScope.launch {
            repository.sendChatMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                type = ChatMessageType.TEXT,
                text = text
            ).onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim pesan."
            }
        }
    }

    fun sendQuickStatus(statusText: String) {
        val room = coupleRoomFlow.value ?: return
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: initialDisplayName
        viewModelScope.launch {
            repository.sendChatMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                type = ChatMessageType.QUICK_STATUS,
                text = statusText
            ).onSuccess {
                _userMessage.value = "Status cepat terkirim."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim status."
            }
        }
    }

    fun sendCurrentLocationPin() {
        val room = coupleRoomFlow.value ?: return
        val profile = (profileState.value as? UiState.Success)?.data
        val senderName = profile?.displayName ?: initialDisplayName
        val fix = _latestFix.value
        val myPres = myPresenceFlow.value
        val rawLat = fix?.lat ?: myPres?.lat ?: _cameraState.value.centerLat
        val rawLng = fix?.lng ?: myPres?.lng ?: _cameraState.value.centerLng

        val privacyMode = uiState.value.effectivePrivacyMode
        val (pinLat, pinLng) = if (privacyMode == PrivacyMode.APPROXIMATE) {
            GeoMath.applyApproximatePrivacy(rawLat, rawLng, profile?.privacyRadiusMeters ?: 1500L, currentUserId)
        } else {
            Pair(rawLat, rawLng)
        }
        viewModelScope.launch {
            val matchedZone = GeoMath.findMatchingZone(pinLat, pinLng, safeZonesFlow.value)
            val resolvedAddress = geocoderHelper.resolvePlaceLabel(pinLat, pinLng)
            val label = when {
                privacyMode == PrivacyMode.APPROXIMATE -> resolvedAddress?.let { "Sekitar $it" } ?: "Area Perkiraan Saya"
                matchedZone != null -> matchedZone.name
                resolvedAddress != null -> resolvedAddress
                else -> String.format(Locale.US, "Titik (%.4f, %.4f)", pinLat, pinLng)
            }
            repository.sendChatMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                type = ChatMessageType.LOCATION_PIN,
                text = "Berbagi lokasi: $label",
                lat = pinLat,
                lng = pinLng,
                locationLabel = label
            ).onSuccess {
                _userMessage.value = "Titik lokasi dikirim ke chat."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim titik lokasi."
            }
        }
    }

    fun sendPhotoFromPicker(uri: Uri) {
        val room = coupleRoomFlow.value ?: return
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: initialDisplayName
        viewModelScope.launch {
            _actionInProgress.value = true
            val encoded = ChatPhotoCompressor.compressUriToBase64(appContext, uri)
            if (encoded == null) {
                _errorMessage.value = "Gagal memproses foto. Coba pilih foto lain."
                _actionInProgress.value = false
                return@launch
            }
            repository.sendChatMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                type = ChatMessageType.PHOTO,
                text = "Mengirim foto momen",
                mediaBase64 = encoded
            ).onSuccess {
                _userMessage.value = "Foto terkirim!"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim foto."
            }
            _actionInProgress.value = false
        }
    }

    fun sendVoiceNote(base64Audio: String, durationSec: Long) {
        val room = coupleRoomFlow.value ?: return
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: initialDisplayName
        viewModelScope.launch {
            repository.sendChatMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                senderName = senderName,
                type = ChatMessageType.VOICE_NOTE,
                text = "Pesan suara (${durationSec} dtk)",
                mediaBase64 = base64Audio,
                audioDurationSec = durationSec
            ).onSuccess {
                _userMessage.value = "Pesan suara terkirim!"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Gagal mengirim pesan suara."
            }
        }
    }

    fun reactToMessage(messageId: String, reaction: String) {
        val room = coupleRoomFlow.value ?: return
        viewModelScope.launch {
            repository.reactToMessage(room.id, messageId, reaction)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Gagal menambahkan reaksi."
                }
        }
    }

    // --- WEBRTC VIDEO / VOICE CALL ACTIONS ---

    fun startCall(callType: CallType) {
        val room = coupleRoomFlow.value ?: return
        val myName = (profileState.value as? UiState.Success)?.data?.displayName
            ?.ifBlank { initialDisplayName } ?: initialDisplayName
        val partnerName = partnerPresenceFlow.value?.displayName?.ifBlank { "Pasangan" } ?: "Pasangan"
        callController.startOutgoingCall(
            room = room,
            myDisplayName = myName,
            partnerName = partnerName,
            callType = callType
        )
    }

    fun acceptIncomingCall() {
        val incoming = callState.value.incomingCall ?: return
        val partnerName = partnerPresenceFlow.value?.displayName?.ifBlank { "Pasangan" } ?: "Pasangan"
        callController.acceptIncomingCall(incoming, partnerName)
    }

    fun declineIncomingCall() {
        val incoming = callState.value.incomingCall ?: return
        callController.declineIncomingCall(incoming)
    }

    fun setCallAutoEndTimer(minutes: Int?) {
        callAutoEndJob?.cancel()
        callAutoEndJob = null
        if (minutes == null || minutes <= 0) {
            _callAutoEndRemainingSec.value = null
            return
        }
        val totalSeconds = minutes * 60L
        _callAutoEndRemainingSec.value = totalSeconds
        callAutoEndJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 0L) {
                kotlinx.coroutines.delay(1000L)
                if (!callState.value.isInCall) {
                    _callAutoEndRemainingSec.value = null
                    return@launch
                }
                remaining -= 1L
                _callAutoEndRemainingSec.value = remaining
            }
            _callAutoEndRemainingSec.value = null
            callController.endCurrentCall()
            _userMessage.value = "Panggilan diakhiri otomatis sesuai timer."
        }
    }

    fun endCurrentCall() {
        callAutoEndJob?.cancel()
        callAutoEndJob = null
        _callAutoEndRemainingSec.value = null
        callController.endCurrentCall()
    }

    fun toggleCallMic() {
        callController.toggleMic()
    }

    fun toggleCallCamera() {
        callController.toggleCamera()
    }

    fun switchCallCamera() {
        callController.switchCamera()
    }

    fun toggleCallSpeaker() {
        callController.toggleSpeaker()
    }

    // --- COUPLE MINI-GAMES ACTIONS ---

    fun selectGameMode(mode: CoupleGameMode) {
        gameController.selectGame(mode)
    }

    fun selectQuizCategory(category: QuizCategory?) {
        gameController.selectQuizCategory(category)
    }

    fun startNewQuizRound() {
        val room = coupleRoomFlow.value ?: return
        gameController.startNewQuizRound(
            coupleId = room.id,
            memberUids = room.memberUids
        )
    }

    fun submitQuizChoice(choice: String) {
        val room = coupleRoomFlow.value ?: return
        gameController.submitQuizChoice(room.id, choice)
    }

    fun startNewDrawRound() {
        val room = coupleRoomFlow.value ?: return
        val myName = myPresenceFlow.value?.displayName
            ?: (profileState.value as? UiState.Success)?.data?.displayName
            ?: initialDisplayName
        gameController.startNewDrawRound(
            coupleId = room.id,
            memberUids = room.memberUids,
            drawerName = myName
        )
    }

    fun swapCurrentDrawWord() {
        val room = coupleRoomFlow.value ?: return
        gameController.swapCurrentDrawWord(room.id)
    }

    fun updateDrawStrokes(strokes: List<DrawStroke>, immediate: Boolean) {
        val room = coupleRoomFlow.value ?: return
        gameController.updateLocalStrokesAndSync(room.id, strokes, immediate)
    }

    fun undoDrawStroke() {
        val room = coupleRoomFlow.value ?: return
        gameController.undoLastStroke(room.id)
    }

    fun clearDrawCanvas() {
        val room = coupleRoomFlow.value ?: return
        gameController.clearCanvas(room.id)
    }

    fun submitDrawGuess(guess: String) {
        val room = coupleRoomFlow.value ?: return
        gameController.submitDrawGuess(room.id, guess)
    }

    // --- COUPLE HUB (PET, POLAROID, WHEEL, DAILY, SPECIAL DATES, BUCKET LIST) ---

    private fun currentActorName(): String =
        myPresenceFlow.value?.displayName
            ?: (profileState.value as? UiState.Success)?.data?.displayName
            ?: initialDisplayName

    fun selectHubSection(section: CoupleHubSection) {
        hubController.selectSection(section)
    }

    fun adoptCouplePet(name: String, species: PetSpecies) {
        val room = coupleRoomFlow.value ?: return
        hubController.adoptPet(room.id, room.memberUids, currentActorName(), name, species)
    }

    fun interactWithCouplePet(action: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.interactWithPet(room.id, room.memberUids, currentActorName(), action)
    }

    fun buyOrEquipPetBed(bed: com.example.hub.PetBedType) {
        val room = coupleRoomFlow.value ?: return
        hubController.buyOrEquipPetBed(room.id, room.memberUids, currentActorName(), bed)
    }

    fun completePetWalk(result: com.example.hub.PetWalkResult) {
        val room = coupleRoomFlow.value ?: return
        hubController.completePetWalk(room.id, room.memberUids, currentActorName(), result)
    }

    fun completePetBath(result: com.example.hub.PetBathResult) {
        val room = coupleRoomFlow.value ?: return
        hubController.completePetBath(room.id, room.memberUids, currentActorName(), result)
    }

    fun addPolaroidMemory(title: String, story: String, dateLabel: String, moodTag: String?, photoUri: Uri?) {
        val room = coupleRoomFlow.value ?: return
        hubController.addPolaroidMemory(room.id, room.memberUids, title, story, dateLabel, moodTag, photoUri)
    }

    fun deletePolaroidMemory(polaroidId: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.deletePolaroid(room.id, polaroidId)
    }

    fun selectWheelCategory(category: WheelCategory) {
        hubController.selectWheelCategory(category)
    }

    fun addWheelOption(option: String) {
        hubController.addWheelOption(option)
    }

    fun removeWheelOption(index: Int) {
        hubController.removeWheelOption(index)
    }

    fun recordWheelSpin(winner: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.recordWheelSpin(room.id, room.memberUids, currentActorName(), winner)
    }

    fun submitTodayDailyAnswer(answer: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.submitTodayDailyAnswer(room.id, room.memberUids, answer)
    }

    fun addSpecialDate(
        title: String,
        type: SpecialDateType,
        dateKey: String,
        recurringYearly: Boolean,
        primaryAnniversary: Boolean,
        note: String?
    ) {
        val room = coupleRoomFlow.value ?: return
        hubController.addSpecialDate(room.id, room.memberUids, title, type, dateKey, recurringYearly, primaryAnniversary, note)
    }

    fun deleteSpecialDate(eventId: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.deleteSpecialDate(room.id, eventId)
    }

    fun selectBucketFilter(category: BucketCategory?) {
        hubController.selectBucketCategoryFilter(category)
    }

    fun addBucketItem(title: String, category: BucketCategory, note: String?) {
        val room = coupleRoomFlow.value ?: return
        hubController.addBucketItem(room.id, room.memberUids, title, category, note)
    }

    fun toggleBucketItem(item: BucketListItem) {
        val room = coupleRoomFlow.value ?: return
        hubController.toggleBucketItem(room.id, item)
    }

    fun deleteBucketItem(itemId: String) {
        val room = coupleRoomFlow.value ?: return
        hubController.deleteBucketItem(room.id, itemId)
    }

    fun stopTrackingBeforeSignOut() {
        callAutoEndJob?.cancel()
        callAutoEndJob = null
        _callAutoEndRemainingSec.value = null
        locationCollectionJob?.cancel()
        locationCollectionJob = null
        callController.shutdown()
        gameController.shutdown()
        hubController.shutdown()
    }

    override fun onCleared() {
        super.onCleared()
        callController.shutdown()
        gameController.shutdown()
        hubController.shutdown()
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun buildRecentDateKeys(days: Int): List<String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        return (0 until days).map { offset ->
            val copy = cal.clone() as Calendar
            copy.add(Calendar.DAY_OF_YEAR, -offset)
            sdf.format(copy.time)
        }
    }

    private data class CoreBundle(
        val profileState: UiState<UserProfile?>,
        val coupleRoom: CoupleRoom?,
        val myPresence: MemberPresence?,
        val partnerPresence: MemberPresence?,
        val safeZones: List<SafeZone>
    )

    private data class SecondaryBundle(
        val history: List<LocationHistoryPoint>,
        val messages: List<ChatMessage>,
        val moments: List<SharedMoment>,
        val selectedTab: MainTab,
        val selectedDateKey: String
    )

    private data class DeviceBundle(
        val cameraState: MapCameraState,
        val highlightedPin: HighlightedPin?,
        val hasLocationPermission: Boolean,
        val latestFix: DeviceTelemetryFix?,
        val batteryPercent: Int,
        val charging: Boolean,
        val historyFilter: HistoryOwnerFilter
    )

    private data class StatusBundle(
        val alertBanner: SafeAlertBanner?,
        val actionInProgress: Boolean,
        val userMessage: String?,
        val errorMessage: String?
    )

    private data class QuadBundle(
        val myPresence: MemberPresence?,
        val partnerPresence: MemberPresence?,
        val coupleRoom: CoupleRoom?,
        val safeZones: List<SafeZone>
    )

    companion object {
        private const val TAG = "DekatViewModel"
    }
}
