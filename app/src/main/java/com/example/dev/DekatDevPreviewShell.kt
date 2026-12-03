package com.example.dev

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ChatMessageType
import com.example.data.CoupleQuizRound
import com.example.data.CoupleRoom
import com.example.data.DrawGuessRound
import com.example.data.DrawGuessStatus
import com.example.data.LocationHistoryPoint
import com.example.data.MemberPresence
import com.example.data.MomentCategory
import com.example.data.PowerMode
import com.example.data.PrivacyMode
import com.example.data.QuizRoundStatus
import com.example.data.SafeZone
import com.example.data.SafeZoneIcon
import com.example.data.SharedMoment
import com.example.data.UserProfile
import com.example.game.CoupleGameCatalog
import com.example.game.CoupleGamesUiState
import com.example.hub.BucketCategory
import com.example.hub.BucketListItem
import com.example.hub.CoupleHubCatalog
import com.example.hub.CoupleHubUiState
import com.example.hub.CouplePetState
import com.example.hub.DailyQuestionEntry
import com.example.hub.PetBedType
import com.example.hub.PetSpecies
import com.example.hub.PolaroidMemory
import com.example.hub.SpecialDateEvent
import com.example.hub.SpecialDateType
import com.example.hub.WheelSpinRecord
import com.example.media.ChatPhotoCompressor
import com.example.ui.map.HighlightedPin
import com.example.ui.map.MapCameraState
import com.example.ui.screens.AddMomentDialog
import com.example.ui.screens.AddSafeZoneDialog
import com.example.ui.screens.ChatTabScreen
import com.example.ui.screens.GamesTabScreen
import com.example.ui.screens.HistoryTabScreen
import com.example.ui.screens.MapTabScreen
import com.example.ui.screens.PrivacyAndSafetyTabScreen
import com.example.viewmodel.DekatDashboardUiState
import com.example.viewmodel.MainTab
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val DEV_MY_UID = "dev_local_me"
private const val DEV_PARTNER_UID = "dev_local_partner"
private const val DEV_COUPLE_ID = "dev_local_couple"

