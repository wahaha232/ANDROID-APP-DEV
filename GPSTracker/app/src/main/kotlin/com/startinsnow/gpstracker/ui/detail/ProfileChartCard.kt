package com.startinsnow.gpstracker.ui.detail

import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.analysis.ProfileSeries
import kotlin.math.roundToInt

/**
 * 軌跡詳情的「剖面圖」：海拔或速度隨路程變化的折線與面積圖。
 * 含 Y 軸刻度標籤、無障礙語意與拖曳進度百分比回饋；只攔截水平拖曳，不干擾頁面上下捲動。
 */
@Composable
fun ProfileChartCard(altitude: DoubleArray?, speedKmh: DoubleArray?, modifier: Modifier = Modifier) {
    if (altitude == null && speedKmh == null) return
    var showSpeed by remember { mutableStateOf(altitude == null) }
    val raw = if (showSpeed) speedKmh else altitude
    val data = remember(raw) { raw?.let { ProfileSeries.bucketMean(it, MAX_CHART_POINTS) } } ?: return
    var marker by remember(showSpeed) { mutableStateOf<Float?>(null) }

    val low = data.min()
    val high = data.max()
    val mid = (low + high) / 2.0
    val context = LocalContext.current
    fun format(value: Double) = if (showSpeed) {
        context.getString(R.string.detail_profile_speed_value, value)
    } else {
        context.getString(R.string.detail_profile_altitude_value, value)
    }

    val rangeText = context.getString(R.string.detail_profile_range, format(low), format(high))
    val modeName = stringResource(if (showSpeed) R.string.detail_profile_speed else R.string.detail_profile_altitude)
    val chartDesc = stringResource(R.string.detail_chart_desc, modeName, rangeText)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.detail_profile_title), style = MaterialTheme.typography.titleMedium)
            if (altitude != null && speedKmh != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showSpeed,
                        onClick = { showSpeed = false },
                        label = { Text(stringResource(R.string.detail_profile_altitude)) }
                    )
                    FilterChip(
                        selected = showSpeed,
                        onClick = { showSpeed = true },
                        label = { Text(stringResource(R.string.detail_profile_speed)) }
                    )
                }
            }
            val readout = marker?.let { f ->
                val pct = (f * 100f).roundToInt()
                "$pct% ・ ${format(data[ProfileSeries.indexAt(f, data.size)])}"
            } ?: rangeText
            Text(readout, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)

            val line = MaterialTheme.colorScheme.primary
            val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            val labelArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
            val labelTextPx = with(LocalDensity.current) { 10.dp.toPx() }
            val highLabel = format(high)
            val midLabel = format(mid)
            val lowLabel = format(low)

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .semantics { contentDescription = chartDesc }
                    .pointerInput(data) {
                        detectHorizontalDragGestures(
                            onDragStart = { marker = (it.x / size.width).coerceIn(0f, 1f) },
                            onHorizontalDrag = { change, _ -> marker = (change.position.x / size.width).coerceIn(0f, 1f) },
                            onDragEnd = { marker = null },
                            onDragCancel = { marker = null }
                        )
                    }
                    .pointerInput(data) {
                        detectTapGestures(onPress = {
                            marker = (it.x / size.width).coerceIn(0f, 1f)
                            tryAwaitRelease()
                            marker = null
                        })
                    }
            ) {
                val w = size.width
                val h = size.height
                val top = h * 0.12f
                val usable = h * 0.78f
                fun x(i: Int) = if (data.size <= 1) 0f else w * i / (data.size - 1)
                fun y(v: Double) = top + usable * (1f - ProfileSeries.normalized(v, low, high))

                val paint = Paint().apply {
                    isAntiAlias = true
                    color = labelArgb
                    textSize = labelTextPx
                }

                // 背景格線與 Y 軸刻度（高、中、低）
                val labels = listOf(highLabel, midLabel, lowLabel)
                for (k in 0..2) {
                    val gy = top + usable * k / 2f
                    drawLine(grid, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
                    drawContext.canvas.nativeCanvas.drawText(
                        labels[k],
                        2.dp.toPx(),
                        gy - 3.dp.toPx(),
                        paint
                    )
                }

                val path = Path().apply {
                    moveTo(x(0), y(data[0]))
                    for (i in 1 until data.size) lineTo(x(i), y(data[i]))
                }
                val area = Path().apply {
                    addPath(path)
                    lineTo(x(data.size - 1), top + usable)
                    lineTo(x(0), top + usable)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.30f), Color.Transparent)))
                drawPath(path, line, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))

                marker?.let { f ->
                    val i = ProfileSeries.indexAt(f, data.size)
                    drawLine(line.copy(alpha = 0.65f), Offset(x(i), top), Offset(x(i), top + usable), strokeWidth = 1.2.dp.toPx())
                    drawCircle(Color.White, radius = 6.5.dp.toPx(), center = Offset(x(i), y(data[i])))
                    drawCircle(line, radius = 4.5.dp.toPx(), center = Offset(x(i), y(data[i])))
                }
            }
            Text(
                stringResource(R.string.detail_profile_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private const val MAX_CHART_POINTS = 240
