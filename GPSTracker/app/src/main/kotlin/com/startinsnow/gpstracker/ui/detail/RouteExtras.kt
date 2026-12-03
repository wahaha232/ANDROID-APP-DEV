package com.startinsnow.gpstracker.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.analysis.ColorMode
import com.startinsnow.gpstracker.core.analysis.HighlightKind
import com.startinsnow.gpstracker.core.analysis.RouteAnalysis
import com.startinsnow.gpstracker.core.analysis.RouteHighlight
import com.startinsnow.gpstracker.ui.components.formatDuration

/** 詳情頁的「路線顏色（單色／速度／海拔）」切換卡，含漸層色階條對照。 */
@Composable
fun RouteColorCard(
    colorMode: ColorMode,
    speedAvailable: Boolean,
    altitudeAvailable: Boolean,
    legendText: String?,
    onColorMode: (ColorMode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!speedAvailable && !altitudeAvailable) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.route_color_title), style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = colorMode == ColorMode.NONE,
                    onClick = { onColorMode(ColorMode.NONE) },
                    label = { Text(stringResource(R.string.route_color_none)) }
                )
                if (speedAvailable) {
                    FilterChip(
                        selected = colorMode == ColorMode.SPEED,
                        onClick = { onColorMode(ColorMode.SPEED) },
                        label = { Text(stringResource(R.string.route_color_speed)) }
                    )
                }
                if (altitudeAvailable) {
                    FilterChip(
                        selected = colorMode == ColorMode.ALTITUDE,
                        onClick = { onColorMode(ColorMode.ALTITUDE) },
                        label = { Text(stringResource(R.string.route_color_altitude)) }
                    )
                }
            }
            if (colorMode != ColorMode.NONE) {
                val rampColors = remember(colorMode) {
                    List(11) { i ->
                        Color(android.graphics.Color.parseColor(RouteAnalysis.rampColor(colorMode, i / 10.0)))
                    }
                }
                Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(rampColors),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
            if (legendText != null) {
                Text(
                    legendText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 詳情頁的「活動亮點」卡片：點擊會自動將畫面捲回地圖並聚焦到該點。 */
@Composable
fun HighlightsCard(
    highlights: List<RouteHighlight>,
    onHighlight: (RouteHighlight) -> Unit,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty()) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.hl_title), style = MaterialTheme.typography.titleMedium)
            highlights.forEach { h ->
                val label = when (h.kind) {
                    HighlightKind.MAX_ALTITUDE -> stringResource(R.string.hl_max_altitude)
                    HighlightKind.BIGGEST_CLIMB -> stringResource(R.string.hl_climb)
                    HighlightKind.MAX_SPEED -> stringResource(R.string.hl_max_speed)
                }
                val value = when (h.kind) {
                    HighlightKind.MAX_ALTITUDE -> "%.0f m".format(h.value)
                    HighlightKind.BIGGEST_CLIMB -> "+%.0f m".format(h.value)
                    HighlightKind.MAX_SPEED -> "%.1f km/h".format(h.value)
                }
                TextButton(onClick = { onHighlight(h) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (h.elapsedMs > 0) {
                                Text(
                                    stringResource(R.string.hl_time_fmt, formatDuration(h.elapsedMs)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            value,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.hl_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
