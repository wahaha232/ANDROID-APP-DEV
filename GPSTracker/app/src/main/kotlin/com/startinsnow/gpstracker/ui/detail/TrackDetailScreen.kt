package com.startinsnow.gpstracker.ui.detail

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.startinsnow.gpstracker.GpsTrackerApplication
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.analysis.AnalysisPoint
import com.startinsnow.gpstracker.core.analysis.ColorMode
import com.startinsnow.gpstracker.core.analysis.RouteAnalysis
import com.startinsnow.gpstracker.core.analysis.SplitsAnalysis
import com.startinsnow.gpstracker.core.geo.RouteSimplifier
import com.startinsnow.gpstracker.core.metro.MetroGapEstimate
import com.startinsnow.gpstracker.core.model.MovementMode
import com.startinsnow.gpstracker.core.model.TrackStatus
import com.startinsnow.gpstracker.core.model.UploadStatus
import com.startinsnow.gpstracker.core.privacy.PrivacyZones
import com.startinsnow.gpstracker.data.db.PhotoEntity
import com.startinsnow.gpstracker.data.metro.MetroNetworkProvider
import com.startinsnow.gpstracker.data.prefs.AppSettings
import com.startinsnow.gpstracker.data.prefs.TrackEditsRepository
import com.startinsnow.gpstracker.export.TrackZipExporter
import com.startinsnow.gpstracker.sync.DriveSyncManager
import com.startinsnow.gpstracker.sync.GoogleAuthManager
import com.startinsnow.gpstracker.sync.StepSourceTag
import com.startinsnow.gpstracker.sync.TrackEditsSync
import com.startinsnow.gpstracker.sync.WebDashboardUploader
import com.startinsnow.gpstracker.ui.components.InfoBanner
import com.startinsnow.gpstracker.ui.components.MetricCard
import com.startinsnow.gpstracker.ui.components.formatDuration
import com.startinsnow.gpstracker.ui.components.modeLabelRes
import com.startinsnow.gpstracker.ui.map.GpsMapController
import com.startinsnow.gpstracker.ui.map.GpsMapView
import com.startinsnow.gpstracker.ui.share.ShareCardRenderer
import com.startinsnow.gpstracker.ui.share.ShareStat
import com.startinsnow.gpstracker.ui.share.ShareUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun isOnWifi(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork ?: return false
    val capabilities = cm.getNetworkCapabilities(network) ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}

private data class StatItem(
    val icon: ImageVector,
    val value: String,
    val label: String,
    val unit: String? = null
)

