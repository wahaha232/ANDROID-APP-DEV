package com.startinsnow.gpstracker.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.edits.TrackEdit
import com.startinsnow.gpstracker.core.model.MovementMode
import com.startinsnow.gpstracker.core.model.UploadStatus
import com.startinsnow.gpstracker.data.db.TrackEntity
import com.startinsnow.gpstracker.ui.components.EmptyState
import com.startinsnow.gpstracker.ui.components.StatusChip
import com.startinsnow.gpstracker.ui.components.formatDurationShort
import com.startinsnow.gpstracker.ui.components.modeLabelRes
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    onOpenTrack: (String) -> Unit,
    viewModel: HistoryViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val tracksOrNull by viewModel.tracks.collectAsStateWithLifecycle()
    val edits by viewModel.edits.collectAsStateWithLifecycle()
    val hasAnyTracks by viewModel.hasAnyTracks.collectAsStateWithLifecycle()
    val tracksLoaded = tracksOrNull != null
    val tracks = tracksOrNull ?: emptyList()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    var pendingDelete by remember { mutableStateOf<TrackEntity?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.history_001),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 搜尋標題或備註
            OutlinedTextField(
                value = filter.query,
                onValueChange = { viewModel.setQuery(it) },
                placeholder = { Text(stringResource(R.string.history_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear_filter))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filter.mode == null,
                        onClick = { viewModel.setModeFilter(null) },
                        label = { Text(stringResource(R.string.history_002)) }
                    )
                }
                items(MovementMode.entries) { mode ->
                    FilterChip(
                        selected = filter.mode == mode,
                        onClick = { viewModel.setModeFilter(if (filter.mode == mode) null else mode) },
                        label = { Text("${mode.emoji} ${stringResource(modeLabelRes(mode))}") }
                    )
                }
                item {
                    FilterChip(
                        selected = filter.onlyWithPhotos,
                        onClick = { viewModel.setOnlyWithPhotos(!filter.onlyWithPhotos) },
                        label = { Text(stringResource(R.string.history_003)) }
                    )
                }
            }

            when {
                !tracksLoaded -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 2.5.dp)
                            Text(
                                stringResource(R.string.history_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                tracks.isEmpty() && filter.isActive && hasAnyTracks -> {
                    EmptyState(
                        icon = Icons.Filled.SearchOff,
                        title = stringResource(R.string.history_filter_empty_title),
                        subtitle = stringResource(R.string.history_filter_empty_sub),
                        actionText = stringResource(R.string.action_clear_filter),
                        onAction = { viewModel.clearFilters() },
                        modifier = Modifier.weight(1f)
                    )
                }
                tracks.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Filled.History,
                        title = stringResource(R.string.history_004),
                        subtitle = stringResource(R.string.history_005),
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { HistorySummary(tracks) }
                        items(tracks, key = { it.trackId }) { track ->
                            SwipeableTrackRow(
                                track = track,
                                edit = edits[track.trackId],
                                dateFormat = dateFormat,
                                onClick = { onOpenTrack(track.trackId) },
                                onDeleteRequest = { pendingDelete = track }
                            )
                        }
                    }
                }
            }
        }

        pendingDelete?.let { track ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(stringResource(R.string.detail_033)) },
                text = { Text(stringResource(R.string.detail_034)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteTrack(track.trackId)
                            pendingDelete = null
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.history_deleted_toast))
                            }
                        }
                    ) {
                        Text(
                            stringResource(R.string.detail_035),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text(stringResource(R.string.detail_036))
                    }
                }
            )
        }
    }
}

/** 歷史清單上方的彙總卡：總里程、次數與步數，三欄均分避免大字體擠壓。 */
@Composable
private fun HistorySummary(tracks: List<TrackEntity>) {
    val totalKm = tracks.sumOf { it.distanceMeters } / 1000.0
    val totalSteps = tracks.sumOf { it.stepCount }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryStat(
                value = "%,.1f".format(totalKm),
                unit = "km",
                label = stringResource(R.string.history_summary_distance),
                modifier = Modifier.weight(1f)
            )
            SummaryStat(
                value = tracks.size.toString(),
                unit = stringResource(R.string.history_summary_count_unit),
                label = stringResource(R.string.history_summary_count),
                modifier = Modifier.weight(1f)
            )
            SummaryStat(
                value = "%,d".format(totalSteps),
                unit = "",
                label = stringResource(R.string.settings_019),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryStat(value: String, unit: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(3.dp))
                Text(
                    unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 可左滑刪除的紀錄列；僅滑動時顯示刪除底色，並提供無障礙 customAction。 */
@Composable
private fun SwipeableTrackRow(
    track: TrackEntity,
    edit: TrackEdit?,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val deleteLabel = stringResource(R.string.history_delete_action)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDeleteRequest()
            false
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDeleteRequest(); true })
        },
        backgroundContent = {
            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.detail_032),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    ) {
        TrackCard(
            track = track,
            edit = edit,
            dateFormat = dateFormat,
            onClick = onClick
        )
    }
}

@Composable
private fun TrackCard(
    track: TrackEntity,
    edit: TrackEdit?,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    val shownMode = edit?.mode?.let { m -> runCatching { MovementMode.valueOf(m) }.getOrNull() } ?: track.dominantMode
    val defaultTitle = stringResource(modeLabelRes(shownMode))
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clearAndSetSemantics {},
                        contentAlignment = Alignment.Center
                    ) {
                        Text(shownMode.emoji, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            dateFormat.format(Date(track.startTimeMs)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            edit?.title?.takeIf { it.isNotBlank() } ?: defaultTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                UploadBadge(track.uploadStatus)
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "%.2f".format(track.distanceMeters / 1000.0),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "km",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniStat(formatDurationShort(track.durationMs), stringResource(R.string.home_010), Modifier.weight(1f))
                MiniStat("%.1f".format(track.avgSpeedMps * 3.6), stringResource(R.string.history_006), Modifier.weight(1f))
                MiniStat("%,d".format(track.stepCount), stringResource(R.string.settings_019), Modifier.weight(1f))
                MiniStat(track.photoCount.toString(), stringResource(R.string.detail_016), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UploadBadge(status: UploadStatus) {
    val color: Color = when (status) {
        UploadStatus.NOT_UPLOADED -> MaterialTheme.colorScheme.onSurfaceVariant
        UploadStatus.UPLOADING -> MaterialTheme.colorScheme.tertiary
        UploadStatus.UPLOADED -> MaterialTheme.colorScheme.secondary
        UploadStatus.FAILED -> MaterialTheme.colorScheme.error
    }
    val text = when (status) {
        UploadStatus.NOT_UPLOADED -> stringResource(R.string.history_007)
        UploadStatus.UPLOADING -> stringResource(R.string.history_008)
        UploadStatus.UPLOADED -> stringResource(R.string.history_009)
        UploadStatus.FAILED -> stringResource(R.string.history_010)
    }
    StatusChip(text = text, color = color)
}
