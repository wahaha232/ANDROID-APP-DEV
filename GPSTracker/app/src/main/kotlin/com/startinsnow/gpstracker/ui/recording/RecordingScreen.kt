package com.startinsnow.gpstracker.ui.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.model.MovementMode
import com.startinsnow.gpstracker.core.model.PhotoType
import com.startinsnow.gpstracker.core.model.TrackStatus
import com.startinsnow.gpstracker.location.LocationTracker
import com.startinsnow.gpstracker.service.RecordingUiState
import com.startinsnow.gpstracker.service.TrackingStateHolder
import com.startinsnow.gpstracker.ui.components.InfoBanner
import com.startinsnow.gpstracker.ui.components.StatusChip
import com.startinsnow.gpstracker.ui.components.formatDuration
import com.startinsnow.gpstracker.ui.components.modeLabelRes
import com.startinsnow.gpstracker.ui.components.openAppSettings
import com.startinsnow.gpstracker.ui.theme.gpsQualityColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PhotoPromptStage { NONE, START, END }

/** 每次按下縮放鍵的倍率變化量。 */
private const val ZOOM_STEP = 1.5f

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordingScreen(
    onFinished: (trackId: String?) -> Unit,
    onClose: () -> Unit = {},
    resumeTrackId: String? = null,
    viewModel: RecordingViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()

    var hasFineLocation by remember { mutableStateOf(context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) }
    var hasCoarseLocation by remember { mutableStateOf(context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) }
    var hasCameraPermission by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var photoPromptStage by rememberSaveable { mutableStateOf(PhotoPromptStage.NONE) }
    var selectedModeNames by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    var startPressed by rememberSaveable { mutableStateOf(false) }
    var startAfterPermission by remember { mutableStateOf(false) }
    val pendingPhotos by viewModel.pendingPhotos.collectAsStateWithLifecycle()
    var hasRequestedStart by rememberSaveable { mutableStateOf(false) }

    val cameraZoom by viewModel.photoManager.zoom.collectAsStateWithLifecycle()
    val nightAvailable by viewModel.photoManager.nightAvailable.collectAsStateWithLifecycle()
    val nightAuto by viewModel.photoManager.nightAuto.collectAsStateWithLifecycle()
    var flashCounter by remember { mutableIntStateOf(0) }
    var flashAlpha by remember { mutableFloatStateOf(0f) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val hasLocationPermission = hasFineLocation || hasCoarseLocation

    var prepareMockDetected by remember { mutableStateOf(false) }
    LaunchedEffect(hasLocationPermission) {
        prepareMockDetected = hasLocationPermission && withContext(Dispatchers.IO) {
            runCatching { LocationTracker(context).getLastKnownBestLocation()?.isMock == true }.getOrDefault(false)
        }
    }

    val isActiveRecording = state.status == TrackStatus.RECORDING || state.status == TrackStatus.PAUSED || state.isStarting
    val isPrepare = resumeTrackId == null && !isActiveRecording && !startPressed

    fun bindPreview(previewView: PreviewView) {
        cameraReady = false
        viewModel.photoManager.bindCamera(lifecycleOwner, previewView) { result ->
            cameraReady = result.isSuccess
            cameraError = result.exceptionOrNull()?.let {
                context.getString(R.string.recording_001, it.message ?: it::class.java.simpleName)
            }
        }
    }

    fun changeZoom(factor: Float) {
        viewModel.photoManager.zoomBy(factor)
    }

    suspend fun takePhoto(type: PhotoType): Result<Unit> {
        flashCounter++
        return viewModel.capturePhoto(type)
    }

    fun startOrResumeRecording() {
        if (resumeTrackId == null) return
        val current = viewModel.state.value
        if (current.status == TrackStatus.RECORDING || current.status == TrackStatus.PAUSED || current.isStarting) return
        hasRequestedStart = true
        viewModel.startResumeRecording(resumeTrackId)
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val hadLocationBefore = hasFineLocation || hasCoarseLocation
        hasFineLocation = results[Manifest.permission.ACCESS_FINE_LOCATION]
            ?: context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        hasCoarseLocation = results[Manifest.permission.ACCESS_COARSE_LOCATION]
            ?: context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        hasCameraPermission = results[Manifest.permission.CAMERA]
            ?: context.hasPermission(Manifest.permission.CAMERA)
        cameraError = if (hasCameraPermission) null else context.getString(R.string.recording_002)

        if (!(hasFineLocation || hasCoarseLocation)) {
            startAfterPermission = false
            TrackingStateHolder.postMessage(context.getString(R.string.recording_003))
        } else {
            startOrResumeRecording()
            if (!hadLocationBefore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !context.hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            ) {
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
    }

    fun startNewRecording() {
        if (!(hasFineLocation || hasCoarseLocation)) {
            startAfterPermission = true
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
            return
        }
        startAfterPermission = false
        startPressed = true
        hasRequestedStart = true
        viewModel.startRecording(
            selectedModeNames.mapNotNull { runCatching { MovementMode.valueOf(it) }.getOrNull() }.toSet()
        )
    }

    LaunchedEffect(hasFineLocation, hasCoarseLocation, startAfterPermission) {
        if (startAfterPermission && (hasFineLocation || hasCoarseLocation)) startNewRecording()
    }

    LaunchedEffect(Unit) {
        val missing = buildList {
            if (!hasFineLocation && !hasCoarseLocation) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                !context.hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            ) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !context.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            startOrResumeRecording()
        }
    }

    LaunchedEffect(state.message) {
        val active = state.status == TrackStatus.RECORDING || state.status == TrackStatus.PAUSED || state.isStarting
        if (state.message != null && !active) startPressed = false
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.photoManager.unbind() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasFineLocation = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                hasCoarseLocation = context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                hasCameraPermission = context.hasPermission(Manifest.permission.CAMERA)
                if ((hasFineLocation || hasCoarseLocation) && !hasRequestedStart) {
                    startOrResumeRecording()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(flashCounter) {
        if (flashCounter == 0) return@LaunchedEffect
        flashAlpha = 0.85f
        delay(150)
        flashAlpha = 0f
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isPrepare && state.status == TrackStatus.RECORDING && !state.isStarting) {
                            LiveRecordingDot()
                        }
                        Text(
                            when {
                                isPrepare -> stringResource(R.string.recording_prepare_title)
                                state.isStarting -> stringResource(R.string.recording_starting)
                                state.status == TrackStatus.PAUSED -> stringResource(R.string.recording_004)
                                else -> stringResource(R.string.recording_005)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.recording_006))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp
            ) {
                if (isPrepare) {
                    Button(
                        onClick = { startNewRecording() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(56.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.recording_start_button), style = MaterialTheme.typography.titleMedium)
                    }
                } else Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (state.status == TrackStatus.PAUSED) viewModel.resumeRecording() else viewModel.pauseRecording()
                        },
                        enabled = !state.isStarting,
                        modifier = Modifier.weight(1.1f).height(54.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            if (state.status == TrackStatus.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.status == TrackStatus.PAUSED) stringResource(R.string.recording_007)
                            else stringResource(R.string.detail_039),
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = { photoPromptStage = PhotoPromptStage.END },
                        enabled = !state.isStarting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.weight(0.9f).height(54.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.recording_008), maxLines = 1)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isPrepare) {
                InfoBanner(
                    text = stringResource(R.string.recording_prepare_hint),
                    color = MaterialTheme.colorScheme.primary
                )
                if (prepareMockDetected) {
                    InfoBanner(
                        text = stringResource(R.string.recording_mock_warning),
                        color = MaterialTheme.colorScheme.error,
                        icon = Icons.Filled.ErrorOutline
                    )
                }
                ModeSelectorCard(
                    selectedNames = selectedModeNames,
                    onToggle = { name ->
                        selectedModeNames = if (name in selectedModeNames) selectedModeNames - name else selectedModeNames + name
                    },
                    onSelectAuto = { selectedModeNames = emptySet() }
                )
            } else {
                if (state.isStarting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            stringResource(R.string.recording_starting),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusChip(
                        text = state.accuracyLabel,
                        color = gpsQualityColor(state.gpsQuality)
                    )
                    StatusChip(
                        text = "${state.movementMode.emoji} ${stringResource(modeLabelRes(state.movementMode))}",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                TrackMetricsCard(state)
            }

            if (state.isAutoPaused) {
                InfoBanner(
                    text = stringResource(R.string.recording_auto_paused_generic),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            if (state.mockLocationDetected && isActiveRecording) {
                InfoBanner(
                    text = stringResource(R.string.recording_mock_warning),
                    color = MaterialTheme.colorScheme.error,
                    icon = Icons.Filled.ErrorOutline
                )
            }
            if (!hasLocationPermission) {
                InfoBanner(
                    text = stringResource(R.string.recording_010),
                    color = MaterialTheme.colorScheme.error,
                    icon = Icons.Filled.ErrorOutline
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.recording_011)) }
                    OutlinedButton(
                        onClick = { openAppSettings(context) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.recording_012)) }
                }
            }

            state.message?.let { message ->
                InfoBanner(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    icon = Icons.Filled.ErrorOutline,
                    onDismiss = { TrackingStateHolder.clearMessage() }
                )
            }

            if (hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 260.dp, max = 340.dp)
                        .height(300.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color.Black)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PreviewView(ctx).also { previewView -> bindPreview(previewView) }
                        }
                    )

                    if (flashAlpha > 0f) {
                        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
                    }

                    val statusLabel = when {
                        cameraReady -> null
                        cameraError != null -> cameraError
                        else -> stringResource(R.string.recording_014)
                    }
                    if (statusLabel != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 72.dp)
                        ) {
                            Text(
                                statusLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    if (nightAvailable) {
                        FilterChip(
                            selected = nightAuto,
                            onClick = {
                                cameraReady = false
                                viewModel.photoManager.setNightAuto(!nightAuto) { result -> cameraReady = result.isSuccess }
                            },
                            label = {
                                Text(
                                    if (nightAuto) stringResource(R.string.recording_night_auto) else stringResource(R.string.recording_night_off)
                                )
                            },
                            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = { changeZoom(ZOOM_STEP) },
                            enabled = cameraReady && cameraZoom.ratio < cameraZoom.maxRatio - 0.001f,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ZoomIn, contentDescription = stringResource(R.string.recording_015))
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                "%.1fx".format(cameraZoom.ratio),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        FilledIconButton(
                            onClick = { changeZoom(1f / ZOOM_STEP) },
                            enabled = cameraReady && cameraZoom.ratio > cameraZoom.minRatio + 0.001f,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ZoomOut, contentDescription = stringResource(R.string.recording_016))
                        }
                    }

                    FilledIconButton(
                        onClick = {
                            scope.launch {
                                val error = takePhoto(PhotoType.NORMAL).exceptionOrNull()
                                if (error == null) {
                                    snackbarHostState.showSnackbar(context.getString(R.string.recording_017))
                                } else {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.recording_018, error.message ?: error::class.java.simpleName)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .size(68.dp)
                    ) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = stringResource(R.string.recording_019),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.recording_020))
                    }
                    OutlinedButton(
                        onClick = { openAppSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.recording_021))
                    }
                }
            }

            Text(
                if (isPrepare) stringResource(R.string.recording_pending_photos, pendingPhotos.size)
                else stringResource(R.string.recording_022, state.pointCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (photoPromptStage != PhotoPromptStage.NONE) {
        val type = if (photoPromptStage == PhotoPromptStage.START) PhotoType.START else PhotoType.END

        fun finishTrack() {
            val finishedTrackId = viewModel.state.value.trackId
            photoPromptStage = PhotoPromptStage.NONE
            viewModel.stopRecording()
            onFinished(finishedTrackId)
        }

        LaunchedEffect(photoPromptStage) { dialogError = null }

        AlertDialog(
            // 允許按返回或點擊外部取消，避免單手誤觸「結束」後無法反悔繼續記錄。
            onDismissRequest = { photoPromptStage = PhotoPromptStage.NONE },
            title = { Text(if (type == PhotoType.START) stringResource(R.string.recording_023) else stringResource(R.string.recording_024)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (!cameraReady) stringResource(R.string.recording_025) else stringResource(R.string.recording_026)
                    )
                    dialogError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    if (type == PhotoType.END) {
                        // 提供明確的「跳過並結束」選項，同時把 dismissButton 保留給「繼續記錄」防誤觸。
                        OutlinedButton(
                            onClick = { finishTrack() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.recording_028)) }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!cameraReady) {
                            dialogError = cameraError ?: context.getString(R.string.recording_027)
                            return@Button
                        }
                        scope.launch {
                            val result = takePhoto(type)
                            result.onSuccess {
                                dialogError = null
                                if (type == PhotoType.END) {
                                    finishTrack()
                                } else {
                                    photoPromptStage = PhotoPromptStage.NONE
                                }
                            }.onFailure { error ->
                                dialogError = context.getString(R.string.recording_018, error.message ?: error::class.java.simpleName)
                            }
                        }
                    }
                ) { Text(stringResource(R.string.recording_019)) }
            },
            dismissButton = {
                TextButton(onClick = { photoPromptStage = PhotoPromptStage.NONE }) {
                    Text(
                        if (type == PhotoType.END) stringResource(R.string.recording_continue)
                        else stringResource(R.string.recording_028)
                    )
                }
            }
        )
    }
}