@Composable
fun DekatDevPreviewShell(
    onSwitchToRealLogin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val dateKeys = remember { buildDevDateKeys(7) }
    val todayKey = dateKeys.first()

    var dashboardState by remember {
        mutableStateOf(createInitialDevDashboardState(todayKey, dateKeys))
    }
    var gameState by remember {
        mutableStateOf(CoupleGamesUiState())
    }
    var hubState by remember {
        mutableStateOf(createInitialDevHubState(todayKey))
    }
    var showAddZoneDialog by remember { mutableStateOf(false) }
    var showAddMomentDialog by remember { mutableStateOf(false) }

    // Countdown timer for Tebak Gambar Live in local Dev Mode
    val activeDraw = gameState.activeDrawRound
    LaunchedEffect(activeDraw?.id, activeDraw?.status, activeDraw?.roundEndsAtMillis) {
        if (activeDraw == null || activeDraw.resolvedStatus() != DrawGuessStatus.DRAWING) {
            gameState = gameState.copy(drawRemainingSeconds = 0)
            return@LaunchedEffect
        }
        while (true) {
            val remMs = activeDraw.roundEndsAtMillis - System.currentTimeMillis()
            val sec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            gameState = gameState.copy(drawRemainingSeconds = sec)
            if (remMs <= 0L) {
                val updated = gameState.drawRounds.map { r ->
                    if (r.id == activeDraw.id) r.copy(status = DrawGuessStatus.TIMEOUT.name) else r
                }
                gameState = gameState.copy(drawRounds = updated)
                break
            }
            delay(500L)
        }
    }

    fun showToast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BackHandler(enabled = dashboardState.selectedTab != MainTab.MAP) {
        dashboardState = dashboardState.copy(selectedTab = MainTab.MAP)
    }

    val navItems = listOf(
        DevNavTabSpec(MainTab.MAP, stringResource(R.string.nav_map), Icons.Rounded.Map, Icons.Outlined.Map, "nav_tab_map"),
        DevNavTabSpec(MainTab.HISTORY, stringResource(R.string.nav_history), Icons.Rounded.Timeline, Icons.Outlined.Timeline, "nav_tab_history"),
        DevNavTabSpec(MainTab.CHAT, stringResource(R.string.nav_chat), Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_tab_chat"),
        DevNavTabSpec(MainTab.GAMES, stringResource(R.string.nav_games), Icons.Rounded.SportsEsports, Icons.Outlined.SportsEsports, "nav_tab_games"),
        DevNavTabSpec(MainTab.PRIVACY, stringResource(R.string.nav_privacy), Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_privacy")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Mode Dev (Bypass Login • Lokal)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        TextButton(
                            onClick = onSwitchToRealLogin,
                            modifier = Modifier.testTag("dev_switch_to_login_button")
                        ) {
                            Text(
                                text = "Login Google",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        navItems.forEach { item ->
                            val selected = dashboardState.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { dashboardState = dashboardState.copy(selectedTab = item.tab) },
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
                            val selected = dashboardState.selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { dashboardState = dashboardState.copy(selectedTab = item.tab) },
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
                    when (dashboardState.selectedTab) {
                        MainTab.MAP -> MapTabScreen(
                            state = dashboardState,
                            onCameraChange = { cam ->
                                dashboardState = dashboardState.copy(cameraState = cam)
                            },
                            onZoomIn = {
                                val c = dashboardState.cameraState
                                dashboardState = dashboardState.copy(
                                    cameraState = c.copy(zoom = (c.zoom + 1f).coerceIn(4f, 18f))
                                )
                            },
                            onZoomOut = {
                                val c = dashboardState.cameraState
                                dashboardState = dashboardState.copy(
                                    cameraState = c.copy(zoom = (c.zoom - 1f).coerceIn(4f, 18f))
                                )
                            },
                            onFocusCouple = {
                                dashboardState = dashboardState.copy(
                                    cameraState = MapCameraState(-6.2116, 106.8473, 14.5f),
                                    highlightedPin = null
                                )
                            },
                            onFocusLocation = { lat, lng, label ->
                                dashboardState = dashboardState.copy(
                                    selectedTab = MainTab.MAP,
                                    cameraState = MapCameraState(lat, lng, 16.0f),
                                    highlightedPin = HighlightedPin(lat, lng, label)
                                )
                            },
                            onRequestLocationPermission = {
                                showToast("Izin lokasi aktif (Mode Dev lokal).")
                            },
                            onQuickCyclePrivacy = {
                                val cur = dashboardState.profile?.resolvedPrivacyMode() ?: PrivacyMode.PRECISE
                                val next = when (cur) {
                                    PrivacyMode.PRECISE -> PrivacyMode.APPROXIMATE
                                    PrivacyMode.APPROXIMATE -> PrivacyMode.HIDDEN
                                    PrivacyMode.HIDDEN -> PrivacyMode.PRECISE
                                }
                                dashboardState = dashboardState.copy(
                                    profile = dashboardState.profile?.copy(privacyMode = next.name),
                                    myPresence = dashboardState.myPresence?.copy(privacyMode = next.name)
                                )
                                showToast("Mode privasi diubah ke ${next.label}.")
                            },
                            onOpenQuickChat = {
                                dashboardState = dashboardState.copy(selectedTab = MainTab.CHAT)
                            },
                            onOpenAddZone = { showAddZoneDialog = true },
                            onOpenAddMoment = { showAddMomentDialog = true },
                            onTriggerSos = {
                                dashboardState = dashboardState.copy(
                                    myPresence = dashboardState.myPresence?.copy(
                                        sosActive = true,
                                        sosTriggeredAtMillis = System.currentTimeMillis()
                                    )
                                )
                                showToast("Simulasi SOS darurat aktif (Mode Dev).")
                            },
                            onClearMySos = {
                                dashboardState = dashboardState.copy(
                                    myPresence = dashboardState.myPresence?.copy(sosActive = false)
                                )
                                showToast("Status SOS dimatikan.")
                            },
                            onDismissAlert = {
                                dashboardState = dashboardState.copy(activeAlertBanner = null)
                            },
                            onClearPin = {
                                dashboardState = dashboardState.copy(highlightedPin = null)
                            },
                            onCodeCopied = { showToast("Kode ruang dev disalin.") }
                        )

                        MainTab.HISTORY -> HistoryTabScreen(
                            state = dashboardState,
                            currentUserId = DEV_MY_UID,
                            onSelectDate = { d ->
                                dashboardState = dashboardState.copy(selectedDateKey = d)
                            },
                            onSelectFilter = { f ->
                                dashboardState = dashboardState.copy(historyFilter = f)
                            },
                            onInspectPointOnMap = { pt ->
                                dashboardState = dashboardState.copy(
                                    selectedTab = MainTab.MAP,
                                    cameraState = MapCameraState(pt.lat, pt.lng, 15.8f),
                                    highlightedPin = HighlightedPin(pt.lat, pt.lng, pt.placeLabel ?: "Titik Histori")
                                )
                            },
                            onOpenAddMoment = { showAddMomentDialog = true },
                            onFocusMomentOnMap = { moment ->
                                dashboardState = dashboardState.copy(
                                    selectedTab = MainTab.MAP,
                                    cameraState = MapCameraState(moment.lat, moment.lng, 16.0f),
                                    highlightedPin = HighlightedPin(moment.lat, moment.lng, "★ ${moment.title}")
                                )
                            },
                            onDeleteMoment = { momentId ->
                                dashboardState = dashboardState.copy(
                                    sharedMoments = dashboardState.sharedMoments.filterNot { it.id == momentId }
                                )
                                showToast("Momen dihapus (lokal).")
                            }
                        )

                        MainTab.CHAT -> ChatTabScreen(
                            state = dashboardState,
                            currentUserId = DEV_MY_UID,
                            onSendText = { text ->
                                val msg = ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    senderId = DEV_MY_UID,
                                    senderName = "Kamu (Dev)",
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    messageType = ChatMessageType.TEXT.name,
                                    text = text,
                                    createdAt = Timestamp.now()
                                )
                                dashboardState = dashboardState.copy(messages = dashboardState.messages + msg)
                            },
                            onSendQuickStatus = { status ->
                                val msg = ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    senderId = DEV_MY_UID,
                                    senderName = "Kamu (Dev)",
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    messageType = ChatMessageType.QUICK_STATUS.name,
                                    text = status,
                                    createdAt = Timestamp.now()
                                )
                                dashboardState = dashboardState.copy(messages = dashboardState.messages + msg)
                            },
                            onSendLocationPin = {
                                val msg = ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    senderId = DEV_MY_UID,
                                    senderName = "Kamu (Dev)",
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    messageType = ChatMessageType.LOCATION_PIN.name,
                                    text = "Lagi di sekitar Senopati, Jakarta Selatan",
                                    lat = -6.2088,
                                    lng = 106.8456,
                                    locationLabel = "Senopati, Jakarta",
                                    createdAt = Timestamp.now()
                                )
                                dashboardState = dashboardState.copy(messages = dashboardState.messages + msg)
                            },
                            onSendPhoto = { _ ->
                                showToast("Kirim foto butuh Login Google agar tersinkron ke pasangan.")
                            },
                            onSendVoiceNote = { _, _ ->
                                showToast("Kirim voice note butuh Login Google agar tersinkron ke pasangan.")
                            },
                            onReactToMessage = { msgId, emoji ->
                                dashboardState = dashboardState.copy(
                                    messages = dashboardState.messages.map { m ->
                                        if (m.id == msgId) m.copy(reaction = emoji) else m
                                    }
                                )
                            },
                            onOpenPinnedLocation = { lat, lng, label ->
                                dashboardState = dashboardState.copy(
                                    selectedTab = MainTab.MAP,
                                    cameraState = MapCameraState(lat, lng, 15.8f),
                                    highlightedPin = HighlightedPin(lat, lng, label)
                                )
                            },
                            onStartVoiceCall = {
                                showToast("Masuk Google dulu untuk mulai Voice Call real-time.")
                            },
                            onStartVideoCall = {
                                showToast("Masuk Google dulu untuk mulai Video Call real-time.")
                            }
                        )

                        MainTab.GAMES -> GamesTabScreen(
                            dashboardState = dashboardState,
                            gameState = gameState,
                            hubState = hubState,
                            currentUserId = DEV_MY_UID,
                            onSelectHubSection = { sec ->
                                hubState = hubState.copy(selectedSection = sec)
                            },
                            onAdoptPet = { name, species ->
                                val safeName = name.trim().ifBlank { species.defaultName }
                                val cur = hubState.pet
                                hubState = hubState.copy(
                                    pet = (cur ?: CouplePetState(
                                        coupleId = DEV_COUPLE_ID,
                                        memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID)
                                    )).copy(
                                        name = safeName,
                                        species = species.name,
                                        lastActionText = "Kamu mengadopsi $safeName!"
                                    )
                                )
                                showToast("$safeName siap dirawat bareng!")
                            },
                            onInteractPet = { action ->
                                val pet = hubState.pet ?: return@GamesTabScreen
                                val bed = pet.resolvedEquippedBed()
                                val dh: Long
                                val dhp: Long
                                val de: Long
                                val dClean: Long
                                val dxp: Long
                                val dCoins: Long
                                val verb: String
                                when (action) {
                                    "FEED" -> { dh = 25L; dhp = 8L; de = 5L; dClean = -2L; dxp = 18L; dCoins = 12L; verb = "memberi makan" }
                                    "PET" -> { dh = -2L; dhp = 20L; de = 4L; dClean = 0L; dxp = 14L; dCoins = 10L; verb = "mengelus manja" }
                                    "PLAY" -> { dh = -12L; dhp = 26L; de = -18L; dClean = -8L; dxp = 25L; dCoins = 15L; verb = "mengajak main" }
                                    else -> {
                                        dh = -5L
                                        dhp = 6L + bed.restHappinessBonus
                                        de = 35L + bed.restEnergyBonus
                                        dClean = 0L
                                        dxp = 10L
                                        dCoins = 8L
                                        verb = if (bed != PetBedType.NONE) "menidurkan di ${bed.label}" else "menidurkan"
                                    }
                                }
                                val nextXp = pet.xp + dxp
                                val nextLvl = (nextXp / 100L) + 1L
                                hubState = hubState.copy(
                                    pet = pet.copy(
                                        hunger = (pet.hunger + dh).coerceIn(0L, 100L),
                                        happiness = (pet.happiness + dhp).coerceIn(0L, 100L),
                                        energy = (pet.energy + de).coerceIn(0L, 100L),
                                        cleanliness = (pet.cleanliness + dClean).coerceIn(0L, 100L),
                                        xp = nextXp,
                                        level = nextLvl,
                                        coins = (pet.coins + dCoins).coerceAtMost(100_000L),
                                        lastActionText = "Kamu $verb ${pet.name} (+${dCoins} Koin)"
                                    )
                                )
                                if (nextLvl > pet.level) showToast("Yeay! ${pet.name} naik ke Level $nextLvl!")
                            },
                            onBuyOrEquipPetBed = { bed ->
                                val pet = hubState.pet ?: return@GamesTabScreen
                                val owned = pet.ownsBed(bed)
                                if (!owned && pet.coins < bed.price) {
                                    showToast("Koin belum cukup! Kurang ${bed.price - pet.coins} koin lagi.")
                                } else {
                                    val nextCoins = if (owned) pet.coins else (pet.coins - bed.price).coerceAtLeast(0L)
                                    val nextOwned = (pet.ownedBeds + PetBedType.NONE.name + bed.name).distinct()
                                    hubState = hubState.copy(
                                        pet = pet.copy(
                                            coins = nextCoins,
                                            ownedBeds = nextOwned,
                                            equippedBedId = bed.name,
                                            happiness = if (owned) pet.happiness else (pet.happiness + 12L).coerceAtMost(100L),
                                            lastActionText = if (owned) {
                                                "Kamu memasang ${bed.label} untuk ${pet.name}"
                                            } else {
                                                "Kamu membelikan ${bed.label} untuk ${pet.name}!"
                                            }
                                        )
                                    )
                                    showToast(
                                        if (owned) "${bed.label} dipakai ${pet.name}!"
                                        else "Yeay! ${bed.label} berhasil dibeli & langsung dipakai ${pet.name}!"
                                    )
                                }
                            },
                            onCompletePetWalk = { result ->
                                val pet = hubState.pet ?: return@GamesTabScreen
                                val dest = result.destination
                                val ratio = (result.distanceMeters.toFloat() / dest.distanceMeters.coerceAtLeast(1)).coerceIn(0.25f, 1f)
                                val earnedCoins = ((dest.baseCoins * ratio).toLong() + result.bonusCoins).coerceAtLeast(5L)
                                val earnedXp = (dest.baseXp * ratio).toLong().coerceAtLeast(8L)
                                val nextXp = (pet.xp + earnedXp).coerceAtMost(100_000L)
                                val nextLvl = ((nextXp / 100L) + 1L).coerceIn(1L, 100L)
                                hubState = hubState.copy(
                                    pet = pet.copy(
                                        hunger = (pet.hunger - (dest.hungerCost * ratio).toLong()).coerceIn(0L, 100L),
                                        happiness = (pet.happiness + (dest.happinessGain * ratio).toLong() + result.bonusHappiness).coerceIn(0L, 100L),
                                        energy = (pet.energy - (dest.energyCost * ratio).toLong() + result.bonusEnergy).coerceIn(0L, 100L),
                                        cleanliness = (pet.cleanliness - (dest.dirtCost * ratio).toLong()).coerceIn(0L, 100L),
                                        xp = nextXp,
                                        level = nextLvl,
                                        coins = (pet.coins + earnedCoins).coerceAtMost(100_000L),
                                        totalWalks = pet.totalWalks + 1L,
                                        totalWalkMeters = pet.totalWalkMeters + result.distanceMeters.toLong(),
                                        lastWalkPlace = dest.label,
                                        lastActionText = "Kamu mengajak ${pet.name} jalan ke ${dest.label} (${result.distanceMeters}m, +${earnedCoins} Koin)"
                                    )
                                )
                                showToast("Jalan-jalan selesai! +${earnedCoins} Koin Cinta & +${earnedXp} XP")
                            },
                            onCompletePetBath = { result ->
                                val pet = hubState.pet ?: return@GamesTabScreen
                                val soap = result.soapType
                                val earnedCoins = (soap.baseCoins + result.bonusCoins).coerceAtLeast(12L)
                                val nextXp = (pet.xp + 28L).coerceAtMost(100_000L)
                                val nextLvl = ((nextXp / 100L) + 1L).coerceIn(1L, 100L)
                                hubState = hubState.copy(
                                    pet = pet.copy(
                                        hunger = (pet.hunger - 3L).coerceIn(0L, 100L),
                                        happiness = (pet.happiness + soap.happinessBonus).coerceIn(0L, 100L),
                                        energy = (pet.energy + 6L).coerceIn(0L, 100L),
                                        cleanliness = 100L,
                                        xp = nextXp,
                                        level = nextLvl,
                                        coins = (pet.coins + earnedCoins).coerceAtMost(100_000L),
                                        totalBaths = pet.totalBaths + 1L,
                                        lastActionText = "Kamu memandikan ${pet.name} pakai ${soap.label} (+${earnedCoins} Koin)"
                                    )
                                )
                                showToast("${pet.name} sekarang wangi & bersih 100%! (+${earnedCoins} Koin)")
                            },
                            onAddPolaroid = { title, story, dateLabel, mood, uri ->
                                scope.launch {
                                    val base64 = uri?.let { ChatPhotoCompressor.compressUriToBase64(context, it) }
                                    val tilt = listOf(-3.0, -1.5, 1.8, 2.6).random()
                                    val mem = PolaroidMemory(
                                        id = UUID.randomUUID().toString(),
                                        coupleId = DEV_COUPLE_ID,
                                        createdBy = DEV_MY_UID,
                                        memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                        title = title,
                                        story = story,
                                        dateLabel = dateLabel,
                                        photoBase64 = base64,
                                        moodTag = mood,
                                        rotationDeg = tilt,
                                        createdAt = Timestamp.now()
                                    )
                                    hubState = hubState.copy(polaroids = listOf(mem) + hubState.polaroids)
                                    showToast("Polaroid \"$title\" tersimpan (Mode Dev)!")
                                }
                            },
                            onDeletePolaroid = { id ->
                                hubState = hubState.copy(polaroids = hubState.polaroids.filterNot { it.id == id })
                                showToast("Polaroid dihapus.")
                            },
                            onSelectWheelCategory = { cat ->
                                hubState = hubState.copy(
                                    wheelCategory = cat,
                                    wheelOptions = CoupleHubCatalog.wheelPresets[cat].orEmpty()
                                )
                            },
                            onAddWheelOption = { opt ->
                                val cleaned = opt.trim()
                                if (cleaned.isNotEmpty() && hubState.wheelOptions.size < 10) {
                                    hubState = hubState.copy(wheelOptions = hubState.wheelOptions + cleaned)
                                }
                            },
                            onRemoveWheelOption = { idx ->
                                if (hubState.wheelOptions.size > 2 && idx in hubState.wheelOptions.indices) {
                                    hubState = hubState.copy(
                                        wheelOptions = hubState.wheelOptions.filterIndexed { i, _ -> i != idx }
                                    )
                                }
                            },
                            onWheelSpinCompleted = { winner ->
                                val rec = WheelSpinRecord(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    spunBy = DEV_MY_UID,
                                    spunByName = "Kamu (Dev)",
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    category = hubState.wheelCategory.name,
                                    options = hubState.wheelOptions,
                                    winnerOption = winner,
                                    createdAt = Timestamp.now()
                                )
                                hubState = hubState.copy(wheelSpins = listOf(rec) + hubState.wheelSpins)
                                showToast("Hasil roda putar: $winner!")
                            },
                            onSubmitDailyAnswer = { answer ->
                                val today = hubState.todayDateKey
                                val prompt = hubState.todayPrompt
                                val entry = DailyQuestionEntry(
                                    id = today,
                                    coupleId = DEV_COUPLE_ID,
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    dateKey = today,
                                    questionId = prompt.id,
                                    questionText = prompt.text,
                                    player1Uid = DEV_MY_UID,
                                    player1Answer = answer.trim(),
                                    player2Uid = DEV_PARTNER_UID,
                                    createdAt = Timestamp.now(),
                                    updatedAt = Timestamp.now()
                                )
                                hubState = hubState.copy(
                                    dailyQuestions = listOf(entry) + hubState.dailyQuestions.filterNot { it.dateKey == today }
                                )
                                showToast("Jawabanmu terkunci! Menunggu jawaban Nadia…")
                                scope.launch {
                                    delay(900L)
                                    val revealed = entry.copy(
                                        player2Answer = "Paling bersyukur karena kamu selalu bikin hariku terasa hangat dan tenang ❤️"
                                    )
                                    hubState = hubState.copy(
                                        dailyQuestions = listOf(revealed) + hubState.dailyQuestions.filterNot { it.dateKey == today }
                                    )
                                }
                            },
                            onAddSpecialDate = { title, type, dateKey, recurring, primary, note ->
                                val evt = SpecialDateEvent(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    createdBy = DEV_MY_UID,
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    title = title,
                                    eventType = type.name,
                                    dateKey = dateKey,
                                    recurringYearly = recurring,
                                    primaryAnniversary = primary,
                                    note = note,
                                    createdAt = Timestamp.now(),
                                    updatedAt = Timestamp.now()
                                )
                                hubState = hubState.copy(specialDates = listOf(evt) + hubState.specialDates)
                                showToast("Hari spesial \"$title\" ditambahkan!")
                            },
                            onDeleteSpecialDate = { id ->
                                hubState = hubState.copy(specialDates = hubState.specialDates.filterNot { it.id == id })
                                showToast("Hari spesial dihapus.")
                            },
                            onSelectBucketFilter = { cat ->
                                hubState = hubState.copy(bucketCategoryFilter = cat)
                            },
                            onAddBucketItem = { title, cat, note ->
                                val item = BucketListItem(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    createdBy = DEV_MY_UID,
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    title = title,
                                    category = cat.name,
                                    note = note,
                                    completed = false,
                                    createdAt = Timestamp.now(),
                                    updatedAt = Timestamp.now()
                                )
                                hubState = hubState.copy(bucketItems = listOf(item) + hubState.bucketItems)
                                showToast("Ditambahkan ke Bucket List!")
                            },
                            onToggleBucketItem = { item ->
                                val next = !item.completed
                                val updated = hubState.bucketItems.map { b ->
                                    if (b.id == item.id) {
                                        b.copy(
                                            completed = next,
                                            completedBy = if (next) DEV_MY_UID else null,
                                            completedDateLabel = if (next) CoupleHubCatalog.todayReadableLabel() else null
                                        )
                                    } else b
                                }.sortedBy { it.completed }
                                hubState = hubState.copy(bucketItems = updated)
                                if (next) showToast("Yeay! \"${item.title}\" berhasil tercapai!")
                            },
                            onDeleteBucketItem = { id ->
                                hubState = hubState.copy(bucketItems = hubState.bucketItems.filterNot { it.id == id })
                                showToast("Item dihapus.")
                            },
                            onSelectQuizCategory = { cat ->
                                gameState = gameState.copy(selectedQuizCategory = cat)
                            },
                            onStartNewQuizRound = {
                                val usedIds = gameState.quizRounds.map { it.questionId }.toSet()
                                val q = CoupleGameCatalog.pickNextQuizQuestion(gameState.selectedQuizCategory, usedIds)
                                val nextNum = (gameState.quizRounds.maxOfOrNull { it.roundNumber } ?: 0L) + 1L
                                val round = CoupleQuizRound(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    createdBy = DEV_MY_UID,
                                    category = q.category.name,
                                    questionId = q.id,
                                    questionText = q.question,
                                    optionA = q.optionA,
                                    optionB = q.optionB,
                                    player1Uid = DEV_MY_UID,
                                    player2Uid = DEV_PARTNER_UID,
                                    roundNumber = nextNum,
                                    status = QuizRoundStatus.PLAYING.name,
                                    createdAt = Timestamp.now(),
                                    updatedAt = Timestamp.now()
                                )
                                gameState = gameState.copy(quizRounds = listOf(round) + gameState.quizRounds)
                            },
                            onSubmitQuizChoice = { choice ->
                                val round = gameState.activeQuizRound ?: return@GamesTabScreen
                                val locked = round.copy(player1Answer = choice)
                                gameState = gameState.copy(
                                    quizRounds = gameState.quizRounds.map { if (it.id == round.id) locked else it }
                                )
                                scope.launch {
                                    delay(800L)
                                    val botChoice = if (Math.random() < 0.65) choice else if (choice == "A") "B" else "A"
                                    val revealed = locked.copy(
                                        player2Answer = botChoice,
                                        status = QuizRoundStatus.REVEALED.name
                                    )
                                    gameState = gameState.copy(
                                        quizRounds = gameState.quizRounds.map { if (it.id == round.id) revealed else it }
                                    )
                                }
                            },
                            onStartNewDrawRound = {
                                val usedWords = gameState.drawRounds.take(15).map { CoupleGameCatalog.normalizeWord(it.secretWord) }.toSet()
                                val prompt = CoupleGameCatalog.pickNextDrawPrompt(usedWords)
                                val round = DrawGuessRound(
                                    id = UUID.randomUUID().toString(),
                                    coupleId = DEV_COUPLE_ID,
                                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                                    drawerUid = DEV_MY_UID,
                                    drawerName = "Kamu (Dev)",
                                    guesserUid = DEV_PARTNER_UID,
                                    secretWord = prompt.word,
                                    hintCategory = prompt.category,
                                    strokesJson = "",
                                    guessCount = 0L,
                                    status = DrawGuessStatus.DRAWING.name,
                                    roundEndsAtMillis = System.currentTimeMillis() + 60_000L,
                                    createdAt = Timestamp.now(),
                                    updatedAt = Timestamp.now()
                                )
                                gameState = gameState.copy(
                                    drawRounds = listOf(round) + gameState.drawRounds,
                                    localDraftStrokes = emptyList()
                                )
                            },
                            onSwapDrawWord = {
                                val cur = gameState.activeDrawRound ?: return@GamesTabScreen
                                val prompt = CoupleGameCatalog.pickNextDrawPrompt(setOf(CoupleGameCatalog.normalizeWord(cur.secretWord)))
                                val swapped = cur.copy(
                                    secretWord = prompt.word,
                                    hintCategory = prompt.category,
                                    strokesJson = "",
                                    roundEndsAtMillis = System.currentTimeMillis() + 60_000L
                                )
                                gameState = gameState.copy(
                                    drawRounds = gameState.drawRounds.map { if (it.id == cur.id) swapped else it },
                                    localDraftStrokes = emptyList()
                                )
                            },
                            onUpdateDrawStrokes = { strokes, _ ->
                                gameState = gameState.copy(localDraftStrokes = strokes)
                            },
                            onUndoDrawStroke = {
                                gameState = gameState.copy(localDraftStrokes = gameState.localDraftStrokes.dropLast(1))
                            },
                            onClearDrawCanvas = {
                                gameState = gameState.copy(localDraftStrokes = emptyList())
                            },
                            onSubmitDrawGuess = { guess ->
                                val cur = gameState.activeDrawRound ?: return@GamesTabScreen
                                val ok = CoupleGameCatalog.isGuessMatch(guess, cur.secretWord)
                                val updated = cur.copy(
                                    lastGuess = guess.trim(),
                                    lastGuessBy = DEV_MY_UID,
                                    guessCount = cur.guessCount + 1L,
                                    winnerUid = if (ok) DEV_MY_UID else null,
                                    status = if (ok) DrawGuessStatus.GUESSED.name else DrawGuessStatus.DRAWING.name
                                )
                                gameState = gameState.copy(
                                    drawRounds = gameState.drawRounds.map { if (it.id == cur.id) updated else it }
                                )
                            }
                        )

                        MainTab.PRIVACY -> PrivacyAndSafetyTabScreen(
                            state = dashboardState,
                            onUpdatePrivacy = { mode, radius, durationMin ->
                                val until = if (durationMin != null && durationMin > 0) {
                                    System.currentTimeMillis() + durationMin * 60_000L
                                } else 0L
                                dashboardState = dashboardState.copy(
                                    profile = dashboardState.profile?.copy(
                                        privacyMode = mode.name,
                                        privacyRadiusMeters = radius,
                                        privacyUntilMillis = until
                                    ),
                                    myPresence = dashboardState.myPresence?.copy(
                                        privacyMode = mode.name,
                                        privacyRadiusMeters = radius,
                                        privacyUntilMillis = until
                                    )
                                )
                                showToast("Pengaturan privasi diperbarui (Mode Dev).")
                            },
                            onUpdatePrivacySchedule = { enabled, mode, startH, endH ->
                                dashboardState = dashboardState.copy(
                                    profile = dashboardState.profile?.copy(
                                        privacyScheduleEnabled = enabled,
                                        privacyScheduleMode = mode.name,
                                        privacyScheduleStartHour = startH.toLong(),
                                        privacyScheduleEndHour = endH.toLong()
                                    )
                                )
                                showToast("Jadwal privasi disimpan (Mode Dev).")
                            },
                            onUpdatePowerMode = { mode, autoSaver ->
                                dashboardState = dashboardState.copy(
                                    profile = dashboardState.profile?.copy(
                                        powerMode = mode.name,
                                        autoPowerSaverEnabled = autoSaver
                                    )
                                )
                                showToast("Mode hemat baterai diperbarui.")
                            },
                            onUpdateSafeDistance = { meters, enabled ->
                                dashboardState = dashboardState.copy(
                                    coupleRoom = dashboardState.coupleRoom?.copy(
                                        maxSafeDistanceMeters = meters,
                                        safeDistanceAlertEnabled = enabled
                                    )
                                )
                                showToast("Batas jarak aman disimpan.")
                            },
                            onOpenAddZoneDialog = { showAddZoneDialog = true },
                            onFocusZone = { zone ->
                                dashboardState = dashboardState.copy(
                                    selectedTab = MainTab.MAP,
                                    cameraState = MapCameraState(zone.lat, zone.lng, 15.5f),
                                    highlightedPin = HighlightedPin(zone.lat, zone.lng, zone.name)
                                )
                            },
                            onDeleteZone = { zoneId ->
                                dashboardState = dashboardState.copy(
                                    safeZones = dashboardState.safeZones.filterNot { it.id == zoneId }
                                )
                                showToast("Zona dihapus (lokal).")
                            },
                            onCodeCopied = { showToast("Kode ruang dev disalin.") },
                            onLeaveCoupleRoom = {
                                showToast("Gunakan Login Google untuk keluar/gabung ruang pasangan sungguhan.")
                            },
                            onSignOut = onSwitchToRealLogin
                        )
                    }
                }
            }
        }
    }

    if (showAddZoneDialog) {
        AddSafeZoneDialog(
            hasCurrentFix = true,
            onDismiss = { showAddZoneDialog = false },
            onConfirm = { name, icon, radius, enter, exit, _ ->
                showAddZoneDialog = false
                val zone = SafeZone(
                    id = UUID.randomUUID().toString(),
                    coupleId = DEV_COUPLE_ID,
                    createdBy = DEV_MY_UID,
                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                    name = name,
                    iconType = icon.name,
                    lat = dashboardState.cameraState.centerLat,
                    lng = dashboardState.cameraState.centerLng,
                    radiusMeters = radius,
                    notifyOnEnter = enter,
                    notifyOnExit = exit,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                dashboardState = dashboardState.copy(safeZones = dashboardState.safeZones + zone)
                showToast("Tempat aman \"$name\" ditambahkan (lokal).")
            }
        )
    }

    if (showAddMomentDialog) {
        AddMomentDialog(
            hasCurrentFix = true,
            onDismiss = { showAddMomentDialog = false },
            onConfirm = { title, note, category, _ ->
                showAddMomentDialog = false
                val moment = SharedMoment(
                    id = UUID.randomUUID().toString(),
                    coupleId = DEV_COUPLE_ID,
                    createdBy = DEV_MY_UID,
                    memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                    title = title,
                    note = note,
                    category = category.name,
                    lat = dashboardState.cameraState.centerLat,
                    lng = dashboardState.cameraState.centerLng,
                    placeLabel = "Jakarta Selatan",
                    dateKey = todayKey,
                    createdAt = Timestamp.now()
                )
                dashboardState = dashboardState.copy(sharedMoments = listOf(moment) + dashboardState.sharedMoments)
                showToast("Momen \"$title\" disimpan (lokal).")
            }
        )
    }
}

