package com.startinsnow.gpstracker.ui.flythrough

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.util.Base64
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.GpsTrackerApplication
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.metro.MetroGapEstimator
import com.startinsnow.gpstracker.core.metro.RoutePt
import com.startinsnow.gpstracker.data.metro.MetroNetworkProvider
import com.startinsnow.gpstracker.export.BaseMapType
import com.startinsnow.gpstracker.export.PhotoThumbnails
import com.startinsnow.gpstracker.export.TerrainProviderConfig
import com.startinsnow.gpstracker.service.FlyoverRecorderState
import com.startinsnow.gpstracker.service.FlyoverRecordingService
import com.startinsnow.gpstracker.ui.detail.TrackDetailViewModel
import com.startinsnow.gpstracker.ui.share.ShareUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val SPEED_OPTIONS = listOf(1.0, 2.0, 4.0, 8.0, 16.0)

private val INSTAGRAM_PACKAGES = listOf("com.instagram.android")
private val TIKTOK_PACKAGES = listOf(
    "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill",
    "com.zhiliaoapp.musically.go"
)

private const val BUBBLE_EDGE_PX = 240
private const val BUBBLE_QUALITY = 75

@SuppressLint("JavascriptInterface", "SetJavaScriptEnabled")
@Composable
fun FlythroughScreen(trackId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as GpsTrackerApplication
    val viewModel: TrackDetailViewModel = viewModel(
        factory = TrackDetailViewModel.factory(app, trackId)
    )

    val points by viewModel.points.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val track by viewModel.track.collectAsStateWithLifecycle()
    val isRecording by FlyoverRecorderState.isRecording.collectAsStateWithLifecycle()
    val lastFile by FlyoverRecorderState.lastFile.collectAsStateWithLifecycle()

    var webView by remember { mutableStateOf<WebView?>(null) }
    var mapReady by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(4.0) }
    var showStopRecConfirm by remember { mutableStateOf(false) }

    val trustedCount = remember(points) { points.count { it.reliability == "TRUSTED" } }
    val hasEnoughPoints = trustedCount >= 2

    val bridge: FlythroughBridge = remember {
        FlythroughBridge(onReady = { mapReady = true })
    }
    val progress by bridge.progress.collectAsStateWithLifecycle()
    val snapshotUrl by bridge.snapshotDataUrl.collectAsStateWithLifecycle()
    val finishedCount by bridge.finishedCount.collectAsStateWithLifecycle()
    val hudValues by bridge.hud.collectAsStateWithLifecycle()
    var showShareMenu by remember { mutableStateOf(false) }
    var baseMapType by remember { mutableStateOf(BaseMapType.SATELLITE) }

    // 錄影中攔截系統返回鍵，避免誤觸手勢直接中止錄影。
    BackHandler(enabled = isRecording) {
        showStopRecConfirm = true
    }

    fun js(code: String) {
        webView?.evaluateJavascript(code, null)
    }

    LaunchedEffect(mapReady, baseMapType) {
        if (!mapReady) return@LaunchedEffect
        if (baseMapType == BaseMapType.SIMPLE) {
            js(
                "applyBaseMap('vector', ${JSONObject.quote(baseMapType.vectorStyleUrl ?: "")}, '', '', " +
                    "${JSONObject.quote(baseMapType.attributionText)})"
            )
        } else {
            val tile = BaseMapType.SATELLITE.tileProvider ?: return@LaunchedEffect
            val terrain = TerrainProviderConfig.AWS_TERRARIUM
            js(
                "applyBaseMap('raster', ${JSONObject.quote(tile.tileUrlTemplate)}, " +
                    "${JSONObject.quote(terrain.demUrlTemplate)}, ${JSONObject.quote(terrain.encoding)}, " +
                    "${JSONObject.quote(tile.attributionHtml)})"
            )
        }
    }

    LaunchedEffect(points, mapReady) {
        if (!mapReady) return@LaunchedEffect
        val trusted = MetroNetworkProvider.trustedSorted(points)
        if (trusted.size < 2) return@LaunchedEffect
        val gaps = MetroNetworkProvider.estimateGaps(context, points)
        val route = MetroGapEstimator.insertEstimated(
            trusted.map {
                RoutePt(
                    it.latitude,
                    it.longitude,
                    it.timestampMs,
                    (it.speedMps?.toDouble() ?: 0.0) * 3.6,
                    it.altitudeMeters ?: 0.0
                )
            },
            gaps
        )
        val coordsArray = JSONArray()
        val hudArray = JSONArray()
        route.forEach { point ->
            coordsArray.put(JSONArray().put(point.lon).put(point.lat))
            hudArray.put(JSONArray().put(point.speedKmh).put(point.altitudeM))
        }
        val geometry = JSONObject().put("type", "LineString").put("coordinates", coordsArray)
        val feature = JSONObject()
            .put("type", "Feature")
            .put("properties", JSONObject())
            .put("geometry", geometry)
        js("setRoute(${JSONObject.quote(feature.toString())}, ${JSONObject.quote(hudArray.toString())})")
    }

    LaunchedEffect(points, photos, mapReady) {
        if (!mapReady) return@LaunchedEffect
        if (trustedCount < 2) return@LaunchedEffect
        val photoArray = withContext(Dispatchers.IO) {
            JSONArray().also { arr ->
                photos.filter { it.latitude != null && it.longitude != null }
                    .take(PhotoThumbnails.MAX_PHOTOS_PER_TRACK)
                    .forEach { ph ->
                        val jpeg = PhotoThumbnails.makeJpeg(ph.filePath, maxEdge = BUBBLE_EDGE_PX, quality = BUBBLE_QUALITY) ?: return@forEach
                        arr.put(
                            JSONObject()
                                .put("lon", ph.longitude)
                                .put("lat", ph.latitude)
                                .put("url", "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP))
                        )
                    }
            }
        }
        js("setMarkers(${JSONObject.quote(photoArray.toString())})")
    }

    LaunchedEffect(snapshotUrl) {
        val url = snapshotUrl ?: return@LaunchedEffect
        bridge.snapshotDataUrl.value = null
        val base64 = url.substringAfter("base64,", "")
        if (base64.isNotEmpty()) {
            runCatching {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()?.let { bitmap ->
                val annotated = annotateHud(context, bitmap, hudValues)
                ShareUtils.shareBitmap(
                    context, annotated, "flyover_${System.currentTimeMillis()}.png", context.getString(R.string.flythrough_001)
                )
            }
        }
    }

    // 播放結束時同步重設 isPlaying = false，若在錄影中也一併停止。
    LaunchedEffect(finishedCount) {
        if (finishedCount > 0) {
            isPlaying = false
            if (isRecording) {
                FlyoverRecordingService.stop(context)
            }
        }
    }

    val projectionManager = remember {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }
    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            FlyoverRecordingService.start(context, result.resultCode, data)
            js("seek(0); startFly();")
            isPlaying = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.flythrough_002), style = MaterialTheme.typography.titleLarge)
                        track?.let { t ->
                            Text(
                                "${t.dominantMode.emoji} ${"%.2f".format(t.distanceMeters / 1000.0)} km",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (isRecording) showStopRecConfirm = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.detail_011))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(0xFF000000.toInt())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        addJavascriptInterface(bridge, "AndroidBridge")
                        loadUrl("file:///android_asset/flythrough.html")
                        webView = this
                    }
                }
            )

            // 載入中提示遮罩
            if (!mapReady) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text(
                            stringResource(R.string.flythrough_loading),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else if (track != null && !hasEnoughPoints) {
                Card(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.flythrough_too_few_points), style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onBack) { Text(stringResource(R.string.action_back)) }
                    }
                }
            }

            // 錄影指示加上半透明深色底板，確保在淺色簡易地圖上依然清晰。
            if (isRecording) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.FiberManualRecord,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("REC", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (!isRecording) {
                FlythroughControls(
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                    enabled = mapReady && hasEnoughPoints,
                    isPlaying = isPlaying,
                    speed = speed,
                    progress = progress,
                    onPlayPause = {
                        if (isPlaying) {
                            js("pauseFly()")
                            isPlaying = false
                        } else {
                            js("startFly()")
                            isPlaying = true
                        }
                    },
                    onRestart = {
                        js("seek(0); startFly();")
                        isPlaying = true
                    },
                    onSeek = { fraction ->
                        isPlaying = false
                        js("pauseFly(); seek($fraction);")
                    },
                    onSpeed = { speed = it; js("setSpeed($it)") },
                    onSnapshot = { js("snapshot()") },
                    onRecord = { captureLauncher.launch(projectionManager.createScreenCaptureIntent()) },
                    baseMapType = baseMapType,
                    onBaseMapChange = { baseMapType = it },
                    sharedFile = lastFile,
                    onShareVideo = { showShareMenu = true }
                )
            } else {
                Button(
                    onClick = {
                        js("pauseFly()")
                        isPlaying = false
                        FlyoverRecordingService.stop(context)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.flythrough_004))
                }
            }
        }
    }

    if (showStopRecConfirm) {
        AlertDialog(
            onDismissRequest = { showStopRecConfirm = false },
            title = { Text(stringResource(R.string.flythrough_stop_rec_confirm_title)) },
            text = { Text(stringResource(R.string.flythrough_stop_rec_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopRecConfirm = false
                        FlyoverRecordingService.stop(context)
                        onBack()
                    }
                ) { Text(stringResource(R.string.flythrough_leave), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showStopRecConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showShareMenu && lastFile != null) {
        val videoFile = lastFile!!
        AlertDialog(
            onDismissRequest = { showShareMenu = false },
            title = { Text(stringResource(R.string.flythrough_005)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            showShareMenu = false
                            ShareUtils.shareToApps(context, videoFile, "video/mp4", INSTAGRAM_PACKAGES, context.getString(R.string.flythrough_006))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.flythrough_006)) }
                    TextButton(
                        onClick = {
                            showShareMenu = false
                            ShareUtils.shareToApps(context, videoFile, "video/mp4", TIKTOK_PACKAGES, context.getString(R.string.flythrough_007))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.flythrough_007)) }
                    TextButton(
                        onClick = {
                            showShareMenu = false
                            ShareUtils.shareFile(context, videoFile, "video/mp4", context.getString(R.string.flythrough_005))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.flythrough_008)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareMenu = false }) { Text(stringResource(R.string.detail_036)) }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            if (FlyoverRecorderState.isRecording.value) FlyoverRecordingService.stop(context)
            webView?.let {
                it.removeJavascriptInterface("AndroidBridge")
                it.stopLoading()
                it.destroy()
            }
            webView = null
        }
    }
}

