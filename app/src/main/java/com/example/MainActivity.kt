package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutFromGoogle
import com.example.data.CallType
import com.example.data.DekatRepository
import com.example.data.PrivacyMode
import com.example.dev.DekatDevPreviewShell
import com.example.hub.CoupleHubRepository
import com.example.location.BatteryAwareLocationTracker
import com.example.location.ReverseGeocoderHelper
import com.example.location.SafeDistanceAlertManager
import com.example.ui.screens.ActiveVideoCallOverlay
import com.example.ui.screens.AddMomentDialog
import com.example.ui.screens.AddSafeZoneDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatTabScreen
import com.example.ui.screens.CouplePairingScreen
import com.example.ui.screens.GamesTabScreen
import com.example.ui.screens.HistoryTabScreen
import com.example.ui.screens.IncomingCallBanner
import com.example.ui.screens.MapTabScreen
import com.example.ui.screens.MinimizedCallPipOverlay
import com.example.ui.screens.PrivacyAndSafetyTabScreen
import com.example.ui.theme.DekatTheme
import com.example.viewmodel.DekatViewModel
import com.example.viewmodel.MainTab
import com.example.notifications.DekatMessagingService
import com.example.notifications.DekatSyncService
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var isCallActiveForPip: Boolean = false
    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DekatTheme {
                DekatAppRoot(
                    isInSystemPipMode = isInPipMode,
                    onCallActiveChanged = { active -> isCallActiveForPip = active }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isCallActiveForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(9, 16))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }
}

@Composable
private fun DekatAppRoot(
    isInSystemPipMode: Boolean = false,
    onCallActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    // Dev bypass aktif default sesuai permintaan develop; nol akses Firestore sampai Login Google
    var devBypassEnabled by remember { mutableStateOf(true) }

    if (FirebaseApp.getApps(context).isEmpty()) {
        if (devBypassEnabled) {
            DekatDevPreviewShell(onSwitchToRealLogin = { devBypassEnabled = false })
        } else {
            AuthScreen(
                onAuthSuccess = {},
                onEnterDevMode = { devBypassEnabled = true }
            )
        }
        return
    }
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        onCallActiveChanged(false)
        if (devBypassEnabled) {
            DekatDevPreviewShell(onSwitchToRealLogin = { devBypassEnabled = false })
        } else {
            AuthScreen(
                onAuthSuccess = { devBypassEnabled = false },
                onEnterDevMode = { devBypassEnabled = true }
            )
        }
    } else {
        key(user.uid) {
            DekatAuthenticatedShell(
                user = user,
                isInSystemPipMode = isInSystemPipMode,
                onCallActiveChanged = onCallActiveChanged
            )
        }
    }
}