private data class DevNavTabSpec(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private fun buildDevDateKeys(days: Int): List<String> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    return (0 until days).map { offset ->
        val copy = cal.clone() as Calendar
        copy.add(Calendar.DAY_OF_YEAR, -offset)
        sdf.format(copy.time)
    }
}

private fun createInitialDevDashboardState(
    todayKey: String,
    dateKeys: List<String>
): DekatDashboardUiState {
    val now = Timestamp.now()
    val earlier = Timestamp(Date(System.currentTimeMillis() - 35 * 60_000L))
    val profile = UserProfile(
        id = DEV_MY_UID,
        userId = DEV_MY_UID,
        displayName = "Kamu (Dev)",
        email = "dev@dekat.local",
        coupleId = DEV_COUPLE_ID,
        privacyMode = PrivacyMode.PRECISE.name,
        privacyRadiusMeters = 1500L,
        powerMode = PowerMode.BALANCED.name,
        autoPowerSaverEnabled = true,
        createdAt = now,
        updatedAt = now
    )
    val room = CoupleRoom(
        id = DEV_COUPLE_ID,
        inviteCode = "DEV999",
        creatorUid = DEV_MY_UID,
        partnerUid = DEV_PARTNER_UID,
        memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
        maxSafeDistanceMeters = 5000L,
        safeDistanceAlertEnabled = true,
        createdAt = now,
        updatedAt = now
    )
    val myPresence = MemberPresence(
        id = DEV_MY_UID,
        userId = DEV_MY_UID,
        coupleId = DEV_COUPLE_ID,
        displayName = "Kamu (Dev)",
        privacyMode = PrivacyMode.PRECISE.name,
        powerMode = PowerMode.BALANCED.name,
        batteryPercent = 88L,
        charging = false,
        lat = -6.2088,
        lng = 106.8456,
        accuracyMeters = 14.0,
        locationLabel = "Senopati, Jakarta Selatan",
        createdAt = now,
        updatedAt = now
    )
    val partnerPresence = MemberPresence(
        id = DEV_PARTNER_UID,
        userId = DEV_PARTNER_UID,
        coupleId = DEV_COUPLE_ID,
        displayName = "Nadia (Dev)",
        privacyMode = PrivacyMode.PRECISE.name,
        powerMode = PowerMode.BALANCED.name,
        batteryPercent = 76L,
        charging = true,
        lat = -6.2145,
        lng = 106.8490,
        accuracyMeters = 18.0,
        locationLabel = "Kuningan, Jakarta Selatan",
        createdAt = now,
        updatedAt = now
    )
    val safeZones = listOf(
        SafeZone(
            id = "dev_zone_home",
            coupleId = DEV_COUPLE_ID,
            createdBy = DEV_MY_UID,
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            name = "Rumah Kita",
            iconType = SafeZoneIcon.HOME.name,
            lat = -6.2088,
            lng = 106.8456,
            radiusMeters = 300L,
            notifyOnEnter = true,
            notifyOnExit = true,
            createdAt = now,
            updatedAt = now
        )
    )
    val moments = listOf(
        SharedMoment(
            id = "dev_moment_1",
            coupleId = DEV_COUPLE_ID,
            createdBy = DEV_PARTNER_UID,
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            title = "Kopi Sore Pertama",
            note = "Tempat favorit ngobrol santai berdua",
            category = MomentCategory.DATE.name,
            lat = -6.2115,
            lng = 106.8472,
            placeLabel = "Senopati, Jakarta Selatan",
            dateKey = todayKey,
            createdAt = earlier
        )
    )
    val history = listOf(
        LocationHistoryPoint(
            id = "dev_hist_1",
            userId = DEV_MY_UID,
            coupleId = DEV_COUPLE_ID,
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            dateKey = todayKey,
            lat = -6.2088,
            lng = 106.8456,
            accuracyMeters = 14.0,
            placeLabel = "Senopati, Jakarta Selatan",
            privacyApplied = PrivacyMode.PRECISE.name,
            batteryPercent = 88L,
            recordedAt = now
        ),
        LocationHistoryPoint(
            id = "dev_hist_2",
            userId = DEV_PARTNER_UID,
            coupleId = DEV_COUPLE_ID,
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            dateKey = todayKey,
            lat = -6.2145,
            lng = 106.8490,
            accuracyMeters = 18.0,
            placeLabel = "Kuningan, Jakarta Selatan",
            privacyApplied = PrivacyMode.PRECISE.name,
            batteryPercent = 76L,
            recordedAt = earlier
        )
    )
    val messages = listOf(
        ChatMessage(
            id = "dev_msg_1",
            coupleId = DEV_COUPLE_ID,
            senderId = DEV_PARTNER_UID,
            senderName = "Nadia (Dev)",
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            messageType = ChatMessageType.TEXT.name,
            text = "Hai! Mode Dev aktif, yuk cobain tab Game atau fitur lainnya dulu!",
            createdAt = earlier
        )
    )

    return DekatDashboardUiState(
        isLoadingProfile = false,
        profile = profile,
        coupleRoom = room,
        myPresence = myPresence,
        partnerPresence = partnerPresence,
        safeZones = safeZones,
        sharedMoments = moments,
        allHistory = history,
        messages = messages,
        selectedTab = MainTab.MAP,
        selectedDateKey = todayKey,
        availableDateKeys = dateKeys,
        cameraState = MapCameraState(-6.2116, 106.8473, 14.5f),
        hasLocationPermission = true,
        deviceBatteryPercent = 88,
        deviceCharging = false
    )
}