@Composable
fun TrackDetailScreen(trackId: String, onBack: () -> Unit, onOpenFlythrough: (String) -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as GpsTrackerApplication
    val viewModel: TrackDetailViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = TrackDetailViewModel.factory(app, trackId)
    )
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val track by viewModel.track.collectAsStateWithLifecycle()
    val points by viewModel.points.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val outages by viewModel.outages.collectAsStateWithLifecycle()
    val appSettings by app.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    var mapController by remember { mutableStateOf<GpsMapController?>(null) }
    var gapEstimates by remember { mutableStateOf<List<MetroGapEstimate>>(emptyList()) }
    LaunchedEffect(points) {
        gapEstimates = MetroNetworkProvider.estimateGaps(context, points)
    }

    val editsRepo = remember { TrackEditsRepository(context) }
    val allEdits by editsRepo.edits.collectAsStateWithLifecycle(emptyMap())
    val currentEdit = allEdits[trackId]
    var editStatus by remember { mutableStateOf<String?>(null) }

    var colorMode by remember { mutableStateOf(ColorMode.NONE) }
    val analysisPoints = remember(points) {
        points.filter { it.reliability == "TRUSTED" }.sortedBy { it.timestampMs }.map {
            AnalysisPoint(it.latitude, it.longitude, it.altitudeMeters, it.speedMps?.toDouble(), it.timestampMs)
        }
    }
    val speedAvailable = remember(analysisPoints) { RouteAnalysis.speedSeriesKmh(analysisPoints) != null }
    val altitudeAvailable = remember(analysisPoints) { RouteAnalysis.altitudeSeries(analysisPoints) != null }
    val routeHighlights = remember(analysisPoints) { RouteAnalysis.highlights(analysisPoints) }
    val kmSplits = remember(analysisPoints) { SplitsAnalysis.splits(analysisPoints) }
    val movingSec = remember(analysisPoints) { SplitsAnalysis.movingSeconds(analysisPoints) }

    var uploadStatusText by remember { mutableStateOf<String?>(null) }
    var stepSyncText by remember { mutableStateOf<String?>(null) }
    var isActionBusy by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

    val authManager = remember { GoogleAuthManager(context) }
    val driveSyncManager = remember { DriveSyncManager() }

    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (data == null) {
            uploadStatusText = context.getString(R.string.detail_001)
            return@rememberLauncherForActivityResult
        }
        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        scope.launch {
            val account = runCatching { task.result }.getOrNull()
            if (account == null) {
                uploadStatusText = context.getString(R.string.detail_002)
                return@launch
            }
            val currentSettings = app.settingsRepository.settings.first()
            if (currentSettings.wifiOnlySync && !isOnWifi(context)) {
                uploadStatusText = context.getString(R.string.detail_003)
                return@launch
            }
            isActionBusy = true
            try {
                uploadStatusText = context.getString(R.string.detail_004)
                val exportData = viewModel.buildExportData()
                if (exportData == null) {
                    uploadStatusText = context.getString(R.string.detail_005)
                    return@launch
                }
                val exportDir = withContext(Dispatchers.IO) { TrackZipExporter.buildExportDirectory(app.filesDir, exportData) }
                val drivePath = TrackZipExporter.relativeDrivePath(exportData.track.startTimeMs)
                app.trackRepository.setUploadStatus(trackId, UploadStatus.UPLOADING)
                val token = authManager.getAccessToken(account).getOrNull()
                if (token == null) {
                    uploadStatusText = context.getString(R.string.detail_006)
                    app.trackRepository.setUploadStatus(trackId, UploadStatus.FAILED)
                    return@launch
                }
                var uploadResult = try {
                    driveSyncManager.uploadTrackPackage(token, exportDir, drivePath)
                } catch (c: CancellationException) {
                    withContext(NonCancellable) {
                        app.trackRepository.setUploadStatus(trackId, UploadStatus.FAILED)
                    }
                    throw c
                }
                val firstError = uploadResult.exceptionOrNull()
                if (firstError is DriveSyncManager.DriveApiException && firstError.code == 401) {
                    authManager.clearAccessToken(account)
                    val freshToken = authManager.getAccessToken(account).getOrNull()
                    if (freshToken != null) {
                        uploadResult = driveSyncManager.uploadTrackPackage(freshToken, exportDir, drivePath)
                    }
                }
                if (uploadResult.isSuccess) {
                    uploadStatusText = context.getString(R.string.detail_007)
                    app.trackRepository.setUploadStatus(trackId, UploadStatus.UPLOADED)
                    if (currentSettings.deleteLocalAfterUploadEnabled) {
                        viewModel.deleteTrack()
                        onBack()
                    }
                } else {
                    uploadStatusText = context.getString(R.string.detail_008, uploadResult.exceptionOrNull()?.message)
                    app.trackRepository.setUploadStatus(trackId, UploadStatus.FAILED)
                }
            } finally {
                isActionBusy = false
            }
        }
    }

    var fittedController by remember { mutableStateOf<GpsMapController?>(null) }
    var routeCoords by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    LaunchedEffect(points, photos, outages, mapController, colorMode) {
        val controller = mapController ?: return@LaunchedEffect
        val trusted = points.filter { it.reliability == "TRUSTED" }.sortedBy { it.timestampMs }
        val coords = trusted.map { it.latitude to it.longitude }
        controller.setRoute(RouteSimplifier.simplify(coords))
        if (colorMode != ColorMode.NONE) {
            val sampled = RouteAnalysis.downsample(analysisPoints, 3000)
            val values = RouteAnalysis.series(sampled, colorMode)
            if (values != null) {
                controller.setRouteColored(RouteAnalysis.colorSegments(sampled, values, colorMode).segments)
            }
        }
        coords.firstOrNull()?.let { controller.setPoints(GpsMapController.SOURCE_START, listOf(it)) }
        coords.lastOrNull()?.let { controller.setPoints(GpsMapController.SOURCE_END, listOf(it)) }
        controller.setPoints(
            GpsMapController.SOURCE_PHOTO,
            photos.mapNotNull { p -> if (p.latitude != null && p.longitude != null) p.latitude!! to p.longitude!! else null }
        )
        controller.setPoints(
            GpsMapController.SOURCE_OUTAGE,
            outages.mapNotNull { outage ->
                trusted.lastOrNull { it.timestampMs <= outage.startTimestampMs } ?: trusted.firstOrNull()
            }.map { it.latitude to it.longitude }
        )
        routeCoords = coords
        if (coords.isNotEmpty() && fittedController !== controller) {
            controller.fitBounds(coords)
            fittedController = controller
        }
    }

    LaunchedEffect(gapEstimates, mapController) {
        val controller = mapController ?: return@LaunchedEffect
        controller.setGapSegments(gapEstimates.map { est -> est.coords to (est.lines.firstOrNull()?.color ?: "#888888") })
    }

    LaunchedEffect(playback.frame, mapController) {
        val frame = playback.frame ?: return@LaunchedEffect
        mapController?.setPlaybackMarker(frame.latitude, frame.longitude)
    }

    fun triggerShareCard() {
        if (isActionBusy) return
        scope.launch {
            val t = track ?: return@launch
            isActionBusy = true
            try {
                val zones = app.settingsRepository.settings.first().privacyZones
                val sharePoints = PrivacyZones.trimEnds(analysisPoints, zones, { it.latitude }, { it.longitude })
                val effectiveMode = currentEdit?.mode?.let { runCatching { MovementMode.valueOf(it) }.getOrNull() }
                    ?: t.dominantMode
                val df = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
                val customTitle = currentEdit?.title?.takeIf { it.isNotBlank() }
                val cardTitle = customTitle ?: (df.format(Date(t.startTimeMs)) + " " + effectiveMode.emoji)
                val cardSubtitle = if (customTitle != null) {
                    "${df.format(Date(t.startTimeMs))} ・ ${"%.2f km".format(t.distanceMeters / 1000.0)}"
                } else {
                    "%.2f km".format(t.distanceMeters / 1000.0)
                }
                val stats = listOf(
                    ShareStat("%.2f".format(t.distanceMeters / 1000.0), "km", context.getString(R.string.share_stat_distance)),
                    ShareStat(formatDuration(t.durationMs), "", context.getString(R.string.share_stat_duration)),
                    ShareStat("%.1f".format(t.avgSpeedMps * 3.6), "km/h", context.getString(R.string.share_stat_speed)),
                    ShareStat("%.0f".format(t.totalAscentMeters), "m", context.getString(R.string.share_stat_ascent))
                )
                val bmp = withContext(Dispatchers.Default) {
                    ShareCardRenderer.render(
                        context = context,
                        title = cardTitle,
                        subtitle = cardSubtitle,
                        points = sharePoints,
                        colorMode = colorMode,
                        stats = stats
                    )
                }
                ShareUtils.shareBitmap(
                    context, bmp, "gps-tracker-" + t.trackId.take(8) + ".png", context.getString(R.string.share_card_chooser)
                )
            } finally {
                isActionBusy = false
            }
        }
    }

    fun triggerExportZip() {
        if (isActionBusy) return
        scope.launch {
            isActionBusy = true
            try {
                val zip = viewModel.buildExportZip()
                if (zip != null) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zip)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.detail_023)))
                }
            } finally {
                isActionBusy = false
            }
        }
    }

    fun triggerWebUpload() {
        if (isActionBusy) return
        scope.launch {
            val currentSettings = app.settingsRepository.settings.first()
            if (currentSettings.githubToken.isBlank()) {
                uploadStatusText = context.getString(R.string.detail_027)
                return@launch
            }
            isActionBusy = true
            try {
                val data = viewModel.buildExportData()
                if (data == null) {
                    uploadStatusText = context.getString(R.string.detail_005)
                    return@launch
                }
                uploadStatusText = context.getString(R.string.detail_028)
                val payload = withContext(Dispatchers.IO) {
                    val st = app.settingsRepository.settings.first()
                    WebDashboardUploader.buildPayload(data, st.privacyZones, st.webUploadPhotos, st.deviceName.ifBlank { Build.MODEL.orEmpty() })
                }
                val webResult = WebDashboardUploader().uploadTrack(
                    token = currentSettings.githubToken,
                    repo = currentSettings.webRepo,
                    branch = currentSettings.webBranch,
                    dataPath = currentSettings.webDataPath,
                    trackId = trackId,
                    payload = payload
                )
                webResult.onSuccess {
                    uploadStatusText = context.getString(R.string.detail_029)
                }.onFailure {
                    uploadStatusText = context.getString(R.string.detail_030, it.message)
                }
                if (webResult.isSuccess) app.trackRepository.setWebUploadedAt(trackId, System.currentTimeMillis())
            } finally {
                isActionBusy = false
            }
        }
    }

    val effectiveMode = currentEdit?.mode?.let { runCatching { MovementMode.valueOf(it) }.getOrNull() }
        ?: track?.dominantMode
    val topBarTitle = currentEdit?.title?.takeIf { it.isNotBlank() }
        ?: effectiveMode?.let { "${it.emoji} ${stringResource(modeLabelRes(it))}" }
        ?: stringResource(R.string.detail_010)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        topBarTitle,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.detail_011))
                    }
                },
                actions = {
                    IconButton(onClick = { triggerShareCard() }, enabled = !isActionBusy) {
                        Icon(Icons.Filled.Image, contentDescription = stringResource(R.string.share_card_button))
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_024)) },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                enabled = !isActionBusy,
                                onClick = { showOverflowMenu = false; triggerExportZip() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_026)) },
                                leadingIcon = { Icon(Icons.Filled.CloudUpload, contentDescription = null) },
                                enabled = !isActionBusy,
                                onClick = {
                                    showOverflowMenu = false
                                    scope.launch {
                                        val currentSettings = app.settingsRepository.settings.first()
                                        if (!currentSettings.driveSyncEnabled) {
                                            uploadStatusText = context.getString(R.string.detail_025)
                                            return@launch
                                        }
                                        signInLauncher.launch(authManager.signInIntent())
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_031)) },
                                leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) },
                                enabled = !isActionBusy,
                                onClick = { showOverflowMenu = false; triggerWebUpload() }
                            )
                            if (track?.status == TrackStatus.FINISHED) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_022)) },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                    enabled = !isActionBusy,
                                    onClick = {
                                        showOverflowMenu = false
                                        scope.launch {
                                            stepSyncText = context.getString(R.string.detail_021)
                                            stepSyncText = viewModel.resyncSteps()
                                        }
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_032), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { showOverflowMenu = false; showDeleteConfirm = true }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 互動地圖（48dp 無障礙縮放／全覽鍵）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                androidx.compose.runtime.key(appSettings.baseMapType) {
                    GpsMapView(
                        modifier = Modifier.fillMaxSize(),
                        baseMapType = appSettings.baseMapType
                    ) { controller -> mapController = controller }
                }
                Column(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { mapController?.zoomBy(1.0) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.detail_map_zoom_in)) }
                    FilledTonalIconButton(
                        onClick = { mapController?.zoomBy(-1.0) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.detail_map_zoom_out)) }
                    FilledTonalIconButton(
                        onClick = { mapController?.fitBounds(routeCoords) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Filled.CenterFocusStrong, contentDescription = stringResource(R.string.detail_map_fit)) }
                }
            }

            if (gapEstimates.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.detail_gap_note,
                        gapEstimates.size,
                        gapEstimates.first().fromName,
                        gapEstimates.first().toName
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 狀態回饋橫幅（置於上方方便操作後立即看到）
            uploadStatusText?.let { text ->
                InfoBanner(
                    text = text,
                    color = MaterialTheme.colorScheme.primary,
                    onDismiss = { uploadStatusText = null }
                )
            }
            stepSyncText?.let { text ->
                InfoBanner(
                    text = text,
                    color = MaterialTheme.colorScheme.primary,
                    onDismiss = { stepSyncText = null }
                )
            }

            // 2. 主行動雙鍵：3D 飛越重播 + 分享圖片
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onOpenFlythrough(trackId) },
                    modifier = Modifier.weight(1.2f).height(50.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_flythrough_short), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { triggerShareCard() },
                    enabled = !isActionBusy,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    if (isActionBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.share_card_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // 3. 核心里程與 8 項重點統計（從中後段提至最前面）
            track?.let { t ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "%.2f".format(t.distanceMeters / 1000.0),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "km",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                val rows = remember(t) {
                    listOf(
                        StatItem(Icons.Filled.Timer, formatDuration(t.durationMs), context.getString(R.string.detail_013)),
                        StatItem(Icons.Filled.Speed, "%.1f".format(t.avgSpeedMps * 3.6), context.getString(R.string.detail_014), "km/h"),
                        StatItem(Icons.Filled.Speed, "%.1f".format(t.maxSpeedMps * 3.6), context.getString(R.string.detail_015), "km/h"),
                        StatItem(Icons.Filled.DirectionsWalk, "%,d".format(t.stepCount), context.getString(R.string.settings_019)),
                        StatItem(Icons.Filled.PhotoCamera, t.photoCount.toString(), context.getString(R.string.detail_016)),
                        StatItem(Icons.Filled.MyLocation, "%,d".format(t.gpsPointCount), context.getString(R.string.detail_017)),
                        StatItem(Icons.Filled.TrendingUp, "%.0f".format(t.totalAscentMeters), context.getString(R.string.detail_018), "m"),
                        StatItem(Icons.Filled.TrendingDown, "%.0f".format(t.totalDescentMeters), context.getString(R.string.detail_019), "m")
                    ).chunked(2)
                }
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            MetricCard(
                                icon = item.icon,
                                value = item.value,
                                label = item.label,
                                unit = item.unit,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text(
                    stringResource(
                        R.string.detail_020,
                        stringResource(StepSourceTag.labelRes(t.stepSource))
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 4. 路線顏色切換（緊鄰地圖與摘要，附漸層色階條）
            val legendText = remember(analysisPoints, colorMode) {
                val values = RouteAnalysis.series(analysisPoints, colorMode)
                if (values == null) null else {
                    val (lo, hi) = RouteAnalysis.range(values)
                    if (colorMode == ColorMode.SPEED)
                        context.getString(R.string.route_legend_speed, Math.round(lo).toInt(), Math.round(hi).toInt())
                    else context.getString(R.string.route_legend_altitude, Math.round(lo).toInt(), Math.round(hi).toInt())
                }
            }
            RouteColorCard(
                colorMode = colorMode,
                speedAvailable = speedAvailable,
                altitudeAvailable = altitudeAvailable,
                legendText = legendText,
                onColorMode = { colorMode = it }
            )

            // 5. 旅途照片縮圖牆
            if (photos.isNotEmpty()) {
                PhotoStripCard(photos = photos, onPhotoClick = { previewPhoto = it })
            }

            // 6. 標題／備註／移動方式編輯
            track?.let { t ->
                EditTrackCard(
                    edit = currentEdit,
                    appMode = t.dominantMode,
                    statusText = editStatus,
                    onSave = { title, notes, mode ->
                        scope.launch {
                            editsRepo.save(trackId, title, notes, mode)
                            editStatus = context.getString(R.string.edit_saved_local)
                            val r = TrackEditsSync.flush(app, trackId)
                            editStatus = r.fold(
                                onSuccess = { o ->
                                    context.getString(
                                        when (o) {
                                            TrackEditsSync.Outcome.UPLOADED -> R.string.edit_synced
                                            TrackEditsSync.Outcome.NOT_CONFIGURED -> R.string.edit_not_configured
                                            TrackEditsSync.Outcome.WIFI_ONLY -> R.string.edit_wifi_only
                                            TrackEditsSync.Outcome.NOT_ON_WEB -> R.string.edit_not_on_web
                                            else -> R.string.edit_saved_local
                                        }
                                    )
                                },
                                onFailure = { context.getString(R.string.edit_sync_failed, it.message ?: it::class.java.simpleName) }
                            )
                        }
                    }
                )
            }

            // 7. 剖面圖
            if (altitudeAvailable || speedAvailable) {
                val altitudeSeries = remember(analysisPoints) { RouteAnalysis.altitudeSeries(analysisPoints) }
                val speedSeries = remember(analysisPoints) { RouteAnalysis.speedSeriesKmh(analysisPoints) }
                ProfileChartCard(altitude = altitudeSeries, speedKmh = speedSeries)
            }

            // 8. 時間分析與每公里分段
            track?.let { t ->
                TimeAndSplitsCard(
                    breakdown = SplitsAnalysis.breakdown(t.startTimeMs, t.endTimeMs, t.durationMs, movingSec),
                    distanceKm = t.distanceMeters / 1000.0,
                    splits = kmSplits
                )
            }

            // 9. 活動亮點（點擊自動捲回地圖並聚焦）
            HighlightsCard(
                highlights = routeHighlights,
                onHighlight = { h ->
                    scope.launch {
                        scrollState.animateScrollTo(0)
                        mapController?.flyTo(h.latitude, h.longitude, 15.0, 55.0, 0.0)
                    }
                }
            )

            // 10. 軌跡回放（播放時自動捲回地圖）
            PlaybackCard(
                isPlaying = playback.isPlaying,
                elapsedMs = playback.elapsedMs,
                totalDurationMs = playback.totalDurationMs,
                speedMultiplier = playback.speedMultiplier,
                onSeek = { fraction -> viewModel.seekTo((fraction * playback.totalDurationMs).toLong()) },
                onPlayPause = {
                    if (playback.isPlaying) {
                        viewModel.pause()
                    } else {
                        scope.launch { scrollState.animateScrollTo(0) }
                        viewModel.play()
                    }
                },
                onStop = { viewModel.stop() },
                onSpeed = { viewModel.setSpeedMultiplier(it) }
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text(stringResource(R.string.detail_033)) },
                text = { Text(stringResource(R.string.detail_034)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            viewModel.deleteTrack()
                            onBack()
                        }
                    ) { Text(stringResource(R.string.detail_035), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.detail_036)) }
                }
            )
        }

        previewPhoto?.let { photo ->
            PhotoPreviewDialog(photo = photo, onDismiss = { previewPhoto = null })
        }
    }
}

