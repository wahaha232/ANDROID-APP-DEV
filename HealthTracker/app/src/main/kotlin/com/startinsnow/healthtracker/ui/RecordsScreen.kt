package com.startinsnow.healthtracker.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.startinsnow.healthtracker.data.db.HealthRecord
import com.startinsnow.healthtracker.data.db.RecordType
import com.startinsnow.healthtracker.data.prefs.UserSettings
import com.startinsnow.healthtracker.data.prefs.UserSettingsRepository
import com.startinsnow.healthtracker.data.repository.HealthRecordRepository
import com.startinsnow.healthtracker.ui.theme.AppCard
import com.startinsnow.healthtracker.ui.theme.MetricIconBadge
import com.startinsnow.healthtracker.ui.theme.StatusPill
import com.startinsnow.healthtracker.ui.theme.recordIcon
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fullTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.TAIWAN)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun RecordsScreen(records: HealthRecordRepository, settings: UserSettingsRepository) {
    val loaded by records.observeAll().collectAsState(initial = null) // null = 還沒載入，先不顯示空狀態
    val list = loaded.orEmpty()
    val user by settings.settings.collectAsState(initial = UserSettings())
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var showAdd by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf<RecordType?>(null) } // null = 全部
    var pendingDelete by remember { mutableStateOf<HealthRecord?>(null) }
    var editing by remember { mutableStateOf<HealthRecord?>(null) }
    var viewingPhoto by remember { mutableStateOf<String?>(null) }

    // 「全部」一定要包含所有類型（體重／體脂率／血糖／血壓），不可只列部分；並固定依時間新到舊。
    val shown = remember(list, filter) { recordsForTab(list, filter) }
    val grouped = remember(shown, zone) {
        shown.groupBy { dayLabel(it.measuredAt, zone) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAdd = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新增紀錄")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (list.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("全部") })
                    RecordType.entries.forEach { t ->
                        FilterChip(selected = filter == t, onClick = { filter = t }, label = { Text(t.label) })
                    }
                }
            }
            if (loaded == null) {
                // 載入中：留白
            } else if (list.isEmpty()) {
                EmptyState(Icons.Filled.WaterDrop, "還沒有紀錄", "新增第一筆血糖、體重或血壓，之後就能在這裡查看與編輯。", "新增紀錄") { showAdd = true }
            } else if (shown.isEmpty()) {
                EmptyState(recordIcon(filter!!), "這個類型還沒有紀錄", "切換上方篩選，或新增一筆${filter!!.label}。")
            } else {
                if (filter == null) {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ) {
                        Text(
                            summaryText(list),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    grouped.forEach { (day, itemsInDay) ->
                        stickyHeader(key = "day-$day") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.background)
                                    .padding(top = 8.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    day,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                StatusPill("${itemsInDay.size} 筆", MaterialTheme.colorScheme.secondary)
                            }
                        }
                        items(itemsInDay, key = { it.id }) { r ->
                            RecordCard(
                                r = r,
                                user = user,
                                zone = zone,
                                onEdit = { editing = r },
                                onPhoto = { viewingPhoto = r.photoPath },
                                onDelete = { pendingDelete = r },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("刪除這筆紀錄？") },
            text = {
                Text(
                    "${r.type.label}　${formatMain(r)}\n${fullTimeFormat.format(Instant.ofEpochMilli(r.measuredAt).atZone(zone))}\n\n" +
                        "刪除後無法復原" + if (r.photoPath != null) "，原始照片也會一併刪除。" else "。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { records.delete(r.id) }
                }) { Text("刪除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }

    editing?.let { r ->
        AddRecordDialog(
            records = records,
            existing = r,
            onDismiss = { editing = null },
            onSaved = { editing = null },
        )
    }

    viewingPhoto?.let { path -> PhotoViewDialog(path) { viewingPhoto = null } }

    if (showAdd) {
        AddRecordDialog(
            records = records,
            onDismiss = { showAdd = false },
            onSaved = { showAdd = false },
        )
    }
}

/**
 * 「全部」分頁必須包含每一種類型（體重、體脂率、血糖、血壓），指定類型時只留該類型。
 * 一律依量測時間新到舊，避免清單只列出部分資料。
 */
internal fun recordsForTab(all: List<HealthRecord>, filter: RecordType?): List<HealthRecord> =
    (if (filter == null) all else all.filter { it.type == filter }).sortedByDescending { it.measuredAt }

internal fun typeCounts(all: List<HealthRecord>): Map<RecordType, Int> =
    all.groupingBy { it.type }.eachCount()

internal fun summaryText(all: List<HealthRecord>): String {
    val counts = typeCounts(all)
    val parts = RecordType.entries.mapNotNull { t -> counts[t]?.takeIf { it > 0 }?.let { "${t.label} $it" } }
    return "全部 ${all.size} 筆：" + parts.joinToString("、")
}

internal fun formatMain(r: HealthRecord): String = when (r.type) {
    RecordType.BLOOD_PRESSURE -> "${r.value.toInt()}/${r.value2?.toInt()?.toString() ?: "-"} ${r.type.unit}"
    RecordType.BLOOD_GLUCOSE -> "${r.value.toInt()} ${r.type.unit}"
    else -> "${"%.1f".format(r.value)} ${r.type.unit}"
}

private val dayFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd（E）", Locale.TAIWAN)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun dayLabel(ms: Long, zone: ZoneId): String = dayFormat.format(Instant.ofEpochMilli(ms).atZone(zone))

@Composable
private fun RecordCard(
    r: HealthRecord,
    user: UserSettings,
    zone: ZoneId,
    onEdit: () -> Unit,
    onPhoto: () -> Unit,
    onDelete: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth(), onClick = onEdit) {
        Row(
            Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricIconBadge(r.type, size = 42.dp, iconSize = 21.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(formatMain(r), style = MaterialTheme.typography.titleMedium)
                    assessmentFor(r, user)?.let { a ->
                        StatusPill(a.label, assessmentColor(a.severity))
                    }
                }
                val sub = buildString {
                    append(r.type.label)
                    r.context?.let { append(" · ").append(it.label) }
                    append("　").append(clockFormat.format(Instant.ofEpochMilli(r.measuredAt).atZone(zone)))
                    if (r.type == RecordType.WEIGHT) user.bmi(r.value)?.let { append(" · BMI ${"%.1f".format(it)}") }
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.note.isNotEmpty()) {
                    Text(r.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!r.photoPath.isNullOrBlank()) {
                IconButton(onClick = onPhoto) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = "查看照片", modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "刪除",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