private fun createInitialDevHubState(todayKey: String): CoupleHubUiState {
    val now = Timestamp.now()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(yesterdayCal.time)
    val yesterdayPrompt = CoupleHubCatalog.promptForDateKey(yesterdayKey)

    return CoupleHubUiState(
        pet = CouplePetState(
            id = "main",
            coupleId = DEV_COUPLE_ID,
            memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
            name = "Boba",
            species = PetSpecies.DOG.name,
            hunger = 76L,
            happiness = 84L,
            energy = 80L,
            xp = 45L,
            level = 2L,
            coins = 150L,
            ownedBeds = listOf(PetBedType.NONE.name),
            equippedBedId = PetBedType.NONE.name,
            lastActionText = "Nadia mengelus manja Boba",
            lastActionBy = DEV_PARTNER_UID,
            createdAt = now,
            updatedAt = now
        ),
        polaroids = listOf(
            PolaroidMemory(
                id = "dev_pol_1",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_PARTNER_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Kopi Sore Pertama",
                story = "Hujan gerimis di luar tapi ngobrolnya nggak kerasa sudah 3 jam.",
                dateLabel = CoupleHubCatalog.todayReadableLabel(),
                moodTag = "Romantis",
                rotationDeg = -2.2,
                createdAt = now
            )
        ),
        dailyQuestions = listOf(
            DailyQuestionEntry(
                id = yesterdayKey,
                coupleId = DEV_COUPLE_ID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                dateKey = yesterdayKey,
                questionId = yesterdayPrompt.id,
                questionText = yesterdayPrompt.text,
                player1Uid = DEV_MY_UID,
                player1Answer = "Waktu kita ketawa bareng nyari bakso tengah malam.",
                player2Uid = DEV_PARTNER_UID,
                player2Answer = "Setiap kali kamu ingat hal kecil yang aku suka!",
                createdAt = now,
                updatedAt = now
            )
        ),
        specialDates = listOf(
            SpecialDateEvent(
                id = "dev_evt_anniv",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_MY_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Hari Jadian Kita",
                eventType = SpecialDateType.ANNIVERSARY.name,
                dateKey = "2025-06-14",
                recurringYearly = true,
                primaryAnniversary = true,
                note = "Awal cerita manis kita berdua",
                createdAt = now,
                updatedAt = now
            ),
            SpecialDateEvent(
                id = "dev_evt_trip",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_PARTNER_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Liburan Akhir Tahun",
                eventType = SpecialDateType.TRIP.name,
                dateKey = "2026-12-28",
                recurringYearly = false,
                primaryAnniversary = false,
                note = "Road trip ke Bandung bareng",
                createdAt = now,
                updatedAt = now
            )
        ),
        bucketItems = listOf(
            BucketListItem(
                id = "dev_bkt_1",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_MY_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Piknik sore bawa kopi & sandwich",
                category = BucketCategory.KENCAN.name,
                note = "Di taman kota pas cuaca cerah",
                completed = false,
                createdAt = now,
                updatedAt = now
            ),
            BucketListItem(
                id = "dev_bkt_2",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_PARTNER_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Road trip kulineran malam di Bandung",
                category = BucketCategory.LIBURAN.name,
                completed = false,
                createdAt = now,
                updatedAt = now
            ),
            BucketListItem(
                id = "dev_bkt_3",
                coupleId = DEV_COUPLE_ID,
                createdBy = DEV_MY_UID,
                memberUids = listOf(DEV_MY_UID, DEV_PARTNER_UID),
                title = "Nonton maraton film Studio Ghibli",
                category = BucketCategory.FILM.name,
                completed = true,
                completedBy = DEV_MY_UID,
                completedDateLabel = CoupleHubCatalog.todayReadableLabel(),
                createdAt = now,
                updatedAt = now
            )
        )
    )
}

