package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.hub.BucketCategory
import com.example.hub.BucketListItem
import com.example.hub.CoupleHubCatalog
import com.example.hub.CoupleHubUiState
import com.example.hub.SpecialDateEvent
import com.example.hub.SpecialDateType

@Composable
fun SpecialDatesSection(
    hubState: CoupleHubUiState,
    busyAction: Boolean,
    onAddSpecialDate: (
        title: String,
        type: SpecialDateType,
        dateKey: String,
        recurringYearly: Boolean,
        primaryAnniversary: Boolean,
        note: String?
    ) -> Unit,
    onDeleteSpecialDate: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val daysTogether = hubState.daysTogether
    val primaryEvent = hubState.primaryAnniversaryEvent

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        // Hero Days Together Card
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = primaryEvent?.title ?: "Hitung Hari Bersama",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(8.dp).size(20.dp)
                        )
                    }
                }

                Text(
                    text = if (daysTogether != null) "$daysTogether Hari Bersama" else "Belum diatur",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = if (primaryEvent != null) {
                        "Sejak ${CoupleHubCatalog.formatDateKeyReadable(primaryEvent.dateKey)}"
                    } else {
                        "Tambahkan tanggal jadian atau pernikahan untuk mulai menghitung otomatis!"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Section Header + Add button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hitung Mundur Spesial",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { showAddDialog = true },
                enabled = !busyAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("special_date_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Tambah Tanggal")
            }
        }

        if (hubState.specialDates.isEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Belum ada tanggal penting. Tambahkan anniversary, ulang tahun pasangan, atau jadwal ketemuan selanjutnya.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            hubState.specialDates.forEach { evt ->
                SpecialDateCard(event = evt, onDelete = { onDeleteSpecialDate(evt.id) })
            }
        }
    }

    if (showAddDialog) {
        AddSpecialDateDialog(
            hasPrimaryAlready = primaryEvent != null,
            onDismiss = { showAddDialog = false },
            onSave = { title, type, dateKey, recurring, primary, note ->
                showAddDialog = false
                onAddSpecialDate(title, type, dateKey, recurring, primary, note)
            }
        )
    }
}

@Composable
private fun SpecialDateCard(
    event: SpecialDateEvent,
    onDelete: () -> Unit
) {
    val daysUntil = CoupleHubCatalog.computeDaysUntilNextOccurrence(event.dateKey, event.recurringYearly)
    val badgeText = when {
        daysUntil == null -> event.dateKey
        daysUntil == 0L -> "Hari Ini!"
        daysUntil > 0L -> "H-$daysUntil"
        else -> "${-daysUntil} hari lalu"
    }
    val icon = when (event.resolvedType()) {
        SpecialDateType.ANNIVERSARY -> Icons.Rounded.Favorite
        SpecialDateType.BIRTHDAY -> Icons.Rounded.Cake
        SpecialDateType.TRIP -> Icons.Rounded.FlightTakeoff
        else -> Icons.Rounded.CalendarMonth
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = event.resolvedType().label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${CoupleHubCatalog.formatDateKeyReadable(event.dateKey)} • ${if (event.recurringYearly) "Tahunan" else "Sekali"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!event.note.isNullOrBlank()) {
                    Text(
                        text = event.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (daysUntil == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (daysUntil == 0L) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus tanggal spesial", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AddSpecialDateDialog(
    hasPrimaryAlready: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, SpecialDateType, String, Boolean, Boolean, String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(if (!hasPrimaryAlready) SpecialDateType.ANNIVERSARY else SpecialDateType.MEETUP) }
    var dateKey by remember { mutableStateOf(CoupleHubCatalog.todayDateKey()) }
    var recurring by remember { mutableStateOf(selectedType == SpecialDateType.ANNIVERSARY || selectedType == SpecialDateType.BIRTHDAY) }
    var primaryAnniv by remember { mutableStateOf(!hasPrimaryAlready) }
    var note by remember { mutableStateOf("") }
    val validDate = remember(dateKey) { Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dateKey.trim()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Hari Spesial") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nama momen") },
                    placeholder = { Text("Misal: Hari Jadian / Ultah Pasangan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("special_date_title_input")
                )
                OutlinedTextField(
                    value = dateKey,
                    onValueChange = { dateKey = it },
                    label = { Text("Tanggal (YYYY-MM-DD)") },
                    placeholder = { Text("2025-06-14") },
                    isError = !validDate,
                    supportingText = { if (!validDate) Text("Gunakan format YYYY-MM-DD, misal 2026-12-25") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("special_date_key_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpecialDateType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                recurring = t == SpecialDateType.ANNIVERSARY || t == SpecialDateType.BIRTHDAY
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                    Text("Ulangi setiap tahun", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = primaryAnniv, onCheckedChange = { primaryAnniv = it })
                    Text("Jadikan tanggal awal jadian (Hari Bersama)", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan singkat (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title.ifBlank { selectedType.label },
                        selectedType,
                        dateKey.trim(),
                        recurring,
                        primaryAnniv,
                        note.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = validDate,
                modifier = Modifier.testTag("special_date_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

// --- BUCKET LIST & IDE KENCAN BERDUA ---

@Composable
fun BucketListSection(
    hubState: CoupleHubUiState,
    busyAction: Boolean,
    onSelectCategoryFilter: (BucketCategory?) -> Unit,
    onAddItem: (title: String, category: BucketCategory, note: String?) -> Unit,
    onToggleItem: (BucketListItem) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val allItems = hubState.bucketItems
    val filtered = if (hubState.bucketCategoryFilter == null) allItems
    else allItems.filter { it.resolvedCategory() == hubState.bucketCategoryFilter }
    val totalCount = allItems.size
    val doneCount = hubState.completedBucketCount
    val progress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        // Progress Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bucket List & Ide Kencan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$doneCount dari $totalCount impian berdua tercapai",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        enabled = !busyAction,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("bucket_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah")
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }

        // Category Filter Row
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = hubState.bucketCategoryFilter == null,
                onClick = { onSelectCategoryFilter(null) },
                label = { Text("Semua") }
            )
            BucketCategory.entries.forEach { cat ->
                FilterChip(
                    selected = hubState.bucketCategoryFilter == cat,
                    onClick = { onSelectCategoryFilter(cat) },
                    label = { Text(cat.label) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("Belum ada daftar impian di sini", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Catat tempat makan, film, atau destinasi liburan yang ingin kalian wujudkan bersama!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            filtered.forEach { item ->
                BucketItemCard(
                    item = item,
                    onToggle = { onToggleItem(item) },
                    onDelete = { onDeleteItem(item.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddBucketItemDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, cat, note ->
                showAddDialog = false
                onAddItem(title, cat, note)
            }
        )
    }
}

@Composable
private fun BucketItemCard(
    item: BucketListItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (item.completed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (item.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (item.completed) "Tercapai" else "Belum tercapai",
                tint = if (item.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = item.resolvedCategory().label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (item.completed && !item.completedDateLabel.isNullOrBlank()) {
                        Text(
                            text = "Tercapai ${item.completedDateLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!item.note.isNullOrBlank()) {
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus item", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AddBucketItemDialog(
    onDismiss: () -> Unit,
    onSave: (String, BucketCategory, String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BucketCategory.KENCAN) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah ke Bucket List") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Rencana / Ide") },
                    placeholder = { Text("Misal: Piknik sore di taman") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bucket_title_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BucketCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    placeholder = { Text("Detail lokasi atau wishlist kecil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), category, note.trim().takeIf { it.isNotEmpty() }) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("bucket_save_button")
            ) { Text("Tambah") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
