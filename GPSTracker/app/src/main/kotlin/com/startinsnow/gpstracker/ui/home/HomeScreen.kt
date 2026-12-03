package com.startinsnow.gpstracker.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.model.TrackStatus
import com.startinsnow.gpstracker.data.db.TrackEntity
import com.startinsnow.gpstracker.export.BaseMapType
import com.startinsnow.gpstracker.service.RecordingUiState
import com.startinsnow.gpstracker.ui.components.EmptyState
import com.startinsnow.gpstracker.ui.components.InfoBanner
import com.startinsnow.gpstracker.ui.components.SectionHeader
import com.startinsnow.gpstracker.ui.components.formatDuration
import com.startinsnow.gpstracker.ui.components.formatDurationShort
import com.startinsnow.gpstracker.ui.components.modeLabelRes
import com.startinsnow.gpstracker.ui.components.openAppSettings
import com.startinsnow.gpstracker.ui.map.GpsMapController
import com.startinsnow.gpstracker.ui.map.GpsMapView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun locationPermissionGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun HomeScreen(
    onStartRecording: () -> Unit,
    onResumeRecording: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTrack: (String) -> Unit,
    onOpenRecap: () -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.recordingState.collectAsStateWithLifecycle()
    val tracksOrNull by viewModel.recentTracks.collectAsStateWithLifecycle()
    val tracksLoaded = tracksOrNull != null
    val tracks = tracksOrNull ?: emptyList()
    val pendingRecovery by viewModel.pendingRecovery.collectAsStateWithLifecycle()
    val todaySteps by viewModel.todaySteps.collectAsStateWithLifecycle()
    val stepsSyncMessage by viewModel.stepsSyncMessage.collectAsStateWithLifecycle()
    val deletedOnWeb by viewModel.deletedOnWeb.collectAsStateWithLifecycle()
    val homeLocation by viewModel.homeLocation.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var hasLocationPermission by remember { mutableStateOf(locationPermissionGranted(context)) }
    var askedLocationPermission by rememberSaveable { mutableStateOf(false) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasLocationPermission = locationPermissionGranted(context)
        viewModel.refreshHomeLocation()
    }
    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            viewModel.refreshHomeLocation()
        } else if (!askedLocationPermission) {
            askedLocationPermission = true
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = locationPermissionGranted(context)
                hasLocationPermission = granted
                if (granted) viewModel.refreshHomeLocation()
                viewModel.refreshTodaySteps()
                viewModel.checkDeletedOnWeb()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isActive = state.status == TrackStatus.RECORDING || state.status == TrackStatus.PAUSED
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "GPS Tracker",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 核心儀表卡：第一眼掌握定位／記錄狀態
            item { StatusHero(state = state, isActive = isActive) }

            // 2. 首屏主行動區：「開始記錄」與「回顧統計」觸手可及
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartRecording,
                        modifier = Modifier.weight(1.45f).height(54.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            if (isActive) Icons.Filled.PlayArrow else Icons.Filled.MyLocation,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isActive) stringResource(R.string.home_001) else stringResource(R.string.home_002),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenRecap,
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Filled.BarChart, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.home_recap),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3. 重要異常或待處理提示（接續紀錄／網站已刪／錯誤訊息）
            pendingRecovery?.let { candidate ->
                item {
                    RecoveryCard(
                        candidate = candidate,
                        onResume = { onResumeRecording(candidate.trackId) },
                        onAbandon = { viewModel.abandonPendingRecovery() }
                    )
                }
            }

            if (deletedOnWeb.isNotEmpty()) {
                item {
                    DeletedOnWebCard(
                        tracks = deletedOnWeb,
                        onRemove = { viewModel.removeDeletedOnWebLocally() },
                        onKeep = { viewModel.keepDeletedOnWebLocally() }
                    )
                }
            }

            item {
                val message = state.message
                var lastMessage by remember { mutableStateOf("") }
                LaunchedEffect(message) { if (message != null) lastMessage = message }
                AnimatedVisibility(
                    visible = message != null,
                    enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
                ) {
                    InfoBanner(
                        text = message ?: lastMessage,
                        color = MaterialTheme.colorScheme.error,
                        icon = Icons.Filled.ErrorOutline,
                        onDismiss = { com.startinsnow.gpstracker.service.TrackingStateHolder.clearMessage() }
                    )
                }
            }

            // 4. 目前位置地圖預覽（預設不攔截外層捲動，並提供重定位與權限設定出口）
            item {
                CurrentLocationCard(
                    state = homeLocation,
                    hasPermission = hasLocationPermission,
                    baseMapType = settings.baseMapType,
                    onRequestPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                    onOpenSettings = { openAppSettings(context) },
                    onRecenter = { viewModel.refreshHomeLocation() }
                )
            }

            // 5. 今日步數（明細預設收合）
            item {
                TodayStepsCard(
                    state = todaySteps,
                    onRefresh = { viewModel.refreshTodaySteps(forceDiscover = true) },
                    syncMessage = stepsSyncMessage,
                    onSyncToWeb = { viewModel.syncStepsToWeb() }
                )
            }

            // 6. 最近紀錄
            item {
                SectionHeader(
                    title = stringResource(R.string.home_003),
                    actionText = if (tracks.isNotEmpty()) stringResource(R.string.home_004) else null,
                    onAction = onOpenHistory
                )
            }

            if (!tracksLoaded) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }
            } else if (tracks.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Map,
                        title = stringResource(R.string.home_005),
                        subtitle = stringResource(R.string.home_006)
                    )
                }
            } else {
                items(tracks.take(3), key = { it.trackId }) { track ->
                    RecentTrackRow(track = track, dateFormat = dateFormat, onClick = { onOpenTrack(track.trackId) })
                }
            }
        }
    }
}