@Composable
private fun PhotoStripCard(photos: List<PhotoEntity>, onPhotoClick: (PhotoEntity) -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.detail_photos_title, photos.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(photos, key = { it.photoId }) { photo ->
                    var thumb by remember(photo.filePath) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(photo.filePath) {
                        thumb = withContext(Dispatchers.IO) { decodeSampledBitmap(photo.filePath, 240) }
                    }
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onPhotoClick(photo) },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = thumb
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewDialog(photo: PhotoEntity, onDismiss: () -> Unit) {
    var fullBmp by remember(photo.filePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(photo.filePath) {
        fullBmp = withContext(Dispatchers.IO) { decodeSampledBitmap(photo.filePath, 1080) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                val bmp = fullBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_001)) }
        }
    )
}

private fun decodeSampledBitmap(path: String, reqSize: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
    var sample = 1
    while (opts.outWidth / sample > reqSize * 2 || opts.outHeight / sample > reqSize * 2) {
        sample *= 2
    }
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

@Composable
private fun PlaybackCard(
    isPlaying: Boolean,
    elapsedMs: Long,
    totalDurationMs: Long,
    speedMultiplier: Double,
    onSeek: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSpeed: (Double) -> Unit
) {
    val canPlay = totalDurationMs > 0
    val sliderDesc = stringResource(R.string.detail_038)
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.detail_037), style = MaterialTheme.typography.titleMedium)
            Text(
                "${formatDuration(elapsedMs)} / ${formatDuration(totalDurationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = if (canPlay) (elapsedMs.toFloat() / totalDurationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = onSeek,
                enabled = canPlay,
                modifier = Modifier.semantics { contentDescription = sliderDesc }
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onPlayPause, enabled = canPlay) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) stringResource(R.string.detail_039) else stringResource(R.string.detail_040))
                }
                OutlinedIconButton(onClick = onStop, enabled = canPlay, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.detail_041))
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(1.0, 2.0, 5.0, 10.0, 20.0)) { speed ->
                    FilterChip(
                        selected = speedMultiplier == speed,
                        onClick = { onSpeed(speed) },
                        enabled = canPlay,
                        label = { Text("${speed.toInt()}×") }
                    )
                }
            }
        }
    }
}