@Composable
private fun FlythroughControls(
    modifier: Modifier,
    enabled: Boolean,
    isPlaying: Boolean,
    speed: Double,
    progress: Float,
    onPlayPause: () -> Unit,
    onRestart: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeed: (Double) -> Unit,
    onSnapshot: () -> Unit,
    onRecord: () -> Unit,
    baseMapType: BaseMapType,
    onBaseMapChange: (BaseMapType) -> Unit,
    sharedFile: File?,
    onShareVideo: () -> Unit
) {
    val sliderDesc = stringResource(R.string.flythrough_009)
    Card(
        modifier = modifier.fillMaxWidth().padding(12.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.flythrough_base_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(BaseMapType.SATELLITE, BaseMapType.SIMPLE).forEach { type ->
                    FilterChip(
                        selected = baseMapType == type,
                        onClick = { onBaseMapChange(type) },
                        enabled = enabled,
                        label = {
                            Text(
                                stringResource(
                                    if (type == BaseMapType.SIMPLE) R.string.flythrough_base_simple
                                    else R.string.flythrough_base_satellite
                                )
                            )
                        }
                    )
                }
            }
            Slider(
                value = progress.coerceIn(0f, 1f),
                onValueChange = onSeek,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = sliderDesc }
            )
            // 播放鍵與倍速獨立拆開，倍速列改為可橫向捲動的 LazyRow，小螢幕絕不裁切。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onPlayPause, enabled = enabled) {
                    Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) stringResource(R.string.detail_039) else stringResource(R.string.detail_040), maxLines = 1)
                }
                IconButton(onClick = onRestart, enabled = enabled) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.flythrough_010))
                }
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(SPEED_OPTIONS) { option ->
                        FilterChip(
                            selected = speed == option,
                            onClick = { onSpeed(option) },
                            enabled = enabled,
                            label = { Text("${option.toInt()}×") }
                        )
                    }
                }
            }
            val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onSnapshot,
                    enabled = enabled,
                    contentPadding = compactPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.flythrough_011), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onRecord,
                    enabled = enabled,
                    contentPadding = compactPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.flythrough_012), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (sharedFile != null) {
                    OutlinedButton(
                        onClick = onShareVideo,
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.flythrough_013), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** 把 HUD（距離／速度／高度）疊加到地圖快照上，依實際文字寬度動態撐開黑框避免溢字。 */
private fun annotateHud(context: Context, source: Bitmap, hud: FlyoverHud): Bitmap {
    val result = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
    val scale = (source.width / 1080f).coerceAtLeast(0.5f)
    val canvas = Canvas(result)
    val pad = 18f * scale
    val innerPadX = 22f * scale

    val distText = "%.2f km".format(hud.distanceKm)
    val speedText = context.getString(R.string.flythrough_014).format(hud.speedKmh)
    val altText = context.getString(R.string.flythrough_015).format(hud.altitudeM)

    val paintTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        typeface = Typeface.DEFAULT_BOLD
        textSize = 42f * scale
    }
    val paintSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE2E8F0.toInt()
        typeface = Typeface.DEFAULT
        textSize = 26f * scale
    }

    val maxTextW = maxOf(
        paintTitle.measureText(distText),
        paintSub.measureText(speedText),
        paintSub.measureText(altText)
    )
    val boxW = (maxTextW + innerPadX * 2).coerceAtLeast(240f * scale)
    val boxH = 132f * scale

    val paintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0A0F19.toInt() }
    val rect = RectF(pad, pad, pad + boxW, pad + boxH)
    canvas.drawRoundRect(rect, 22f * scale, 22f * scale, paintBg)

    canvas.drawText(distText, pad + innerPadX, pad + 52f * scale, paintTitle)
    canvas.drawText(speedText, pad + innerPadX, pad + 88f * scale, paintSub)
    canvas.drawText(altText, pad + innerPadX, pad + 118f * scale, paintSub)
    return result
}
