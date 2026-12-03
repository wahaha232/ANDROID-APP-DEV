package com.startinsnow.gpstracker.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.analysis.Split
import com.startinsnow.gpstracker.core.analysis.SplitsAnalysis
import com.startinsnow.gpstracker.core.analysis.TimeBreakdown
import com.startinsnow.gpstracker.ui.components.formatDuration

private const val MAX_ROWS = 100

private fun pace(secPerKm: Double): String {
    val total = Math.round(secPerKm).toInt()
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun TwoColumnLine(label: String, value: String, sub: String? = null) {
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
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

/** 每公里分段的一列：左邊「第 N 公里」，右邊「配速 ・ 時速」，單行顯示且防擠壓。 */
@Composable
private fun SplitRow(label: String, paceText: String, kmhText: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "$paceText ・ $kmhText",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** 詳情頁的「時間分析」（經過／活動／移動／暫停／停等）與「每公里分段」。 */
@Composable
fun TimeAndSplitsCard(breakdown: TimeBreakdown, distanceKm: Double, splits: List<Split>) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.time_title), style = MaterialTheme.typography.titleMedium)
            fun ms(sec: Double) = formatDuration((sec * 1000).toLong())
            TwoColumnLine(stringResource(R.string.time_elapsed), ms(breakdown.elapsedSec))
            TwoColumnLine(stringResource(R.string.time_active), ms(breakdown.activeSec))
            if (breakdown.movingSec > 0) {
                TwoColumnLine(
                    stringResource(R.string.time_moving),
                    ms(breakdown.movingSec),
                    stringResource(R.string.time_moving_speed, "%.1f".format(distanceKm / (breakdown.movingSec / 3600.0)))
                )
            }
            if (breakdown.pausedSec >= 1) TwoColumnLine(stringResource(R.string.time_paused), ms(breakdown.pausedSec))
            if (breakdown.movingSec > 0 && breakdown.stoppedSec >= 1) {
                TwoColumnLine(stringResource(R.string.time_stopped), ms(breakdown.stoppedSec))
            }

            if (splits.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                val extremes = SplitsAnalysis.fastestAndSlowest(splits)
                var expanded by rememberSaveable { mutableStateOf(false) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { expanded = !expanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.splits_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.splits_count, splits.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                val shown = when {
                    expanded -> splits.take(MAX_ROWS)
                    extremes != null -> listOf(extremes.first, extremes.second).sortedBy { it.index }
                    else -> splits.take(3)
                }
                shown.forEach { s ->
                    val tag = when {
                        extremes != null && s.index == extremes.first.index && !s.partial -> " ⚡"
                        extremes != null && s.index == extremes.second.index && !s.partial -> " 🐢"
                        else -> ""
                    }
                    val label = if (s.partial) {
                        stringResource(R.string.splits_partial, "%.2f".format(s.distanceMeters / 1000.0))
                    } else {
                        stringResource(R.string.splits_km, s.index)
                    }
                    SplitRow(label + tag, pace(s.paceSecPerKm) + " /km", "%.1f km/h".format(s.avgKmh))
                }
                if (expanded && splits.size > MAX_ROWS) {
                    Text(
                        stringResource(R.string.splits_truncated_hint, MAX_ROWS),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (expanded || extremes != null) {
                    Text(
                        stringResource(R.string.splits_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
