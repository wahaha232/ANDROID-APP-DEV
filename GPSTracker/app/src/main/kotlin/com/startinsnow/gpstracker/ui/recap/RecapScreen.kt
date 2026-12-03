package com.startinsnow.gpstracker.ui.recap

import android.app.Application
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.GpsTrackerApplication
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.analysis.RecapCalculator
import com.startinsnow.gpstracker.core.analysis.RecapResult
import com.startinsnow.gpstracker.core.analysis.TrackSummary
import com.startinsnow.gpstracker.core.model.MovementMode
import com.startinsnow.gpstracker.core.model.TrackStatus
import com.startinsnow.gpstracker.ui.components.EmptyState
import com.startinsnow.gpstracker.ui.components.formatDuration
import com.startinsnow.gpstracker.ui.components.modeLabelRes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** 活動回顧的資料：已結束的活動摘要（null = 載入中，避免閃現空狀態）。 */
class RecapViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<GpsTrackerApplication>()

    val tracks: StateFlow<List<TrackSummary>?> = app.trackRepository.observeTracks()
        .map { list ->
            list.filter { it.status == TrackStatus.FINISHED }.map {
                TrackSummary(
                    trackId = it.trackId, startTimeMs = it.startTimeMs, distanceMeters = it.distanceMeters,
                    durationMs = it.durationMs, ascentMeters = it.totalAscentMeters, steps = it.stepCount,
                    maxSpeedMps = it.maxSpeedMps, mode = it.dominantMode.name
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun RecapScreen(
    onBack: () -> Unit,
    onOpenTrack: (String) -> Unit = {},
    viewModel: RecapViewModel = viewModel()
) {
    val tracksOrNull by viewModel.tracks.collectAsStateWithLifecycle()
    val tracks = tracksOrNull ?: emptyList()
    val years = remember(tracks) { RecapCalculator.years(tracks) }
    var pickedYear by rememberSaveable { mutableIntStateOf(0) }
    var month by rememberSaveable { mutableIntStateOf(0) }
    val year = if (pickedYear in years) pickedYear else (years.firstOrNull { it == LocalDate.now().year } ?: years.firstOrNull())
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.recap_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (tracksOrNull == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 2.5.dp)
            }
            return@Scaffold
        }

        val result = remember(tracks, year, month) {
            if (year != null) RecapCalculator.compute(tracks, year, month) else null
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = navBarBottom + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (year == null || result == null) {
                item {
                    EmptyState(
                        icon = Icons.Filled.BarChart,
                        title = stringResource(R.string.recap_empty_title),
                        subtitle = stringResource(R.string.recap_empty_sub)
                    )
                }
                return@LazyColumn
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(years) { y ->
                        FilterChip(
                            selected = y == year,
                            onClick = { pickedYear = y },
                            label = { Text(stringResource(R.string.recap_year_fmt, y)) }
                        )
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0..12).toList()) { m ->
                        FilterChip(
                            selected = m == month,
                            onClick = { month = m },
                            label = {
                                Text(
                                    if (m == 0) stringResource(R.string.recap_all_year)
                                    else stringResource(R.string.recap_month_fmt, m)
                                )
                            }
                        )
                    }
                }
            }
            if (result.totals.count == 0) {
                item {
                    EmptyState(
                        icon = Icons.Filled.BarChart,
                        title = stringResource(R.string.recap_empty_title),
                        subtitle = stringResource(R.string.recap_empty_sub)
                    )
                }
            } else {
                item { StatsCard(result) }
                item { ChartCard(result) }
                item { ModesCard(result) }
                item { HighlightsCard(result, onOpenTrack) }
                item { TopCard(result, onOpenTrack) }
            }
        }
    }
}

