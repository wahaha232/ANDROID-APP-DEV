package com.startinsnow.gpstracker.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.startinsnow.gpstracker.BuildConfig
import com.startinsnow.gpstracker.GpsTrackerApplication
import com.startinsnow.gpstracker.R
import com.startinsnow.gpstracker.core.privacy.PrivacyZones
import com.startinsnow.gpstracker.data.backup.BackupManager
import com.startinsnow.gpstracker.data.prefs.AutoPauseDelay
import com.startinsnow.gpstracker.data.prefs.GpsMode
import com.startinsnow.gpstracker.data.prefs.StepSource
import com.startinsnow.gpstracker.diagnostics.CrashLogger
import com.startinsnow.gpstracker.export.BaseMapType
import com.startinsnow.gpstracker.sync.HealthConnectStepReader
import com.startinsnow.gpstracker.ui.components.InfoBanner
import com.startinsnow.gpstracker.ui.components.SectionHeader
import com.startinsnow.gpstracker.ui.map.OfflineDownloadProgress
import com.startinsnow.gpstracker.ui.map.OfflineMapManager
import com.startinsnow.gpstracker.update.UpdateSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StatusMsg(val text: String, val isError: Boolean = false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var offlineMapStatus by remember { mutableStateOf<StatusMsg?>(null) }
    var offlineProgress by remember { mutableStateOf<Int?>(null) }
    var offlineDownloadJob by remember { mutableStateOf<Job?>(null) }

    var hcStatus by remember { mutableStateOf<StatusMsg?>(null) }
    var hcBackgroundRequested by remember { mutableStateOf(false) }

    val activityPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) hcStatus = StatusMsg(context.getString(R.string.settings_001), isError = true)
    }

    val hcLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        hcStatus = if (granted.contains(HealthConnectStepReader.READ_PERMISSION)) {
            if (hcBackgroundRequested && !granted.contains(HealthConnectStepReader.BACKGROUND_PERMISSION)) {
                StatusMsg(context.getString(R.string.settings_002), isError = false)
            } else {
                StatusMsg(context.getString(R.string.settings_003), isError = false)
            }
        } else {
            StatusMsg(context.getString(R.string.settings_004), isError = true)
        }
    }

    val runHcDiagnostics: () -> Unit = {
        val reader = HealthConnectStepReader(context)
        scope.launch {
            hcStatus = StatusMsg(context.getString(R.string.settings_005))
            hcStatus = when {
                !reader.isAvailable() -> StatusMsg(context.getString(R.string.settings_006), isError = true)
                !reader.hasPermission() -> StatusMsg(context.getString(R.string.settings_007), isError = true)
                else -> reader.stepsByOriginLastDays(7).fold(
                    onSuccess = { m ->
                        val bgWarn = if (reader.isBackgroundReadSupported() && !reader.hasBackgroundPermission())
                            context.getString(R.string.settings_008) else ""
                        if (m.isEmpty()) StatusMsg(context.getString(R.string.settings_009, bgWarn))
                        else StatusMsg(
                            context.getString(R.string.settings_010) +
                                m.entries.joinToString("\n") { context.getString(R.string.settings_011, it.key, it.value) } +
                                bgWarn
                        )
                    },
                    onFailure = { StatusMsg(context.getString(R.string.settings_012, it.message), isError = true) }
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { offlineDownloadJob?.cancel() }
    }

    fun startOfflineDownload(type: BaseMapType) {
        offlineDownloadJob?.cancel()
        offlineMapStatus = StatusMsg(context.getString(R.string.settings_038))
        offlineProgress = 0
        offlineDownloadJob = scope.launch {
            OfflineMapManager.downloadDefaultRegion(context, type).collect { progress ->
                when (progress) {
                    is OfflineDownloadProgress.InProgress -> {
                        offlineProgress = progress.percent
                        offlineMapStatus = StatusMsg(context.getString(R.string.settings_039, progress.percent))
                    }
                    is OfflineDownloadProgress.Completed -> {
                        offlineProgress = null
                        offlineMapStatus = StatusMsg(context.getString(R.string.settings_040))
                    }
                    is OfflineDownloadProgress.Failed -> {
                        offlineProgress = null
                        offlineMapStatus = StatusMsg(context.getString(R.string.settings_041, progress.reason), isError = true)
                    }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.settings_013),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 定位與自動暫停
            SettingsSection(title = stringResource(R.string.settings_014)) {
                SwitchRow(
                    title = stringResource(R.string.settings_015),
                    subtitle = stringResource(R.string.settings_016),
                    checked = settings.gpsMode == GpsMode.HIGH_ACCURACY
                ) { viewModel.setGpsMode(if (it) GpsMode.HIGH_ACCURACY else GpsMode.ADAPTIVE) }
                SectionDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_017),
                    subtitle = stringResource(R.string.settings_018),
                    checked = settings.autoPauseEnabled
                ) { viewModel.setAutoPause(it) }
                AnimatedVisibility(visible = settings.autoPauseEnabled) {
                    Column {
                        SectionDivider()
                        AutoPauseDelayRow(
                            seconds = settings.autoPauseSeconds,
                            enabled = settings.autoPauseEnabled,
                            onSave = { viewModel.setAutoPauseSeconds(it) }
                        )
                    }
                }
            }

            // 2. 步數來源
            SettingsSection(title = stringResource(R.string.settings_019)) {
                Text(
                    stringResource(R.string.settings_020),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = settings.stepSource == StepSource.GOOGLE_FIT,
                        onClick = {
                            viewModel.setStepSource(StepSource.GOOGLE_FIT)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
                            ) {
                                activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                            }
                        },
                        label = { Text("Google Fit") }
                    )
                    FilterChip(
                        selected = settings.stepSource == StepSource.ZEPP_LIFE,
                        onClick = {
                            viewModel.setStepSource(StepSource.ZEPP_LIFE)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
                            ) {
                                activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                            }
                        },
                        label = { Text(stringResource(R.string.settings_021)) }
                    )
                    FilterChip(
                        selected = settings.stepSource == StepSource.DEVICE_SENSOR,
                        onClick = { viewModel.setStepSource(StepSource.DEVICE_SENSOR) },
                        label = { Text(stringResource(R.string.settings_mode_device_sensor)) }
                    )
                }
                SectionDivider()
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(
                            when (settings.stepSource) {
                                StepSource.GOOGLE_FIT -> R.string.settings_022
                                StepSource.ZEPP_LIFE -> R.string.settings_023
                                StepSource.DEVICE_SENSOR -> R.string.settings_024
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.stepSource != StepSource.DEVICE_SENSOR) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val permissions = mutableSetOf(HealthConnectStepReader.READ_PERMISSION)
                                        hcBackgroundRequested = HealthConnectStepReader(context).isBackgroundReadSupported()
                                        if (hcBackgroundRequested) permissions += HealthConnectStepReader.BACKGROUND_PERMISSION
                                        if (HealthConnectStepReader(context).isHistoryReadSupported()) {
                                            permissions += HealthConnectStepReader.HISTORY_PERMISSION
                                        }
                                        hcLauncher.launch(permissions)
                                    }
                                }
                            ) { Text(stringResource(R.string.settings_025)) }
                            OutlinedButton(onClick = { runHcDiagnostics() }) {
                                Text(stringResource(R.string.settings_026))
                            }
                        }
                        if (!healthConnectAvailable(context)) {
                            Text(
                                stringResource(R.string.settings_027),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        hcStatus?.let { msg ->
                            InfoBanner(
                                text = msg.text,
                                color = if (msg.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                onDismiss = { hcStatus = null }
                            )
                        }
                    }
                }
            }

            // 3. 地圖底圖與離線地圖
            SettingsSection(title = stringResource(R.string.map_base_title)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.map_base_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BaseMapType.entries.forEach { type ->
                            FilterChip(
                                selected = settings.baseMapType == type,
                                onClick = {
                                    viewModel.setBaseMapType(type)
                                    if (settings.offlineMapEnabled) startOfflineDownload(type)
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            when (type) {
                                                BaseMapType.SIMPLE -> R.string.map_base_simple
                                                BaseMapType.STREETS -> R.string.map_base_streets
                                                BaseMapType.SATELLITE -> R.string.map_base_satellite
                                            }
                                        )
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        settings.baseMapType.attributionText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SectionDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_036),
                    subtitle = stringResource(R.string.settings_037),
                    checked = settings.offlineMapEnabled
                ) { enabled ->
                    viewModel.setOfflineMap(enabled)
                    if (enabled) {
                        startOfflineDownload(settings.baseMapType)
                    } else {
                        offlineDownloadJob?.cancel()
                        offlineProgress = null
                        offlineMapStatus = null
                    }
                }
                Text(
                    stringResource(R.string.settings_offline_base_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                offlineProgress?.let { pct ->
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                offlineDownloadJob?.cancel()
                                offlineProgress = null
                                offlineMapStatus = null
                            }
                        ) { Text(stringResource(R.string.settings_offline_cancel)) }
                    }
                }
                offlineMapStatus?.let { msg ->
                    Text(
                        msg.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // 4. Google Drive 雲端同步（關閉時收合附屬開關）
            SettingsSection(title = stringResource(R.string.settings_028)) {
                SwitchRow(
                    title = stringResource(R.string.settings_029),
                    subtitle = stringResource(R.string.settings_030),
                    checked = settings.driveSyncEnabled
                ) { viewModel.setDriveSync(it) }
                AnimatedVisibility(visible = settings.driveSyncEnabled) {
                    Column {
                        SectionDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_031),
                            subtitle = stringResource(R.string.settings_032),
                            checked = settings.wifiOnlySync
                        ) { viewModel.setWifiOnly(it) }
                        SectionDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_033),
                            subtitle = stringResource(R.string.settings_034),
                            checked = settings.deleteLocalAfterUploadEnabled
                        ) { viewModel.setDeleteAfterUpload(it) }
                    }
                }
            }

            // 5. 網站公開上傳（關閉時收合 5 個進階欄位與子開關）
            SettingsSection(title = stringResource(R.string.settings_048)) {
                var confirmWebUpload by remember { mutableStateOf(false) }
                SwitchRow(
                    title = stringResource(R.string.settings_049),
                    subtitle = stringResource(R.string.settings_050),
                    checked = settings.webUploadEnabled
                ) { if (it) confirmWebUpload = true else viewModel.setWebUpload(false) }
                if (confirmWebUpload) {
                    AlertDialog(
                        onDismissRequest = { confirmWebUpload = false },
                        title = { Text(stringResource(R.string.web_upload_confirm_title)) },
                        text = { Text(stringResource(R.string.web_upload_confirm_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmWebUpload = false
                                viewModel.setWebUpload(true)
                            }) { Text(stringResource(R.string.web_upload_confirm_action)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmWebUpload = false }) {
                                Text(stringResource(android.R.string.cancel))
                            }
                        }
                    )
                }
                AnimatedVisibility(visible = settings.webUploadEnabled) {
                    Column {
                        SectionDivider()
                        SwitchRow(
                            title = stringResource(R.string.web_photos_title),
                            subtitle = stringResource(R.string.web_photos_hint),
                            checked = settings.webUploadPhotos
                        ) { viewModel.setWebUploadPhotos(it) }
                        SectionDivider()
                        SettingsTextField(stringResource(R.string.settings_056), settings.deviceName) { viewModel.setDeviceName(it) }
                        Text(
                            stringResource(R.string.settings_057),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        SectionDivider()
                        SettingsTextField(stringResource(R.string.settings_051), settings.webRepo) { viewModel.setWebRepo(it) }
                        SettingsTextField(stringResource(R.string.settings_052), settings.webBranch) { viewModel.setWebBranch(it) }
                        SettingsTextField(stringResource(R.string.settings_053), settings.webDataPath) { viewModel.setWebDataPath(it) }
                        SettingsTextField(stringResource(R.string.settings_054), settings.githubToken, isSecret = true) { viewModel.setGithubToken(it) }
                        SectionDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_031),
                            subtitle = stringResource(R.string.settings_032),
                            checked = settings.webWifiOnly
                        ) { viewModel.setWebWifiOnly(it) }
                        Text(
                            stringResource(R.string.settings_055),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            // 6. 隱私區域（可折疊，預設有設定時展開）
            SettingsSection(
                title = stringResource(R.string.privacy_title),
                collapsible = true,
                initiallyExpanded = settings.privacyZones.isNotEmpty()
            ) {
                var radius by remember { mutableStateOf(PrivacyZones.DEFAULT_RADIUS) }
                var privacyMessage by remember { mutableStateOf<StatusMsg?>(null) }
                var pendingRemoveIndex by remember { mutableStateOf<Int?>(null) }

                Text(
                    stringResource(R.string.privacy_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                settings.privacyZones.forEachIndexed { i, z ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "📍 %.4f, %.4f・%d m".format(z.latitude, z.longitude, z.radiusMeters),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        TextButton(onClick = { pendingRemoveIndex = i }) {
                            Text(stringResource(R.string.privacy_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(100, 200, 500, 1000).forEach { r ->
                        FilterChip(selected = radius == r, onClick = { radius = r }, label = { Text("$r m") })
                    }
                }
                OutlinedButton(
                    onClick = {
                        viewModel.addPrivacyZoneHere(radius) { ok ->
                            privacyMessage = StatusMsg(
                                text = context.getString(if (ok) R.string.privacy_added else R.string.privacy_no_location),
                                isError = !ok
                            )
                        }
                    },
                    enabled = settings.privacyZones.size < PrivacyZones.MAX_ZONES,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) { Text(stringResource(R.string.privacy_add_here)) }
                privacyMessage?.let { msg ->
                    InfoBanner(
                        text = msg.text,
                        color = if (msg.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        onDismiss = { privacyMessage = null },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                SectionDivider()
                SwitchRow(
                    title = stringResource(R.string.export_privacy_title),
                    subtitle = stringResource(R.string.export_privacy_hint),
                    checked = settings.exportApplyPrivacy
                ) { viewModel.setExportApplyPrivacy(it) }

                pendingRemoveIndex?.let { idx ->
                    AlertDialog(
                        onDismissRequest = { pendingRemoveIndex = null },
                        title = { Text(stringResource(R.string.settings_privacy_remove_confirm_title)) },
                        text = { Text(stringResource(R.string.settings_privacy_remove_confirm_body)) },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingRemoveIndex = null
                                viewModel.removePrivacyZone(idx)
                            }) { Text(stringResource(R.string.privacy_remove), color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingRemoveIndex = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    )
                }
            }

            // 7. 本機資料保留與備份（可折疊）
            SettingsSection(
                title = stringResource(R.string.settings_042),
                collapsible = true,
                initiallyExpanded = false
            ) {
                val appContext = context.applicationContext as GpsTrackerApplication
                var busy by remember { mutableStateOf(false) }
                var backupMessage by remember { mutableStateOf<StatusMsg?>(null) }
                var pendingRestore by remember { mutableStateOf<Pair<Uri, Int>?>(null) }
                val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) scope.launch {
                        busy = true
                        backupMessage = null
                        BackupManager.inspect(appContext, uri)
                            .onSuccess { pendingRestore = uri to it.photoCount }
                            .onFailure {
                                backupMessage = StatusMsg(
                                    context.getString(R.string.backup_invalid, it.message ?: it::class.java.simpleName),
                                    isError = true
                                )
                            }
                        busy = false
                    }
                }

                Text(
                    stringResource(
                        R.string.settings_043,
                        if (settings.dataRetentionDays == 0) stringResource(R.string.settings_retention_forever)
                        else stringResource(R.string.settings_retention_days, settings.dataRetentionDays)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                )
                if (settings.dataRetentionDays != 0) {
                    Text(
                        if (settings.driveSyncEnabled) stringResource(R.string.settings_044)
                        else stringResource(R.string.settings_045),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.driveSyncEnabled) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0, 30, 90, 180).forEach { days ->
                        FilterChip(
                            selected = settings.dataRetentionDays == days,
                            onClick = { viewModel.setRetentionDays(days) },
                            label = {
                                Text(
                                    if (days == 0) stringResource(R.string.settings_046)
                                    else stringResource(R.string.settings_047, days)
                                )
                            }
                        )
                    }
                }
                SectionDivider()
                Text(
                    stringResource(R.string.backup_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                backupMessage = StatusMsg(context.getString(R.string.backup_exporting))
                                runCatching { BackupManager.export(appContext) }
                                    .onSuccess {
                                        backupMessage = null
                                        BackupManager.share(context, it)
                                    }
                                    .onFailure {
                                        backupMessage = StatusMsg(
                                            context.getString(R.string.backup_export_failed, it.message ?: it::class.java.simpleName),
                                            isError = true
                                        )
                                    }
                                busy = false
                            }
                        }
                    ) { Text(stringResource(R.string.backup_export)) }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { pickBackup.launch(arrayOf("application/zip", "application/octet-stream")) }
                    ) { Text(stringResource(R.string.backup_import)) }
                }
                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                backupMessage?.let { msg ->
                    InfoBanner(
                        text = msg.text,
                        color = if (msg.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        onDismiss = { backupMessage = null },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                pendingRestore?.let { (uri, photoCount) ->
                    AlertDialog(
                        onDismissRequest = { pendingRestore = null },
                        title = { Text(stringResource(R.string.backup_confirm_title)) },
                        text = { Text(stringResource(R.string.backup_confirm_body, photoCount)) },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingRestore = null
                                scope.launch {
                                    busy = true
                                    backupMessage = StatusMsg(context.getString(R.string.settings_restoring))
                                    BackupManager.restore(appContext, uri)
                                        .onSuccess { BackupManager.restartApp(appContext) }
                                        .onFailure {
                                            backupMessage = StatusMsg(
                                                context.getString(R.string.backup_restore_failed, it.message ?: it::class.java.simpleName),
                                                isError = true
                                            )
                                        }
                                    busy = false
                                }
                            }) { Text(stringResource(R.string.backup_confirm_ok), color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingRestore = null }) {
                                Text(stringResource(R.string.backup_cancel))
                            }
                        }
                    )
                }
            }

            // 8. App 更新
            SettingsSection(title = stringResource(R.string.update_title)) {
                UpdateSection()
            }

            // 9. 診斷與當機紀錄（背景執行緒讀檔，可折疊）
            SettingsSection(
                title = stringResource(R.string.diag_title),
                collapsible = true,
                initiallyExpanded = false
            ) {
                var crashCount by remember { mutableStateOf(0) }
                LaunchedEffect(Unit) {
                    crashCount = withContext(Dispatchers.IO) { CrashLogger.count(context) }
                }
                Text(
                    if (crashCount == 0) stringResource(R.string.diag_none) else stringResource(R.string.diag_count, crashCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                if (crashCount > 0) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { CrashLogger.shareLatest(context) }) {
                            Text(stringResource(R.string.diag_share))
                        }
                        OutlinedButton(onClick = {
                            CrashLogger.clear(context)
                            crashCount = 0
                        }) { Text(stringResource(R.string.diag_clear)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (collapsible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            SectionHeader(title = title)
        }
        AnimatedVisibility(visible = !collapsible || expanded) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column { content() }
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsTextField(
    title: String,
    value: String,
    isSecret: Boolean = false,
    onValueChange: (String) -> Unit
) {
    var text by remember { mutableStateOf(value) }
    var passwordVisible by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(value, focused) { if (!focused && text != value) text = value }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onValueChange(it)
            },
            interactionSource = interactionSource,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true,
            visualTransformation = if (isSecret && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
            trailingIcon = if (isSecret) {
                {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (passwordVisible) R.string.settings_hide_password else R.string.settings_show_password
                            )
                        )
                    }
                }
            } else null
        )
    }
}

private fun healthConnectAvailable(context: Context): Boolean =
    runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false)

@Composable
private fun AutoPauseDelayRow(seconds: Int, enabled: Boolean, onSave: (Int) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                stringResource(R.string.autopause_delay_title),
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                autoPauseDelayText(seconds),
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(onClick = { showDialog = true }, enabled = enabled) {
            Text(stringResource(R.string.autopause_delay_edit))
        }
    }
    if (showDialog) {
        AutoPauseDelayDialog(
            initialSeconds = seconds,
            onDismiss = { showDialog = false },
            onSave = { showDialog = false; onSave(it) }
        )
    }
}

@Composable
private fun AutoPauseDelayDialog(initialSeconds: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val initial = AutoPauseDelay.toHms(initialSeconds)
    var hours by rememberSaveable { mutableStateOf(initial.hours.toString()) }
    var minutes by rememberSaveable { mutableStateOf(initial.minutes.toString()) }
    var secs by rememberSaveable { mutableStateOf(initial.seconds.toString()) }
    val total = AutoPauseDelay.totalSeconds(hours.toLongOrNull() ?: 0L, minutes.toLongOrNull() ?: 0L, secs.toLongOrNull() ?: 0L)
    val valid = AutoPauseDelay.isValid(total)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.autopause_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.autopause_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HmsField(hours, { hours = it }, stringResource(R.string.autopause_label_hours), Modifier.weight(1f))
                    HmsField(minutes, { minutes = it }, stringResource(R.string.autopause_label_minutes), Modifier.weight(1f))
                    HmsField(secs, { secs = it }, stringResource(R.string.autopause_label_seconds), Modifier.weight(1f))
                }
                if (valid) {
                    Text(
                        autoPauseDelayText(total.toInt()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        stringResource(R.string.autopause_range_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(total.toInt()) }) {
                Text(stringResource(R.string.autopause_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.autopause_cancel)) }
        }
    )
}

@Composable
private fun HmsField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(5)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun autoPauseDelayText(seconds: Int): String {
    val t = AutoPauseDelay.toHms(seconds)
    val parts = buildList {
        if (t.hours > 0) add(stringResource(R.string.autopause_fmt_hours, t.hours))
        if (t.minutes > 0) add(stringResource(R.string.autopause_fmt_minutes, t.minutes))
        if (t.seconds > 0) add(stringResource(R.string.autopause_fmt_seconds, t.seconds))
    }
    return parts.joinToString(" ")
}
