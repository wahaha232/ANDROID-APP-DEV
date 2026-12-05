package com.startinsnow.healthtracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.startinsnow.healthtracker.cloud.CloudSync
import com.startinsnow.healthtracker.data.db.HealthRecord
import com.startinsnow.healthtracker.data.db.MeasureContext
import com.startinsnow.healthtracker.data.db.RecordType
import com.startinsnow.healthtracker.data.prefs.UserSettings
import com.startinsnow.healthtracker.data.prefs.UserSettingsRepository
import com.startinsnow.healthtracker.data.repository.HealthRecordRepository
import com.startinsnow.healthtracker.data.repository.HealthStandards
import com.startinsnow.healthtracker.data.repository.OverviewMath
import com.startinsnow.healthtracker.ui.theme.AppCard
import com.startinsnow.healthtracker.ui.theme.BrandAqua
import com.startinsnow.healthtracker.ui.theme.BrandBlue
import com.startinsnow.healthtracker.ui.theme.BrandRed
import com.startinsnow.healthtracker.ui.theme.BrandTeal
import com.startinsnow.healthtracker.ui.theme.MetricIconBadge
import com.startinsnow.healthtracker.ui.theme.StatusPill
import com.startinsnow.healthtracker.ui.theme.recordAccent
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
private fun GlucoseHero(
    latest: HealthRecord?,
    now: Long,
    zone: ZoneId,
    stats7: OverviewMath.Stats?,
    onAdd: () -> Unit,
) {
    val brush = Brush.linearGradient(listOf(BrandBlue, BrandTeal, BrandAqua))
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(brush),
    ) {
        // 柔和裝飾光暈（純背景點綴，不影響可讀性）
        Box(
            Modifier
                .size(160.dp)
                .align(Alignment.TopEnd)
                .offset(x = 46.dp, y = (-42).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Box(
            Modifier
                .size(110.dp)
                .align(Alignment.BottomEnd)
                .offset(x = (-18).dp, y = 44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f)),
        )

        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = BrandRed, modifier = Modifier.size(18.dp))
                    }
                    Text("最新血糖", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.94f))
                }
                latest?.let {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text(
                            buildString {
                                it.context?.let { c -> append(c.label).append(" · ") }
                                append(OverviewMath.relativeAge(it.measuredAt, now))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (latest == null) {
                Spacer(Modifier.height(2.dp))
                Text("還沒有血糖紀錄", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                Text("新增第一筆，可用拍照自動辨識血糖機數值。", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f))
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAdd,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = BrandBlue),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("記錄第一筆血糖")
                }
            } else {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${latest.value.toInt()}",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 54.sp, lineHeight = 58.sp),
                        color = Color.White,
                    )
                    Text(
                        RecordType.BLOOD_GLUCOSE.unit,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                Text(
                    dateTime.format(Instant.ofEpochMilli(latest.measuredAt).atZone(zone)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.84f),
                )
                stats7?.let { s ->
                    Surface(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            HeroMicroStat("近 7 天平均", "${"%.0f".format(s.avg)}")
                            HeroMicroStat("最低", "${"%.0f".format(s.min)}")
                            HeroMicroStat("最高", "${"%.0f".format(s.max)}")
                            HeroMicroStat("筆數", "${s.count}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMicroStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
    }
}

private val dateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private val monthDay = DateTimeFormatter.ofPattern("MM/dd")
private val bubbleTime = DateTimeFormatter.ofPattern("MM/dd HH:mm")

/** 依類型決定小數位（血糖／血壓整數，體重／體脂率 1 位）。 */
internal fun fmtNumber(v: Double, decimals: Int): String =
    if (decimals <= 0) "%.0f".format(v) else "%.${decimals}f".format(v)

/** 觸點 px 最近的資料點索引（版面常數與 TrendChart 的繪圖範圍一致）。 */
private fun nearestIndex(points: List<HealthRecord>, px: Float, widthPx: Float, leftPx: Float, rightPx: Float): Int {
    val w = widthPx - leftPx - rightPx
    val t0 = points.first().measuredAt
    val t1 = points.last().measuredAt
    fun x(t: Long) = leftPx + if (t1 == t0) w / 2 else (t - t0).toFloat() / (t1 - t0) * w
    return points.indices.minByOrNull { abs(x(points[it].measuredAt) - px) } ?: 0
}

/** 總覽：最新血糖、快速新增、近 7／30 天趨勢、其他類型最新值、最近紀錄、待同步提示。沒有資料就顯示空狀態，不補假資料。 */
@Composable
fun OverviewScreen(records: HealthRecordRepository, cloud: CloudSync, settings: UserSettingsRepository, onSeeAll: () -> Unit) {
    val user by settings.settings.collectAsState(initial = UserSettings())
    var ctxName by rememberSaveable { mutableStateOf<String?>(null) }
    var trendTypeName by rememberSaveable { mutableStateOf(RecordType.BLOOD_GLUCOSE.name) }
    val trendType = RecordType.entries.firstOrNull { it.name == trendTypeName } ?: RecordType.BLOOD_GLUCOSE
    // null = 資料庫還沒回來：先不畫內容，避免第一幀閃出「還沒有紀錄」
    val loaded by records.observeAll().collectAsState(initial = null)
    val list = loaded.orEmpty()
    val pending by cloud.pendingCount.collectAsState(initial = 0)
    var days by rememberSaveable { mutableIntStateOf(7) }
    var addType by remember { mutableStateOf<RecordType?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    val now = remember(list) { System.currentTimeMillis() }
    val latestGlucose = remember(list) { OverviewMath.latest(list, RecordType.BLOOD_GLUCOSE) }
    val glucoseStats7 = remember(list, now) {
        OverviewMath.stats(OverviewMath.window(list, RecordType.BLOOD_GLUCOSE, 7, now))
    }

    if (loaded == null) {
        Box(Modifier.fillMaxSize())
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlucoseHero(latestGlucose, now, zone, glucoseStats7) { addType = RecordType.BLOOD_GLUCOSE }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { addType = RecordType.BLOOD_GLUCOSE },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.WaterDrop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("記錄血糖")
            }
            FilledTonalButton(
                onClick = { addType = RecordType.WEIGHT },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("記錄其他")
            }
        }

        if (pending > 0) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Filled.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "有 $pending 筆紀錄等待同步到雲端（可到設定頁立即同步，或等每晚 20:00 自動上傳）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        TrendCard(
            list, trendType, { trendTypeName = it.name }, days, now, zone, user.overviewChart,
            { scope.launch { settings.saveOverviewChart(it) } }, ctxName, user.glucoseLow, user.glucoseHigh,
            onCtx = { ctxName = it },
        ) { days = it }

        val others = remember(list) {
            listOf(RecordType.WEIGHT, RecordType.BODY_FAT, RecordType.BLOOD_PRESSURE)
                .mapNotNull { t -> OverviewMath.latest(list, t) }
        }
        if (others.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "其他最新數值",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                others.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { r ->
                            AppCard(Modifier.weight(1f)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MetricIconBadge(r.type, size = 32.dp, iconSize = 17.dp)
                                        Text(r.type.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(formatMain(r), style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        OverviewMath.relativeAge(r.measuredAt, now),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 標準判定：用「近 30 天平均值」判定，不是只看最近一筆。
        val standardsDays = 30
        val standardRows = remember(list, user, now) {
            listOf(RecordType.WEIGHT, RecordType.BODY_FAT, RecordType.BLOOD_GLUCOSE).mapNotNull { t ->
                val window = OverviewMath.window(list, t, standardsDays, now)
                if (window.isEmpty()) return@mapNotNull null
                val (used, usedContext, contextLabel) = if (t == RecordType.BLOOD_GLUCOSE) {
                    val fasting = window.filter { it.context == MeasureContext.FASTING || it.context == MeasureContext.BEFORE_MEAL }
                    val afterMeal = window.filter { it.context == MeasureContext.AFTER_MEAL }
                    when {
                        fasting.isNotEmpty() -> Triple(fasting, MeasureContext.FASTING as MeasureContext?, "空腹／餐前")
                        afterMeal.isNotEmpty() -> Triple(afterMeal, MeasureContext.AFTER_MEAL as MeasureContext?, "餐後")
                        else -> Triple(window, null as MeasureContext?, "未分情境")
                    }
                } else {
                    Triple(window, null as MeasureContext?, null)
                }
                val average = used.map { it.value }.average()
                val assessment = assessmentForAverage(t, average, user, usedContext) ?: return@mapNotNull null
                AverageStandardRow(t, average, used.size, assessment, contextLabel)
            }
        }
        if (standardRows.isNotEmpty()) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("標準判定（近 $standardsDays 天平均）", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "以區間平均值判定，依衛福部／WHO 標準，僅供參考。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    standardRows.forEachIndexed { idx, row ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MetricIconBadge(row.type, size = 36.dp, iconSize = 18.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    val bmi = if (row.type == RecordType.WEIGHT) HealthStandards.bmi(row.average, user.heightCm) else null
                                    val avgText = buildString {
                                        append(row.type.label).append(" ")
                                        append(fmtNumber(row.average, if (row.type == RecordType.BLOOD_GLUCOSE) 0 else 1))
                                        append(' ').append(row.type.unit)
                                        if (bmi != null) append(" · BMI ${fmtNumber(bmi, 1)}")
                                    }
                                    Text(avgText, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(row.assessment.label, assessmentColor(row.assessment.severity))
                                }
                                val meta = buildString {
                                    row.contextLabel?.let { append("$it · ") }
                                    append("平均判定，共 ${row.count} 筆")
                                }
                                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(row.assessment.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    HealthStandards
                        .healthyWeightRange(user.heightCm, HealthStandards.ageFromBirthYear(user.birthYear))
                        ?.let {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            Text("標準體重：${it.detail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
            }
        }

        if (list.isNotEmpty()) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("最近紀錄", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onSeeAll) {
                            Text("查看全部")
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    list.take(3).forEachIndexed { idx, r ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MetricIconBadge(r.type, size = 34.dp, iconSize = 18.dp)
                            Column(Modifier.weight(1f)) {
                                Text(formatMain(r), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    r.type.label + (r.context?.let { " · ${it.label}" }.orEmpty()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                dateTime.format(Instant.ofEpochMilli(r.measuredAt).atZone(zone)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    addType?.let { t ->
        AddRecordDialog(records = records, initialType = t, onDismiss = { addType = null }, onSaved = { addType = null })
    }
}

private data class AverageStandardRow(
    val type: RecordType,
    val average: Double,
    val count: Int,
    val assessment: HealthStandards.Assessment,
    val contextLabel: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrendCard(
    list: List<HealthRecord>, type: RecordType, onType: (RecordType) -> Unit,
    days: Int, now: Long, zone: ZoneId, mode: Int, onMode: (Int) -> Unit,
    ctxName: String?, low: Double?, high: Double?, onCtx: (String?) -> Unit, onDays: (Int) -> Unit,
) {
    val isGlucose = type == RecordType.BLOOD_GLUCOSE
    val ctx = if (isGlucose) MeasureContext.entries.firstOrNull { it.name == ctxName } else null
    val window = remember(list, type, days, now, ctx) {
        OverviewMath.window(list, type, days, now).let { if (isGlucose) OverviewMath.byContext(it, ctx) else it }
    }
    val stats = remember(window) { OverviewMath.stats(window) }
    val decimals = if (isGlucose || type == RecordType.BLOOD_PRESSURE) 0 else 1
    val unit = type.unit
    val accent = recordAccent(type)

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    when (mode.coerceIn(0, 2)) {
                        0 -> "${type.label}趨勢（$unit）"
                        1 -> "${type.label}日曆"
                        else -> "${type.label}時段"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (mode != 1 && stats != null) {
                    StatusPill("${stats.count} 筆", accent)
                }
            }
            // 可切換要看的數值：血糖 / 體重 / 體脂率 / 血壓
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(RecordType.BLOOD_GLUCOSE, RecordType.WEIGHT, RecordType.BODY_FAT, RecordType.BLOOD_PRESSURE).forEach { t ->
                    FilterChip(selected = type == t, onClick = { onType(t) }, label = { Text(t.label) })
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("趨勢", "日曆", "時段").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = mode == i, onClick = { onMode(i) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = 3),
                    ) { Text(label) }
                }
            }
            if (mode != 1) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(7 to "近 7 天", 30 to "近 30 天").forEachIndexed { i, (d, label) ->
                    SegmentedButton(
                        selected = days == d, onClick = { onDays(d) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = 2),
                    ) { Text(label) }
                }
            }
            if (isGlucose) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = ctx == null, onClick = { onCtx(null) }, label = { Text("全部情境") })
                    MeasureContext.entries.forEach { c ->
                        FilterChip(selected = ctx == c, onClick = { onCtx(c.name) }, label = { Text(c.label) })
                    }
                }
            }
            if (mode == 1) {
                val heat = remember(list, type, ctx) {
                    val byType = list.filter { it.type == type }
                    if (isGlucose) OverviewMath.byContext(byType, ctx) else byType
                }
                CalendarHeatmap(heat, zone, java.time.LocalDate.now(zone))
            } else if (window.isEmpty() || (mode == 0 && window.size < 2)) {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ) {
                    Text(
                        if (window.isEmpty()) "近 $days 天沒有${type.label}紀錄"
                        else "資料不足（近 $days 天只有 1 筆，至少要 2 筆才畫趨勢）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                if (mode == 2) {
                    DailyDistributionChart(
                        window, if (days == 7) 7 else 14, zone, java.time.LocalDate.now(zone),
                        unit = unit, decimals = decimals,
                    )
                } else {
                    TrendChart(
                        window, zone, if (isGlucose && low != null && high != null) low to high else null,
                        unit = unit, decimals = decimals, accent = accent,
                    )
                }
            }
            if (mode != 1) stats?.let {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("平均 ${fmtNumber(it.avg, decimals)}", style = MaterialTheme.typography.labelMedium)
                        Text("最低 ${fmtNumber(it.min, decimals)}", style = MaterialTheme.typography.labelMedium)
                        Text("最高 ${fmtNumber(it.max, decimals)} $unit", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (mode != 1 && isGlucose) OverviewMath.inRange(window, low, high)?.let {
                Text(
                    "落在您設定的血糖範圍（${low?.toInt()}–${high?.toInt()}）內：${it.inRange}/${it.total} 筆（${it.percent}%）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (type == RecordType.BLOOD_PRESSURE) {
                Text("血壓趨勢顯示收縮壓（第一數值）。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * 折線圖：直線連接（不平滑插值，維持健康紀錄真實性）、柔和下方漸層面積、含底色環圓點、
 * 觸控／拖曳虛線指示線與防超界氣泡（互動與視覺模式參考 android/compose-samples JetLagged, Apache-2.0）。
 */
@Composable
private fun TrendChart(
    points: List<HealthRecord>,
    zone: ZoneId,
    band: Pair<Double, Double>?,
    unit: String,
    decimals: Int,
    accent: Color,
) {
    val bandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val bandBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val dark = isSystemInDarkTheme()
    val lineColor = if (dark) accent else accent
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val ringColor = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 10.sp, color = textColor)
    val scale = remember(points, band) {
        OverviewMath.niceScale(
            minOf(points.minOf { it.value }, band?.first ?: Double.MAX_VALUE),
            maxOf(points.maxOf { it.value }, band?.second ?: -Double.MAX_VALUE),
        )
    }
    val description = "趨勢圖，${points.size} 筆，最新 ${fmtNumber(points.last().value, decimals)} $unit；點選或左右拖曳可查看每一筆"
    var sel by remember(points) { mutableStateOf<Int?>(null) }
    val bubbleBg = MaterialTheme.colorScheme.inverseSurface
    val bubbleText = MaterialTheme.colorScheme.inverseOnSurface
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    Canvas(
        Modifier.fillMaxWidth().height(190.dp)
            .semantics { contentDescription = description }
            .pointerInput(points) {
                detectTapGestures(onTap = { o -> sel = nearestIndex(points, o.x, size.width.toFloat(), 36.dp.toPx(), 10.dp.toPx()) })
            }
            .pointerInput(points) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> sel = nearestIndex(points, o.x, size.width.toFloat(), 36.dp.toPx(), 10.dp.toPx()) },
                    onHorizontalDrag = { change, _ -> sel = nearestIndex(points, change.position.x, size.width.toFloat(), 36.dp.toPx(), 10.dp.toPx()) },
                )
            },
    ) {
        val left = 36.dp.toPx()
        val right = 10.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = 22.dp.toPx()
        val w = (size.width - left - right).coerceAtLeast(1f)
        val h = (size.height - top - bottom).coerceAtLeast(1f)
        val t0 = points.first().measuredAt
        val t1 = points.last().measuredAt
        fun x(t: Long) = left + if (t1 == t0) w / 2 else (t - t0).toFloat() / (t1 - t0) * w
        fun y(v: Double) = top + h - ((v - scale.min) / (scale.max - scale.min)).toFloat() * h

        band?.let { (lo, hi) ->
            val yHi = y(hi)
            val yLo = y(lo)
            drawRect(bandColor, topLeft = Offset(left, yHi), size = Size(w, (yLo - yHi).coerceAtLeast(0f)))
            drawLine(bandBorder, Offset(left, yHi), Offset(left + w, yHi), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            drawLine(bandBorder, Offset(left, yLo), Offset(left + w, yLo), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        }
        scale.ticks.forEach { tick ->
            val ty = y(tick)
            drawLine(gridColor, Offset(left, ty), Offset(left + w, ty), strokeWidth = 1.dp.toPx())
            val tickDecimals = if (scale.ticks.any { abs(it - Math.round(it).toDouble()) > 1e-9 }) 1 else 0
            val text = fmtNumber(tick, tickDecimals)
            val m = measurer.measure(text, label)
            drawText(m, topLeft = Offset((left - 6.dp.toPx() - m.size.width).coerceAtLeast(0f), ty - m.size.height / 2f))
        }
        listOf(t0, t1).distinct().forEachIndexed { i, t ->
            val text = monthDay.format(Instant.ofEpochMilli(t).atZone(zone))
            val m = measurer.measure(text, label)
            val tx = if (i == 0) left else (left + w - m.size.width).coerceAtLeast(left)
            drawText(m, topLeft = Offset(tx, size.height - m.size.height))
        }
        // 折線下方柔和漸層填滿
        if (points.size >= 2) {
            val fill = Path().apply {
                moveTo(x(points.first().measuredAt), top + h)
                points.forEach { p -> lineTo(x(p.measuredAt), y(p.value)) }
                lineTo(x(points.last().measuredAt), top + h)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0.0f)),
                    startY = top,
                    endY = top + h,
                ),
            )
        }
        for (i in 1 until points.size) {
            drawLine(
                lineColor,
                Offset(x(points[i - 1].measuredAt), y(points[i - 1].value)),
                Offset(x(points[i].measuredAt), y(points[i].value)),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        points.forEach { p ->
            val center = Offset(x(p.measuredAt), y(p.value))
            drawCircle(ringColor, radius = 5.5.dp.toPx(), center = center)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = center)
        }
        val last = points.last()
        val picked = sel?.let { points.getOrNull(it) }
        if (picked == null) {
            val lastText = measurer.measure(fmtNumber(last.value, decimals), TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textColor))
            val maxX = maxOf(left, left + w - lastText.size.width)
            drawText(
                lastText,
                topLeft = Offset(
                    (x(last.measuredAt) - lastText.size.width / 2f).coerceIn(left, maxX),
                    (y(last.value) - lastText.size.height - 8.dp.toPx()).coerceAtLeast(0f),
                ),
            )
        } else {
            val px = x(picked.measuredAt)
            val py = y(picked.value)
            drawLine(lineColor.copy(alpha = 0.55f), Offset(px, top), Offset(px, top + h), strokeWidth = 1.2.dp.toPx(), pathEffect = dash)
            drawCircle(ringColor, radius = 8.dp.toPx(), center = Offset(px, py))
            drawCircle(lineColor, radius = 5.5.dp.toPx(), center = Offset(px, py))
            val ctxSuffix = picked.context?.let { " · ${it.label}" }.orEmpty()
            val text = "${fmtNumber(picked.value, decimals)} $unit$ctxSuffix\n" + bubbleTime.format(Instant.ofEpochMilli(picked.measuredAt).atZone(zone))
            val m = measurer.measure(text, TextStyle(fontSize = 11.sp, color = bubbleText))
            val padX = 9.dp.toPx()
            val padY = 6.dp.toPx()
            val bw = m.size.width + padX * 2
            val bh = m.size.height + padY * 2
            val maxBx = maxOf(left, left + w - bw)
            val bx = (px - bw / 2).coerceIn(left, maxBx)
            val by = if (py - bh - 12.dp.toPx() >= 0f) py - bh - 12.dp.toPx() else (py + 12.dp.toPx()).coerceAtMost(size.height - bh)
            drawRoundRect(bubbleBg, topLeft = Offset(bx, by), size = Size(bw, bh), cornerRadius = CornerRadius(10.dp.toPx()))
            drawText(m, topLeft = Offset(bx + padX, by + padY))
        }
    }
}
