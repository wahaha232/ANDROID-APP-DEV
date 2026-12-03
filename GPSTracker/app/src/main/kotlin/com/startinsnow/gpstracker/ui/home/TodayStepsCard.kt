package com.startinsnow.gpstracker.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.data.prefs.StepSource
import com.startinsnow.gpstracker.sync.StepSourceTag

/** 今日步數（來自 Zepp Life／Google Fit，經 Health Connect）。各來源明細預設收合以保持首頁清爽。 */
@Composable
fun TodayStepsCard(
    state: TodaySteps,
    onRefresh: () -> Unit,
    syncMessage: String?,
    onSyncToWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    val isLoading = state is TodaySteps.Loading

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.today_steps_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSyncToWeb, enabled = !isLoading) {
                    Icon(
                        Icons.Filled.CloudUpload,
                        contentDescription = stringResource(R.string.today_steps_sync_button),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.today_steps_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            syncMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            when (state) {
                TodaySteps.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Hint(stringResource(R.string.today_steps_loading))
                }
                TodaySteps.SensorSource -> Hint(stringResource(R.string.today_steps_sensor_source))
                TodaySteps.Unavailable -> Hint(stringResource(R.string.today_steps_unavailable))
                TodaySteps.NoPermission -> Hint(stringResource(R.string.today_steps_no_permission))
                is TodaySteps.Error -> Text(
                    stringResource(R.string.today_steps_error, state.message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                is TodaySteps.Value -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "%,d".format(state.primary),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                stringResource(R.string.today_steps_source, stringResource(sourceLabel(state.source))),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { detailsExpanded = !detailsExpanded },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                stringResource(
                                    if (detailsExpanded) R.string.home_steps_details_hide else R.string.home_steps_details_show
                                ),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                if (detailsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (state.primary == 0L) Hint(stringResource(R.string.today_steps_no_data))

                    AnimatedVisibility(visible = detailsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                            Detail(stringResource(R.string.today_steps_row_zepp, state.zepp?.let { "%,d".format(it) } ?: "—"))
                            Detail(stringResource(R.string.today_steps_row_google, state.googleFit?.let { "%,d".format(it) } ?: "—"))
                            Detail(stringResource(R.string.today_steps_row_phone, state.phone?.let { "%,d".format(it) } ?: "—"))
                            state.others.forEach { (pkg, steps) ->
                                Detail(stringResource(R.string.today_steps_row_other, pkg, "%,d".format(steps)))
                            }
                            if (state.zepp == null && state.googleFit == null) Hint(stringResource(R.string.today_steps_zepp_missing))
                            state.total?.let { total ->
                                Detail(stringResource(R.string.today_steps_row_total, "%,d".format(total)))
                                Text(
                                    stringResource(R.string.today_steps_total_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun sourceLabel(source: StepSource): Int = when (source) {
    StepSource.ZEPP_LIFE -> StepSourceTag.labelRes(StepSourceTag.ZEPP_LIFE)
    StepSource.GOOGLE_FIT -> StepSourceTag.labelRes(StepSourceTag.GOOGLE_FIT)
    StepSource.DEVICE_SENSOR -> StepSourceTag.labelRes(StepSourceTag.SENSOR)
}