/** 首頁「目前位置」預覽地圖：不攔截外層捲動，並支援重新定位與權限設定出口。 */
@Composable
private fun CurrentLocationCard(
    state: HomeLocationState,
    hasPermission: Boolean,
    baseMapType: BaseMapType,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onRecenter: () -> Unit
) {
    var mapController by remember { mutableStateOf<GpsMapController?>(null) }
    val location = state as? HomeLocationState.Available

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(200.dp)) {
            androidx.compose.runtime.key(baseMapType) {
                GpsMapView(
                    modifier = Modifier.fillMaxSize(),
                    baseMapType = baseMapType,
                    interactive = false
                ) { controller -> mapController = controller }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.MyLocation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.home_current_location_title),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (hasPermission) {
                FilledTonalIconButton(
                    onClick = {
                        if (location != null) {
                            mapController?.showCurrentLocation(location.latitude, location.longitude)
                        }
                        onRecenter()
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(48.dp)
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_recenter)
                    )
                }
            }

            LaunchedEffect(location, mapController) {
                if (location != null) {
                    mapController?.showCurrentLocation(location.latitude, location.longitude)
                }
            }

            if (!hasPermission) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.home_location_permission),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestPermission) {
                            Text(stringResource(R.string.home_location_allow))
                        }
                        OutlinedButton(onClick = onOpenSettings) {
                            Text(stringResource(R.string.action_open_settings))
                        }
                    }
                }
            } else if (location == null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        stringResource(
                            if (state is HomeLocationState.Unavailable) R.string.home_location_unavailable
                            else R.string.home_location_locating
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (state is HomeLocationState.Unavailable) {
                        TextButton(
                            onClick = onRecenter,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusHero(state: RecordingUiState, isActive: Boolean) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val startColor = if (isDark) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary
    val endColor = if (isDark) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondary
    val fg = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary
    val fgMuted = fg.copy(alpha = 0.82f)
    val gradient = remember(startColor, endColor) {
        Brush.linearGradient(listOf(startColor, endColor))
    }

    val animatedKm by animateFloatAsState(
        targetValue = (state.distanceMeters / 1000.0).toFloat(),
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "homeDistanceKm"
    )
    val animatedSpeed by animateFloatAsState(
        targetValue = state.currentSpeedKmh.toFloat(),
        animationSpec = tween(400, easing = FastOutSlowInEasing),
        label = "homeSpeedKmh"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .animateContentSize()
            .background(gradient)
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (state.hasFix) fg else fg.copy(alpha = 0.42f))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.accuracyLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "${state.movementMode.emoji} ${stringResource(modeLabelRes(state.movementMode))}",
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isActive) {
                Column {
                    Text(
                        "%.2f".format(animatedKm),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1
                    )
                    Text(
                        stringResource(R.string.home_007) + if (state.isAutoPaused) stringResource(R.string.home_008) else stringResource(R.string.home_009),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgMuted
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroStat(formatDuration(state.durationMs), stringResource(R.string.home_010), fg, Modifier.weight(1f))
                    HeroStat("%.1f".format(animatedSpeed), "km/h", fg, Modifier.weight(1f))
                    HeroStat("%,d".format(state.stepCount), stringResource(R.string.settings_019), fg, Modifier.weight(1f))
                }
            } else {
                Column {
                    Text(stringResource(R.string.home_011), style = MaterialTheme.typography.headlineMedium, color = fg)
                    Text(
                        stringResource(R.string.home_012),
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgMuted
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroStat(state.pointCount.toString(), stringResource(R.string.home_013), fg, Modifier.weight(1f))
                    HeroStat(
                        if (state.hasFix) stringResource(R.string.home_014) else stringResource(R.string.home_015),
                        stringResource(R.string.home_016),
                        fg,
                        Modifier.weight(1f)
                    )
                    HeroStat(
                        if (state.isStepSensorAvailable) stringResource(R.string.home_017) else stringResource(R.string.home_018),
                        stringResource(R.string.home_019),
                        fg,
                        Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = color.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecoveryCard(
    candidate: com.startinsnow.gpstracker.service.TrackingStateHolder.RecoveryCandidate,
    onResume: () -> Unit,
    onAbandon: () -> Unit
) {
    val dateText = remember(candidate.startTimeMs) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(candidate.startTimeMs))
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.home_020),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                stringResource(R.string.home_021, dateText, candidate.pointCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Button(onClick = onResume, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.home_022)) }
            OutlinedButton(onClick = onAbandon, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.home_023)) }
        }
    }
}

@Composable
private fun RecentTrackRow(
    track: TrackEntity,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center
            ) {
                Text(track.dominantMode.emoji, fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${dateFormat.format(Date(track.startTimeMs))} ・ ${stringResource(modeLabelRes(track.dominantMode))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "%.2f km ・ %s".format(track.distanceMeters / 1000.0, formatDurationShort(track.durationMs)),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
