package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PowerMode
import com.example.data.PrivacyMode
import com.example.data.SafeZone
import com.example.data.SafeZoneIcon
import com.example.location.GeoMath
import com.example.viewmodel.DekatDashboardUiState
import kotlin.math.roundToLong

@Composable
fun PrivacyAndSafetyTabScreen(
    state: DekatDashboardUiState,
    onUpdatePrivacy: (PrivacyMode, Long, Int?) -> Unit,
    onUpdatePrivacySchedule: (Boolean, PrivacyMode, Int, Int) -> Unit,
    onUpdatePowerMode: (PowerMode, Boolean) -> Unit,
    onUpdateSafeDistance: (Long, Boolean) -> Unit,
    onOpenAddZoneDialog: () -> Unit,
    onFocusZone: (SafeZone) -> Unit,
    onDeleteZone: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onLeaveCoupleRoom: () -> Unit,
    onSignOut: () -> Unit
) {
    var showLeaveRoomDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val currentPrivacy = state.profile?.resolvedPrivacyMode() ?: PrivacyMode.PRECISE
    val currentPower = state.profile?.resolvedPowerMode() ?: PowerMode.BALANCED
    val autoPowerSaver = state.profile?.autoPowerSaverEnabled ?: true

    var approxRadiusSlider by remember(state.profile?.privacyRadiusMeters) {
        mutableFloatStateOf((state.profile?.privacyRadiusMeters ?: 1500L).toFloat())
    }
    var selectedDurationMin by remember { mutableStateOf<Int?>(null) }

    // Privacy Schedule state
    var scheduleEnabled by remember(state.profile?.privacyScheduleEnabled) {
        mutableStateOf(state.profile?.privacyScheduleEnabled ?: false)
    }
    var scheduleMode by remember(state.profile?.privacyScheduleMode) {
        mutableStateOf(state.profile?.resolvedScheduleMode() ?: PrivacyMode.APPROXIMATE)
    }
    var scheduleStartHour by remember(state.profile?.privacyScheduleStartHour) {
        mutableIntStateOf((state.profile?.privacyScheduleStartHour ?: 22L).toInt())
    }
    var scheduleEndHour by remember(state.profile?.privacyScheduleEndHour) {
        mutableIntStateOf((state.profile?.privacyScheduleEndHour ?: 6L).toInt())
    }

    val room = state.coupleRoom
    var safeDistSlider by remember(room?.maxSafeDistanceMeters) {
        mutableFloatStateOf((room?.maxSafeDistanceMeters ?: 5000L).toFloat())
    }
    var safeDistEnabled by remember(room?.safeDistanceAlertEnabled) {
        mutableStateOf(room?.safeDistanceAlertEnabled ?: true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Privasi & Jarak Aman",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Kendalikan batas privasimu, jadwal privat otomatis, notifikasi jarak aman, dan mode hemat baterai.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Flexible Privacy Mode Card
        item {
            SectionCard(
                icon = Icons.Rounded.Shield,
                title = "Mode Privat Fleksibel",
                subtitle = "Pilih seberapa detail lokasimu terlihat oleh pasangan."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrivacyMode.entries.forEach { mode ->
                        val selected = currentPrivacy == mode
                        val modeIcon = when (mode) {
                            PrivacyMode.PRECISE -> Icons.Rounded.LocationOn
                            PrivacyMode.APPROXIMATE -> Icons.Rounded.BlurOn
                            PrivacyMode.HIDDEN -> Icons.Rounded.VisibilityOff
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onUpdatePrivacy(mode, approxRadiusSlider.roundToLong(), selectedDurationMin)
                                }
                                .testTag("privacy_option_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (currentPrivacy == PrivacyMode.APPROXIMATE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Radius Area Perkiraan: ${GeoMath.formatDistance(approxRadiusSlider.toDouble())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Slider(
                            value = approxRadiusSlider,
                            onValueChange = { approxRadiusSlider = it },
                            onValueChangeFinished = {
                                onUpdatePrivacy(PrivacyMode.APPROXIMATE, approxRadiusSlider.roundToLong(), selectedDurationMin)
                            },
                            valueRange = 500f..5000f,
                            steps = 8,
                            modifier = Modifier.testTag("approx_radius_slider")
                        )
                    }

                    if (currentPrivacy != PrivacyMode.PRECISE) {
                        Text(
                            text = "Durasi Mode Privat",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(null to "Manual", 60 to "1 Jam", 180 to "3 Jam").forEach { (mins, lbl) ->
                                FilterChip(
                                    selected = selectedDurationMin == mins,
                                    onClick = {
                                        selectedDurationMin = mins
                                        onUpdatePrivacy(currentPrivacy, approxRadiusSlider.roundToLong(), mins)
                                    },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val previewText = when (state.effectivePrivacyMode) {
                            PrivacyMode.PRECISE -> "Di peta pasangan: Pin posisimu tampil akurat secara real-time."
                            PrivacyMode.APPROXIMATE -> "Di peta pasangan: Hanya lingkaran perkiraan ~${GeoMath.formatDistance(approxRadiusSlider.toDouble())} yang tampil."
                            PrivacyMode.HIDDEN -> "Di peta pasangan: Pin disembunyikan sepenuhnya dengan label \"Mode Privat Aktif\"."
                        }
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // 2. Automatic Privacy Schedule Card
        item {
            SectionCard(
                icon = Icons.Rounded.Schedule,
                title = "Jadwal Mode Privat Otomatis",
                subtitle = "Aktifkan privasi otomatis setiap hari, misalnya saat jam tidur atau jam kerja."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Aktifkan Jadwal Harian",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (state.isPrivacyScheduleCurrentlyActive) {
                                Text(
                                    text = "Sedang aktif sekarang (${scheduleMode.label})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Switch(
                            checked = scheduleEnabled,
                            onCheckedChange = { checked ->
                                scheduleEnabled = checked
                                onUpdatePrivacySchedule(checked, scheduleMode, scheduleStartHour, scheduleEndHour)
                            },
                            modifier = Modifier.testTag("privacy_schedule_switch")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(PrivacyMode.APPROXIMATE, PrivacyMode.HIDDEN).forEach { modeOpt ->
                            FilterChip(
                                selected = scheduleMode == modeOpt,
                                onClick = {
                                    scheduleMode = modeOpt
                                    onUpdatePrivacySchedule(scheduleEnabled, modeOpt, scheduleStartHour, scheduleEndHour)
                                },
                                label = { Text(modeOpt.label) },
                                modifier = Modifier.testTag("schedule_mode_${modeOpt.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HourStepperCard(
                            label = "Mulai",
                            hour = scheduleStartHour,
                            onChange = { next ->
                                scheduleStartHour = next
                                onUpdatePrivacySchedule(scheduleEnabled, scheduleMode, next, scheduleEndHour)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        HourStepperCard(
                            label = "Selesai",
                            hour = scheduleEndHour,
                            onChange = { next ->
                                scheduleEndHour = next
                                onUpdatePrivacySchedule(scheduleEnabled, scheduleMode, scheduleStartHour, next)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = scheduleStartHour == 22 && scheduleEndHour == 6,
                            onClick = {
                                scheduleStartHour = 22
                                scheduleEndHour = 6
                                scheduleEnabled = true
                                onUpdatePrivacySchedule(true, scheduleMode, 22, 6)
                            },
                            label = { Text("Jam Tidur (22–06)") },
                            modifier = Modifier.testTag("preset_sleep_schedule")
                        )
                        FilterChip(
                            selected = scheduleStartHour == 9 && scheduleEndHour == 17,
                            onClick = {
                                scheduleStartHour = 9
                                scheduleEndHour = 17
                                scheduleEnabled = true
                                onUpdatePrivacySchedule(true, scheduleMode, 9, 17)
                            },
                            label = { Text("Jam Kerja (09–17)") },
                            modifier = Modifier.testTag("preset_work_schedule")
                        )
                    }
                }
            }
        }

        // 3. Partner Safe Distance Alerts Card
        item {
            SectionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifikasi Jarak Aman",
                subtitle = "Beri peringatan otomatis bila jarak antar pasangan melampaui batas."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Aktifkan Peringatan Jarak",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = safeDistEnabled,
                            onCheckedChange = { checked ->
                                safeDistEnabled = checked
                                onUpdateSafeDistance(safeDistSlider.roundToLong(), checked)
                            },
                            modifier = Modifier.testTag("safe_distance_switch")
                        )
                    }

                    Text(
                        text = "Batas Maksimal: ${GeoMath.formatDistance(safeDistSlider.toDouble())}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = safeDistSlider,
                        onValueChange = { safeDistSlider = it },
                        onValueChangeFinished = {
                            onUpdateSafeDistance(safeDistSlider.roundToLong(), safeDistEnabled)
                        },
                        valueRange = 500f..50000f,
                        enabled = safeDistEnabled,
                        modifier = Modifier.testTag("safe_distance_slider")
                    )
                }
            }
        }

        // 4. Safe Zones (Geofences) Card
        item {
            SectionCard(
                icon = Icons.Rounded.LocationOn,
                title = "Zona Tempat Aman",
                subtitle = "Notifikasi otomatis saat pasangan tiba atau meninggalkan tempat penting."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.safeZones.isEmpty()) {
                        Text(
                            text = "Belum ada zona tempat aman. Tambahkan Rumah, Kantor, atau Kampus untuk notifikasi tiba & pergi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.safeZones.forEach { zone ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onFocusZone(zone) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = zoneIconVector(zone.resolvedIcon()),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = zone.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val rules = buildList {
                                            if (zone.notifyOnEnter) add("Tiba")
                                            if (zone.notifyOnExit) add("Pergi")
                                        }.joinToString(" & ").ifEmpty { "Notifikasi off" }
                                        Text(
                                            text = "Radius ${GeoMath.formatDistance(zone.radiusMeters.toDouble())} • $rules",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteZone(zone.id) },
                                        modifier = Modifier.testTag("delete_zone_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus zona ${zone.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onOpenAddZoneDialog,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_add_zone_dialog_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tambah Zona Tempat Aman")
                    }
                }
            }
        }

        // 5. Battery Efficiency Card (with charging indicator & partner low battery info)
        item {
            val battTitle = if (state.deviceCharging) {
                "Efisiensi Baterai (${state.deviceBatteryPercent}% ⚡ Mengisi)"
            } else {
                "Efisiensi Baterai (${state.deviceBatteryPercent}%)"
            }
            SectionCard(
                icon = if (state.deviceCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatterySaver,
                title = battTitle,
                subtitle = "Termasuk pengingat otomatis bila baterai pasangan turun ≤ 15% saat tidak mengisi daya."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PowerMode.entries.forEach { mode ->
                        val selected = currentPower == mode
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onUpdatePowerMode(mode, autoPowerSaver) }
                                .testTag("power_mode_${mode.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hemat Otomatis Saat Baterai ≤ 15%",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Otomatis turunkan frekuensi GPS saat daya perangkat menipis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = autoPowerSaver,
                            onCheckedChange = { checked -> onUpdatePowerMode(currentPower, checked) },
                            modifier = Modifier.testTag("auto_power_saver_switch")
                        )
                    }
                }
            }
        }

        // 6. Home Screen Widget Tip Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Widget Layar Utama Tersedia",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tambahkan widget \"Dekat\" di Home Screen Android untuk memantau jarak, status aman, dan baterai pasangan secara sekilas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 7. Couple Room & Account Footer Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Kode Ruang Pasangan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.coupleRoom?.inviteCode ?: "------",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                state.coupleRoom?.inviteCode?.let { code ->
                                    clipboard.setText(AnnotatedString(code))
                                    onCodeCopied()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("settings_copy_code_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    OutlinedButton(
                        onClick = { showLeaveRoomDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_leave_room_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Keluar dari Ruang Pasangan")
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Keluar dari Akun Google")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showLeaveRoomDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveRoomDialog = false },
            title = { Text("Keluar dari Ruang Pasangan?") },
            text = {
                Text("Kamu akan terputus dari ruang pasangan saat ini dan kembali ke layar pembuatan/gabung kode.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveRoomDialog = false
                        onLeaveCoupleRoom()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveRoomDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun HourStepperCard(
    label: String,
    hour: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = { onChange((hour + 23) % 24) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Kurangi jam $label",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = String.format("%02d:00", hour),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { onChange((hour + 1) % 24) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Tambah jam $label",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun AddSafeZoneDialog(
    hasCurrentFix: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        icon: SafeZoneIcon,
        radiusMeters: Long,
        notifyOnEnter: Boolean,
        notifyOnExit: Boolean,
        useCurrentLocation: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf("Rumah") }
    var selectedIcon by remember { mutableStateOf(SafeZoneIcon.HOME) }
    var radius by remember { mutableFloatStateOf(300f) }
    var notifyEnter by remember { mutableStateOf(true) }
    var notifyExit by remember { mutableStateOf(true) }
    var useCurrent by remember { mutableStateOf(hasCurrentFix) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tambah Zona Tempat Aman",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Nama Tempat") },
                    placeholder = { Text("Rumah, Kantor, Kampus…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zone_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafeZoneIcon.entries.forEach { iconOpt ->
                        FilterChip(
                            selected = selectedIcon == iconOpt,
                            onClick = { selectedIcon = iconOpt },
                            label = {
                                Icon(
                                    imageVector = zoneIconVector(iconOpt),
                                    contentDescription = iconOpt.label,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }

                Column {
                    Text(
                        text = "Radius Zona: ${GeoMath.formatDistance(radius.toDouble())}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 100f..2000f,
                        steps = 18
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifikasi saat Tiba", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notifyEnter, onCheckedChange = { notifyEnter = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifikasi saat Pergi", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
                }

                if (hasCurrentFix) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pakai Lokasi GPS Saat Ini", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useCurrent, onCheckedChange = { useCurrent = it })
                    }
                } else {
                    Text(
                        text = "Titik pusat diambil dari posisi tengah peta saat ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(
                            name.trim(),
                            selectedIcon,
                            radius.roundToLong(),
                            notifyEnter,
                            notifyExit,
                            useCurrent
                        )
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_zone_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun zoneIconVector(icon: SafeZoneIcon): ImageVector = when (icon) {
    SafeZoneIcon.HOME -> Icons.Rounded.Home
    SafeZoneIcon.WORK -> Icons.Rounded.Work
    SafeZoneIcon.SCHOOL -> Icons.Rounded.School
    SafeZoneIcon.CAFE -> Icons.Rounded.LocalCafe
    SafeZoneIcon.HEART -> Icons.Rounded.Favorite
}
