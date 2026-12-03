package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MemberPresence
import com.example.data.PrivacyMode
import com.example.location.GeoMath
import com.example.ui.map.InteractiveCoupleMap
import com.example.ui.map.MapCameraState
import com.example.viewmodel.DekatDashboardUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MapTabScreen(
    state: DekatDashboardUiState,
    onCameraChange: (MapCameraState) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onFocusCouple: () -> Unit,
    onFocusLocation: (Double, Double, String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onQuickCyclePrivacy: () -> Unit,
    onOpenQuickChat: () -> Unit,
    onOpenAddZone: () -> Unit,
    onOpenAddMoment: () -> Unit,
    onTriggerSos: () -> Unit,
    onClearMySos: () -> Unit,
    onDismissAlert: () -> Unit,
    onClearPin: () -> Unit,
    onCodeCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val myEffectivePrivacy = state.effectivePrivacyMode
    val partnerSosActive = state.partnerPresence?.sosActive == true
    val mySosActive = state.myPresence?.sosActive == true

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed live interactive map with safe zones and shared moments
        InteractiveCoupleMap(
            cameraState = state.cameraState,
            onCameraChange = onCameraChange,
            myPresence = state.myPresence,
            partnerPresence = state.partnerPresence,
            safeZones = state.safeZones,
            sharedMoments = state.sharedMoments,
            highlightedPin = state.highlightedPin,
            isOutsideSafeDistance = state.isOutsideSafeDistance || partnerSosActive,
            modifier = Modifier.fillMaxSize()
        )

        // Top Floating Status & Distance HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.95f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val dist = state.partnerDistanceMeters
                            val headline = when {
                                partnerSosActive -> "SOS DARURAT!"
                                !state.hasPartnerJoined -> "Menunggu Pasangan"
                                state.partnerPresence?.resolvedPrivacyMode() == PrivacyMode.HIDDEN -> "Pasangan Mode Privat"
                                myEffectivePrivacy == PrivacyMode.HIDDEN -> "Mode Privat Aktif"
                                dist != null -> GeoMath.formatDistance(dist)
                                else -> "Mencari Sinyal GPS…"
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (partnerSosActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = when {
                                partnerSosActive -> "${state.partnerPresence?.displayName ?: "Pasangan"} membutuhkan bantuan segera!"
                                !state.hasPartnerJoined -> "Kode ruang: ${state.coupleRoom?.inviteCode.orEmpty()}"
                                state.isOutsideSafeDistance -> "Melebihi batas aman ${GeoMath.formatDistance((state.coupleRoom?.maxSafeDistanceMeters ?: 5000L).toDouble())}"
                                state.coupleRoom?.safeDistanceAlertEnabled == true -> "Jarak aman aktif • maks ${GeoMath.formatDistance((state.coupleRoom.maxSafeDistanceMeters).toDouble())}"
                                else -> "Notifikasi jarak nonaktif"
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.isOutsideSafeDistance || partnerSosActive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (!state.hasPartnerJoined && !state.coupleRoom?.inviteCode.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(state.coupleRoom!!.inviteCode))
                                        onCodeCopied()
                                    }
                                    .testTag("copy_invite_code_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Salin kode undangan",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = state.coupleRoom!!.inviteCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        } else {
                            val badgeBg = when {
                                partnerSosActive -> MaterialTheme.colorScheme.error
                                state.isOutsideSafeDistance -> MaterialTheme.colorScheme.errorContainer
                                myEffectivePrivacy != PrivacyMode.PRECISE -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.tertiaryContainer
                            }
                            val badgeFg = when {
                                partnerSosActive -> MaterialTheme.colorScheme.onError
                                state.isOutsideSafeDistance -> MaterialTheme.colorScheme.onErrorContainer
                                myEffectivePrivacy != PrivacyMode.PRECISE -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onTertiaryContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = badgeBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            partnerSosActive -> Icons.Rounded.Sos
                                            state.isOutsideSafeDistance -> Icons.Rounded.WarningAmber
                                            else -> Icons.Rounded.Shield
                                        },
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = when {
                                            partnerSosActive -> "SOS!"
                                            state.isOutsideSafeDistance -> "Di Luar Batas"
                                            else -> "Aman"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = badgeFg
                                    )
                                }
                            }
                        }
                    }

                    // Battery, Charging, Schedule & Quick Privacy micro-strip
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BatteryBadge(
                            label = "Kamu ${state.deviceBatteryPercent}%",
                            percent = state.deviceBatteryPercent,
                            isCharging = state.deviceCharging,
                            isThrottled = state.lowBatteryAutoThrottled
                        )
                        state.partnerPresence?.let { partner ->
                            BatteryBadge(
                                label = "${partner.displayName.take(9)} ${partner.batteryPercent}%",
                                percent = partner.batteryPercent.toInt(),
                                isCharging = partner.charging,
                                isThrottled = false
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.isPrivacyScheduleCurrentlyActive) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onQuickCyclePrivacy)
                                .testTag("quick_privacy_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        state.isPrivacyScheduleCurrentlyActive -> Icons.Rounded.Schedule
                                        myEffectivePrivacy == PrivacyMode.HIDDEN -> Icons.Rounded.VisibilityOff
                                        else -> Icons.Rounded.Shield
                                    },
                                    contentDescription = "Ganti mode privat cepat",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (state.isPrivacyScheduleCurrentlyActive) {
                                        "Jadwal"
                                    } else {
                                        myEffectivePrivacy.shortLabel
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Urgent Partner SOS Banner
            AnimatedVisibility(visible = partnerSosActive) {
                val partner = state.partnerPresence
                if (partner != null) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_sos_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sos,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sinyal SOS dari ${partner.displayName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onError
                                )
                                Text(
                                    text = partner.locationLabel?.ifBlank { null }
                                        ?: "Baterai ${partner.batteryPercent}% • Segera cek lokasi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onError.copy(alpha = 0.92f)
                                )
                            }
                            if (partner.lat != null && partner.lng != null) {
                                Button(
                                    onClick = {
                                        onFocusLocation(
                                            partner.lat,
                                            partner.lng,
                                            "SOS ${partner.displayName}"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.onError,
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("focus_partner_sos_button")
                                ) {
                                    Text("Fokus", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // My Active SOS Clear Banner
            AnimatedVisibility(visible = mySosActive) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sinyal SOS Kamu Sedang Aktif",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Ketuk Sudah Aman bila keadaan sudah terkendali.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = onClearMySos,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("clear_my_sos_button")
                        ) {
                            Text("Sudah Aman", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Active Safe-Distance / Safe-Zone / Low-Battery Alert Banner
            AnimatedVisibility(visible = state.activeAlertBanner != null && !partnerSosActive) {
                state.activeAlertBanner?.let { banner ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (banner.isWarning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (banner.isWarning) Icons.Rounded.WarningAmber else Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = if (banner.isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = banner.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (banner.isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = banner.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (banner.isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            IconButton(onClick = onDismissAlert) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup peringatan",
                                    tint = if (banner.isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Location Permission Prompt Card
            AnimatedVisibility(visible = !state.hasLocationPermission) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izin Lokasi Belum Aktif",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Aktifkan GPS hemat baterai agar posisimu tampil di peta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRequestLocationPermission,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("grant_location_permission_button")
                        ) {
                            Text("Izinkan", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Left-Side Hold-to-Trigger SOS Emergency Button
        SosHoldButton(
            sosActive = mySosActive,
            onTriggerSos = onTriggerSos,
            onClearSos = onClearMySos,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp)
        )

        // Right-Side Floating Map Controls
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingActionButton(
                onClick = onFocusCouple,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_focus_button")
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = "Fokus ke lokasi pasangan")
            }
            SmallFloatingActionButton(
                onClick = onZoomIn,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_zoom_in_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Perbesar peta")
            }
            SmallFloatingActionButton(
                onClick = onZoomOut,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_zoom_out_button")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Perkecil peta")
            }
            SmallFloatingActionButton(
                onClick = onOpenAddZone,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_add_zone_button")
            ) {
                Icon(Icons.Rounded.AddLocationAlt, contentDescription = "Tambah zona aman")
            }
            SmallFloatingActionButton(
                onClick = onOpenAddMoment,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("map_add_moment_button")
            ) {
                Icon(Icons.Rounded.Star, contentDescription = "Tandai momen bersama")
            }
        }

        // Bottom Couple Presence Summary Sheet Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.highlightedPin != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pin disorot: ${state.highlightedPin.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearPin) {
                            Text("Hapus Pin", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val myCoords = state.myPresence?.takeIf { it.hasCoordinates() }
                        PartnerMiniCard(
                            title = "Kamu",
                            presence = state.myPresence,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = myCoords?.let { p ->
                                { onFocusLocation(p.lat!!, p.lng!!, "") }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        val partnerCoords = state.partnerPresence?.takeIf {
                            it.hasCoordinates() && it.resolvedPrivacyMode() != PrivacyMode.HIDDEN
                        }
                        PartnerMiniCard(
                            title = state.partnerPresence?.displayName?.ifBlank { "Pasangan" } ?: "Pasangan",
                            presence = state.partnerPresence,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            emptyHint = "Belum bergabung",
                            onClick = partnerCoords?.let { p ->
                                { onFocusLocation(p.lat!!, p.lng!!, "") }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.safeZones.size} zona • ${state.sharedMoments.size} momen • ${state.profile?.resolvedPowerMode()?.label ?: "Seimbang"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenQuickChat,
                            modifier = Modifier.testTag("map_quick_chat_button")
                        ) {
                            Text("Chat Cepat →", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SosHoldButton(
    sosActive: Boolean,
    onTriggerSos: () -> Unit,
    onClearSos: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    if (sosActive) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.error
                )
                .pointerInput(sosActive) {
                    detectTapGestures(
                        onPress = {
                            if (sosActive) {
                                val released = tryAwaitRelease()
                                if (released) onClearSos()
                                return@detectTapGestures
                            }
                            isHolding = true
                            holdProgress = 0f
                            val holdJob = scope.launch {
                                val steps = 30
                                val stepMs = 100L // 30 * 100ms = 3.0 seconds
                                for (i in 1..steps) {
                                    delay(stepMs)
                                    holdProgress = i / steps.toFloat()
                                }
                                isHolding = false
                                holdProgress = 0f
                                onTriggerSos()
                            }
                            tryAwaitRelease()
                            if (holdJob.isActive) {
                                holdJob.cancel()
                            }
                            isHolding = false
                            holdProgress = 0f
                        }
                    )
                }
                .testTag("sos_hold_button")
        ) {
            if (isHolding && holdProgress > 0f) {
                CircularProgressIndicator(
                    progress = { holdProgress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(56.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (sosActive) Icons.Rounded.CheckCircle else Icons.Rounded.Sos,
                    contentDescription = if (sosActive) "Tandai sudah aman" else "Tahan 3 detik untuk kirim SOS",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (sosActive) "AMAN" else "SOS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
            shadowElevation = 2.dp
        ) {
            Text(
                text = when {
                    isHolding -> "Tahan… ${((1f - holdProgress) * 3f).toInt() + 1}d"
                    sosActive -> "Ketuk: Aman"
                    else -> "Tahan 3 dtk"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isHolding) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun BatteryBadge(
    label: String,
    percent: Int,
    isCharging: Boolean,
    isThrottled: Boolean
) {
    val bg = when {
        percent <= 15 && !isCharging -> MaterialTheme.colorScheme.errorContainer
        isCharging || isThrottled -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = when {
        percent <= 15 && !isCharging -> MaterialTheme.colorScheme.onErrorContainer
        isCharging || isThrottled -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(10.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = when {
                    isCharging -> Icons.Rounded.BatteryChargingFull
                    percent <= 15 -> Icons.Rounded.BatteryAlert
                    isThrottled -> Icons.Rounded.BatterySaver
                    else -> Icons.Rounded.Battery4Bar
                },
                contentDescription = if (isCharging) "Sedang mengisi daya" else "Status baterai",
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (isCharging) "$label ⚡" else label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PartnerMiniCard(
    title: String,
    presence: MemberPresence?,
    accentColor: Color,
    emptyHint: String = "Menunggu GPS",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (presence?.sosActive == true) 1.5.dp else 1.dp,
            color = if (presence?.sosActive == true) MaterialTheme.colorScheme.error else accentColor.copy(alpha = 0.2f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (presence?.sosActive == true) MaterialTheme.colorScheme.error else accentColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val statusLine = when {
                presence == null -> emptyHint
                presence.sosActive -> "SOS DARURAT AKTIF!"
                presence.resolvedPrivacyMode() == PrivacyMode.HIDDEN -> "Mode Privat (Disembunyikan)"
                !presence.statusText.isNullOrBlank() -> "“${presence.statusText}”"
                !presence.locationLabel.isNullOrBlank() -> presence.locationLabel
                else -> "Terhubung"
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = if (presence?.sosActive == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            presence?.updatedAt?.let { ts ->
                val formatted = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts.seconds * 1000))
                val suffix = if (onClick != null) " • Ketuk untuk fokus" else ""
                Text(
                    text = "Update $formatted$suffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