private fun fmt1(v: Double) = "%,.1f".format(v)

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun Line(
    label: String,
    value: String,
    sub: String? = null,
    onClick: (() -> Unit)? = null
) {
    val baseModifier = Modifier.fillMaxWidth().let {
        if (onClick != null) it.clickable(onClick = onClick).padding(vertical = 4.dp) else it
    }
    Column(modifier = baseModifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                if (onClick != null) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (sub != null) {
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 與上一期比較；上一期沒有活動時只說沒有，不顯示百分比。 */
@Composable
private fun deltaText(cur: Double, prev: Double, unit: String, prevLabel: String): String {
    if (prev <= 0.0) return stringResource(R.string.recap_prev_none, prevLabel)
    val diff = cur - prev
    val sign = if (diff > 0) "+" else if (diff < 0) "−" else ""
    val pct = Math.abs(Math.round(diff / prev * 100))
    return stringResource(R.string.recap_prev_delta, prevLabel, sign + fmt1(abs(diff)) + unit, "$sign$pct%")
}

@Composable
private fun StatsCard(r: RecapResult) {
    val t = r.totals
    val prevLabel = if (r.month == 0) stringResource(R.string.recap_year_fmt, r.previousYear) else stringResource(R.string.recap_month_fmt, r.previousMonth)
    SectionCard(stringResource(R.string.recap_title)) {
        Line(stringResource(R.string.recap_km), "${fmt1(t.km)} km", deltaText(t.km, r.previous.km, " km", prevLabel))
        Line(stringResource(R.string.recap_count), "${t.count}", deltaText(t.count.toDouble(), r.previous.count.toDouble(), "", prevLabel))
        Line(stringResource(R.string.recap_active_days), "${t.activeDays}", if (r.streakDays > 1) stringResource(R.string.recap_streak, r.streakDays) else null)
        Line(stringResource(R.string.recap_duration), formatDuration(t.durationMs))
        if (t.ascentMeters > 0) Line(stringResource(R.string.recap_ascent), "%,.0f m".format(t.ascentMeters))
        if (t.steps > 0) Line(stringResource(R.string.recap_steps), "%,d".format(t.steps))
    }
}

/** 以 Canvas 繪製的互動長條圖：支援點擊檢視精確數值、精準對齊 X 軸標籤不裁切。 */
@Composable
private fun ChartCard(r: RecapResult) {
    val max = r.buckets.maxOfOrNull { it.km } ?: 0.0
    val progress = remember { Animatable(0f) }
    var selectedIdx by remember(r.year, r.month) { mutableStateOf<Int?>(null) }

    LaunchedEffect(r.year, r.month) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(550))
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val peakColor = MaterialTheme.colorScheme.secondary
    val selectedColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val density = LocalDensity.current
    val labelTextSizePx = with(density) { 10.dp.toPx() }
    val chartDesc = stringResource(R.string.recap_chart_desc, "${fmt1(max)} km")

    SectionCard(stringResource(if (r.month == 0) R.string.recap_chart_month else R.string.recap_chart_day)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (max > 0) {
                Text(
                    stringResource(R.string.recap_chart_max, "%,.1f".format(max)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            selectedIdx?.let { idx ->
                r.buckets.getOrNull(idx)?.let { b ->
                    val unitLabel = if (r.month == 0) stringResource(R.string.recap_month_fmt, b.label) else "${b.label} 日"
                    Text(
                        "$unitLabel：${fmt1(b.km)} km",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        val count = r.buckets.size.coerceAtLeast(1)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(166.dp)
                .semantics { contentDescription = chartDesc }
                .pointerInput(r.year, r.month, count) {
                    detectTapGestures { offset ->
                        val slot = size.width.toFloat() / count
                        val idx = (offset.x / slot).toInt().coerceIn(0, count - 1)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                }
        ) {
            val axisAreaHeight = 24.dp.toPx()
            val chartHeight = (size.height - axisAreaHeight).coerceAtLeast(1f)
            // 水平輔助格線（0%、50%、100%）
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = chartHeight * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (frac == 1f) 1.5.dp.toPx() else 1.dp.toPx()
                )
            }

            val slotW = size.width / count
            val gap = (slotW * 0.22f).coerceIn(1.5.dp.toPx(), 6.dp.toPx())
            val barW = (slotW - gap).coerceAtLeast(2f)
            val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

            val paint = Paint().apply {
                isAntiAlias = true
                color = labelColor
                textSize = labelTextSizePx
                textAlign = Paint.Align.CENTER
            }

            r.buckets.forEachIndexed { idx, b ->
                val x = idx * slotW + gap / 2f
                val frac = if (max > 0) (b.km / max).toFloat() else 0f
                val animFrac = (frac * progress.value).coerceIn(0f, 1f)
                if (b.km > 0 && animFrac > 0f) {
                    val barH = (chartHeight * animFrac).coerceAtLeast(2.dp.toPx())
                    val color = when {
                        selectedIdx == idx -> selectedColor
                        b.km == max -> peakColor
                        else -> primaryColor
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, chartHeight - barH),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }

                // 繪製 X 軸標籤：全年標 1..12（窄螢幕也不截斷）；單月標 1, 5, 10, 15, 20, 25, 30
                val showLabel = r.month == 0 || b.label == 1 || b.label % 5 == 0
                if (showLabel) {
                    val cx = idx * slotW + slotW / 2f
                    drawContext.canvas.nativeCanvas.drawText(
                        b.label.toString(),
                        cx,
                        chartHeight + 16.dp.toPx(),
                        paint
                    )
                }
            }
        }
    }
}

private fun modeOf(name: String) = runCatching { MovementMode.valueOf(name) }.getOrDefault(MovementMode.UNKNOWN)

@Composable
private fun ModesCard(r: RecapResult) {
    SectionCard(stringResource(R.string.recap_modes)) {
        r.modes.forEach { m ->
            val mode = modeOf(m.mode)
            Line(
                "${mode.emoji} ${stringResource(modeLabelRes(mode))}",
                "${fmt1(m.km)} km",
                "${Math.round(m.percent)}% ・ ${m.count}"
            )
        }
    }
}

@Composable
private fun HighlightsCard(r: RecapResult, onOpenTrack: (String) -> Unit) {
    val df = remember { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()) }
    SectionCard(stringResource(R.string.recap_highlights)) {
        r.longest?.let {
            Line(
                stringResource(R.string.recap_longest),
                "${fmt1(it.distanceMeters / 1000)} km",
                df.format(Date(it.startTimeMs)),
                onClick = { onOpenTrack(it.trackId) }
            )
        }
        r.fastest?.let {
            Line(
                stringResource(R.string.recap_fastest),
                "${fmt1(it.maxSpeedMps * 3.6)} km/h",
                df.format(Date(it.startTimeMs)),
                onClick = { onOpenTrack(it.trackId) }
            )
        }
        r.busiestDay?.let {
            Line(
                stringResource(R.string.recap_busiest),
                "${fmt1(it.km)} km",
                it.date.toString().replace('-', '/') + " ・ ${it.count}"
            )
        }
        Text(
            stringResource(R.string.recap_speed_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TopCard(r: RecapResult, onOpenTrack: (String) -> Unit) {
    val df = remember { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()) }
    SectionCard(stringResource(R.string.recap_top)) {
        r.top.forEachIndexed { i, t ->
            Line(
                "${i + 1}. ${df.format(Date(t.startTimeMs))}",
                "${fmt1(t.distanceMeters / 1000)} km",
                onClick = { onOpenTrack(t.trackId) }
            )
        }
    }
}