@Composable
private fun LiveRecordingDot() {
    val transition = rememberInfiniteTransition(label = "liveDot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "liveDotAlpha"
    )
    Box(
        modifier = Modifier
            .size(10.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error)
    )
}

/** 手動移動方式（不含「靜止」；「其他」對應 UNKNOWN）。第一個選項「自動」代表由移動速度判斷。 */
private val MANUAL_MODES = listOf(
    MovementMode.WALKING, MovementMode.RUNNING, MovementMode.BICYCLE, MovementMode.MOTORCYCLE,
    MovementMode.CAR, MovementMode.PUBLIC_TRANSPORT, MovementMode.AIRPLANE, MovementMode.UNKNOWN
)

@Composable
private fun ModeSelectorCard(selectedNames: Set<String>, onToggle: (String) -> Unit, onSelectAuto: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.recording_mode_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.recording_mode_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedNames.isEmpty(),
                    onClick = onSelectAuto,
                    label = { Text(stringResource(R.string.recording_mode_auto)) }
                )
                MANUAL_MODES.forEach { mode ->
                    FilterChip(
                        selected = mode.name in selectedNames,
                        onClick = { onToggle(mode.name) },
                        label = { Text(mode.emoji + " " + stringResource(modeLabelRes(mode))) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackMetricsCard(state: RecordingUiState) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(
                    formatDuration(state.durationMs),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    stringResource(R.string.detail_013),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BigMetric("%.2f".format(state.distanceMeters / 1000.0), stringResource(R.string.recording_029), Modifier.weight(1f))
                BigMetric("%.1f".format(state.currentSpeedKmh), stringResource(R.string.recording_030), Modifier.weight(1f))
                BigMetric(
                    if (state.isStepSensorAvailable) "%,d".format(state.stepCount) else "—",
                    stringResource(R.string.settings_019),
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BigMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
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