@Composable
private fun DekatAuthenticatedShell(
    user: FirebaseUser,
    isInSystemPipMode: Boolean,
    onCallActiveChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: DekatViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = DekatRepository(db)
                val hubRepo = CoupleHubRepository(db)
                val tracker = BatteryAwareLocationTracker(app)
                val geocoder = ReverseGeocoderHelper(app)
                val alertManager = SafeDistanceAlertManager(app)
                DekatViewModel(
                    appContext = app,
                    repository = repo,
                    hubRepository = hubRepo,
                    locationTracker = tracker,
                    geocoderHelper = geocoder,
                    alertManager = alertManager,
                    currentUserId = user.uid,
                    initialDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Aku",
                    initialEmail = user.email
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val hubState by viewModel.hubState.collectAsStateWithLifecycle()
    val callAutoEndRemainingSec by viewModel.callAutoEndRemainingSec.collectAsStateWithLifecycle()
    var isCallMinimized by remember(callState.isInCall) { mutableStateOf(false) }

    LaunchedEffect(callState.isInCall) {
        onCallActiveChanged(callState.isInCall)
    }

    LaunchedEffect(user.uid) {
        DekatSyncService.start(context)
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (!token.isNullOrBlank()) {
                DekatMessagingService.persistFcmToken(context, token)
            }
        }
    }
    var showAddZoneDialog by remember { mutableStateOf(false) }
    var showAddMomentDialog by remember { mutableStateOf(false) }
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraNeeded = results.containsKey(Manifest.permission.CAMERA)
        val camGranted = !cameraNeeded || results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (micGranted && camGranted) {
            pendingCallAction?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin kamera dan mikrofon diperlukan untuk melakukan panggilan.")
            }
        }
        pendingCallAction = null
    }

    fun runWithCallPermissions(needsCamera: Boolean, action: () -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (needsCamera && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            action()
        } else {
            pendingCallAction = action
            callPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locationGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(locationGranted)
    }

    fun requestTrackingPermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    val performSignOut: () -> Unit = {
        signOutFromGoogle(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = {
                DekatSyncService.stop(context)
                viewModel.stopTrackingBeforeSignOut()
            }
        )
    }

    LaunchedEffect(state.userMessage, state.errorMessage) {
        val msg = state.userMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessages()
        }
    }

    if (state.isLoadingProfile) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (!state.isPairedRoomCreated) {
        CouplePairingScreen(
            userName = state.profile?.displayName ?: user.displayName.orEmpty(),
            isBusy = state.actionInProgress,
            errorMessage = state.errorMessage,
            onCreateRoom = { viewModel.createCoupleRoom() },
            onJoinRoom = { code -> viewModel.joinCoupleByCode(code) },
            onSignOut = performSignOut
        )
        return
    }

    BackHandler(enabled = state.selectedTab != MainTab.MAP) {
        viewModel.selectTab(MainTab.MAP)
    }

    val navItems = listOf(
        NavTabSpec(MainTab.MAP, stringResource(R.string.nav_map), Icons.Rounded.Map, Icons.Outlined.Map, "nav_tab_map"),
        NavTabSpec(MainTab.HISTORY, stringResource(R.string.nav_history), Icons.Rounded.Timeline, Icons.Outlined.Timeline, "nav_tab_history"),
        NavTabSpec(MainTab.CHAT, stringResource(R.string.nav_chat), Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_tab_chat"),
        NavTabSpec(MainTab.GAMES, stringResource(R.string.nav_games), Icons.Rounded.SportsEsports, Icons.Outlined.SportsEsports, "nav_tab_games"),
        NavTabSpec(MainTab.PRIVACY, stringResource(R.string.nav_privacy), Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_privacy")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        navItems.forEach { item ->
                            val selected = state.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        navItems.forEach { item ->
                            val selected = state.selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (state.selectedTab) {
                        MainTab.MAP -> MapTabScreen(
                            state = state,
                            onCameraChange = viewModel::updateCamera,
                            onZoomIn = { viewModel.zoomBy(1f) },
                            onZoomOut = { viewModel.zoomBy(-1f) },
                            onFocusCouple = viewModel::focusOnBothOrSelf,
                            onFocusLocation = { lat, lng, label ->
                                viewModel.focusOnLocation(lat, lng, label, 16.0f)
                            },
                            onRequestLocationPermission = ::requestTrackingPermissions,
                            onQuickCyclePrivacy = {
                                val current = state.profile?.resolvedPrivacyMode() ?: PrivacyMode.PRECISE
                                val next = when (current) {
                                    PrivacyMode.PRECISE -> PrivacyMode.APPROXIMATE
                                    PrivacyMode.APPROXIMATE -> PrivacyMode.HIDDEN
                                    PrivacyMode.HIDDEN -> PrivacyMode.PRECISE
                                }
                                viewModel.updatePrivacySettings(
                                    privacyMode = next,
                                    privacyRadiusMeters = state.profile?.privacyRadiusMeters ?: 1500L,
                                    durationMinutes = null
                                )
                            },
                            onOpenQuickChat = { viewModel.selectTab(MainTab.CHAT) },
                            onOpenAddZone = { showAddZoneDialog = true },
                            onOpenAddMoment = { showAddMomentDialog = true },
                            onTriggerSos = viewModel::triggerSosEmergency,
                            onClearMySos = viewModel::clearMySos,
                            onDismissAlert = viewModel::dismissAlertBanner,
                            onClearPin = viewModel::clearHighlightedPin,
                            onCodeCopied = {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Kode undangan disalin ke clipboard.")
                                }
                            }
                        )

                        MainTab.HISTORY -> HistoryTabScreen(
                            state = state,
                            currentUserId = user.uid,
                            onSelectDate = viewModel::selectHistoryDate,
                            onSelectFilter = viewModel::selectHistoryFilter,
                            onInspectPointOnMap = { pt ->
                                viewModel.focusOnLocation(
                                    lat = pt.lat,
                                    lng = pt.lng,
                                    label = pt.placeLabel?.ifBlank { "Titik Histori" } ?: "Titik Histori",
                                    zoom = 15.8f
                                )
                            },
                            onOpenAddMoment = { showAddMomentDialog = true },
                            onFocusMomentOnMap = { moment ->
                                viewModel.focusOnLocation(
                                    lat = moment.lat,
                                    lng = moment.lng,
                                    label = "★ ${moment.title}",
                                    zoom = 16.0f
                                )
                            },
                            onDeleteMoment = viewModel::deleteSharedMoment
                        )

                        MainTab.CHAT -> ChatTabScreen(
                            state = state,
                            currentUserId = user.uid,
                            onSendText = viewModel::sendTextMessage,
                            onSendQuickStatus = viewModel::sendQuickStatus,
                            onSendLocationPin = viewModel::sendCurrentLocationPin,
                            onSendPhoto = viewModel::sendPhotoFromPicker,
                            onSendVoiceNote = viewModel::sendVoiceNote,
                            onReactToMessage = viewModel::reactToMessage,
                            onOpenPinnedLocation = { lat, lng, label ->
                                viewModel.focusOnLocation(lat, lng, label, 15.8f)
                            },
                            onStartVoiceCall = {
                                runWithCallPermissions(needsCamera = false) {
                                    viewModel.startCall(CallType.VOICE)
                                }
                            },
                            onStartVideoCall = {
                                runWithCallPermissions(needsCamera = true) {
                                    viewModel.startCall(CallType.VIDEO)
                                }
                            }
                        )

                        MainTab.GAMES -> GamesTabScreen(
                            dashboardState = state,
                            gameState = gameState,
                            hubState = hubState,
                            currentUserId = user.uid,
                            onSelectHubSection = viewModel::selectHubSection,
                            onAdoptPet = viewModel::adoptCouplePet,
                            onInteractPet = viewModel::interactWithCouplePet,
                            onBuyOrEquipPetBed = viewModel::buyOrEquipPetBed,
                            onCompletePetWalk = viewModel::completePetWalk,
                            onCompletePetBath = viewModel::completePetBath,
                            onAddPolaroid = viewModel::addPolaroidMemory,
                            onDeletePolaroid = viewModel::deletePolaroidMemory,
                            onSelectWheelCategory = viewModel::selectWheelCategory,
                            onAddWheelOption = viewModel::addWheelOption,
                            onRemoveWheelOption = viewModel::removeWheelOption,
                            onWheelSpinCompleted = viewModel::recordWheelSpin,
                            onSubmitDailyAnswer = viewModel::submitTodayDailyAnswer,
                            onAddSpecialDate = viewModel::addSpecialDate,
                            onDeleteSpecialDate = viewModel::deleteSpecialDate,
                            onSelectBucketFilter = viewModel::selectBucketFilter,
                            onAddBucketItem = viewModel::addBucketItem,
                            onToggleBucketItem = viewModel::toggleBucketItem,
                            onDeleteBucketItem = viewModel::deleteBucketItem,
                            onSelectQuizCategory = viewModel::selectQuizCategory,
                            onStartNewQuizRound = viewModel::startNewQuizRound,
                            onSubmitQuizChoice = viewModel::submitQuizChoice,
                            onStartNewDrawRound = viewModel::startNewDrawRound,
                            onSwapDrawWord = viewModel::swapCurrentDrawWord,
                            onUpdateDrawStrokes = viewModel::updateDrawStrokes,
                            onUndoDrawStroke = viewModel::undoDrawStroke,
                            onClearDrawCanvas = viewModel::clearDrawCanvas,
                            onSubmitDrawGuess = viewModel::submitDrawGuess
                        )

                        MainTab.PRIVACY -> PrivacyAndSafetyTabScreen(
                            state = state,
                            onUpdatePrivacy = viewModel::updatePrivacySettings,
                            onUpdatePrivacySchedule = viewModel::updatePrivacySchedule,
                            onUpdatePowerMode = viewModel::updatePowerSettings,
                            onUpdateSafeDistance = viewModel::updateSafeDistanceSettings,
                            onOpenAddZoneDialog = { showAddZoneDialog = true },
                            onFocusZone = { zone ->
                                viewModel.focusOnLocation(zone.lat, zone.lng, zone.name, 15.5f)
                            },
                            onDeleteZone = viewModel::deleteSafeZone,
                            onCodeCopied = {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Kode undangan disalin ke clipboard.")
                                }
                            },
                            onLeaveCoupleRoom = viewModel::leaveCoupleRoom,
                            onSignOut = performSignOut
                        )
                    }
                }
            }
        }

        // Floating Incoming Call Banner over any active tab
        val incoming = callState.incomingCall
        if (incoming != null && !callState.isInCall) {
            IncomingCallBanner(
                session = incoming,
                onAccept = {
                    runWithCallPermissions(needsCamera = incoming.resolvedType() == CallType.VIDEO) {
                        viewModel.acceptIncomingCall()
                    }
                },
                onDecline = viewModel::declineIncomingCall,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Full-Screen or Minimized Active Video/Voice Call Overlay
        if (callState.isInCall) {
            if (isCallMinimized && !isInSystemPipMode) {
                MinimizedCallPipOverlay(
                    callState = callState,
                    onExpand = { isCallMinimized = false },
                    onEndCall = viewModel::endCurrentCall,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            } else {
                BackHandler(enabled = !isInSystemPipMode) {
                    isCallMinimized = true
                }
                ActiveVideoCallOverlay(
                    callState = callState,
                    autoEndRemainingSec = callAutoEndRemainingSec,
                    isInSystemPipMode = isInSystemPipMode,
                    onSetAutoEndTimer = viewModel::setCallAutoEndTimer,
                    onMinimize = { isCallMinimized = true },
                    onToggleMic = viewModel::toggleCallMic,
                    onToggleCamera = viewModel::toggleCallCamera,
                    onSwitchCamera = viewModel::switchCallCamera,
                    onToggleSpeaker = viewModel::toggleCallSpeaker,
                    onEndCall = viewModel::endCurrentCall
                )
            }
        }
    }

    if (showAddZoneDialog) {
        AddSafeZoneDialog(
            hasCurrentFix = state.latestFix != null,
            onDismiss = { showAddZoneDialog = false },
            onConfirm = { name, icon, radius, enter, exit, useCurrent ->
                showAddZoneDialog = false
                viewModel.addSafeZone(name, icon, radius, enter, exit, useCurrent)
            }
        )
    }

    if (showAddMomentDialog) {
        AddMomentDialog(
            hasCurrentFix = state.latestFix != null,
            onDismiss = { showAddMomentDialog = false },
            onConfirm = { title, note, category, useCurrent ->
                showAddMomentDialog = false
                viewModel.addSharedMoment(title, note, category, useCurrent)
            }
        )
    }
}

private data class NavTabSpec(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)
