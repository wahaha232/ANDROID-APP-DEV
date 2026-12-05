package com.startinsnow.healthtracker.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.startinsnow.healthtracker.ble.S400BleConfig
import com.startinsnow.healthtracker.ble.S400BleScanner
import com.startinsnow.healthtracker.ble.S400ScanState
import com.startinsnow.healthtracker.ble.XiaomiS400Parser
import com.startinsnow.healthtracker.data.prefs.UserSettings
import com.startinsnow.healthtracker.data.prefs.UserSettingsRepository
import com.startinsnow.healthtracker.data.repository.HealthRecordRepository
import com.startinsnow.healthtracker.data.repository.HealthStandards
import com.startinsnow.healthtracker.ui.theme.StatusPill
import kotlinx.coroutines.launch

/**
 * 小米體脂計 S400 藍牙直讀（MiBeacon v5 AES-CCM 解密）。
 * 不經米家 App 畫面、無 OCR／無障礙誤讀；站上體脂計即可直接接收精確體重與阻抗。
 */
@Composable
fun S400BleSection(records: HealthRecordRepository, settings: UserSettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by settings.settings.collectAsState(initial = UserSettings())
    val scanner = remember { S400BleScanner(context) }
    val scanState by scanner.state.collectAsState()

    var bindKey by remember { mutableStateOf(S400BleConfig.bindKey(context)) }
    var mac by remember { mutableStateOf(S400BleConfig.mac(context)) }
    var configMessage by remember { mutableStateOf<String?>(null) }
    var lastSavedSummary by remember { mutableStateOf<String?>(null) }
    var lastSavedPacket by remember { mutableStateOf<String?>(null) }

    DisposableEffect(scanner) {
        onDispose { scanner.stop() }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) {
            scanner.start(bindKey, mac)
        } else {
            configMessage = "尚未授予藍牙掃描權限，請在系統設定允許「鄰近裝置」權限。"
        }
    }

    // 收到新的解密體重封包時自動寫入本機資料庫
    LaunchedEffect(scanState) {
        val captured = scanState as? S400ScanState.Captured ?: return@LaunchedEffect
        val r = captured.reading
        if (r.packetKey == lastSavedPacket) return@LaunchedEffect
        lastSavedPacket = r.packetKey
        val weight = r.weightKg ?: return@LaunchedEffect
        val age = HealthStandards.ageFromBirthYear(user.birthYear)
        val fat = XiaomiS400Parser.estimateBodyFat(weight, r.impedanceLowOhm, user.heightCm, age, user.sex)
        val toSave = XiaomiS400Parser.toRecords(r, fat)
        val result = records.importMijiaReading(toSave)
        // 若先前未填 MAC，記下這台體脂計的 MAC 方便日後過濾
        if (mac.isBlank() && !captured.deviceMac.isNullOrBlank()) {
            mac = captured.deviceMac
            S400BleConfig.save(context, bindKey, captured.deviceMac)
        }
        val parts = buildList {
            add("體重 ${"%.1f".format(weight)} kg")
            fat?.let { add("推算體脂 ${"%.1f".format(it)}%") }
            r.heartRateBpm?.let { add("心率 $it bpm") }
        }
        lastSavedSummary = parts.joinToString(" · ") +
            if (result.inserted > 0) "（已自動儲存 ${result.inserted} 筆）" else "（同分鐘已有紀錄，已略過）"
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("小米體脂計 S400 藍牙直讀", style = MaterialTheme.typography.titleMedium)
            StatusPill(
                text = when (scanState) {
                    is S400ScanState.Scanning -> "掃描中"
                    is S400ScanState.Captured -> "已接收"
                    is S400ScanState.Error -> "錯誤"
                    S400ScanState.Idle -> "待機"
                },
                color = when (scanState) {
                    is S400ScanState.Error -> MaterialTheme.colorScheme.error
                    is S400ScanState.Captured -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondary
                },
            )
        }
        Text(
            "直接接收體脂計藍牙加密廣播（MiBeacon），完全不經米家畫面、0 誤讀。需一次性填入 32 碼 Bind Key（可透過開源工具 Xiaomi-cloud-tokens-extractor 取得）。若已在「個人資料」填寫性別、身高與出生年，赤腳量測時會一併由阻抗推算體脂率。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = bindKey,
            onValueChange = { bindKey = it; configMessage = null },
            label = { Text("Bind Key（32 碼十六進位）") },
            placeholder = { Text("例：0123456789abcdef0123456789abcdef") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = mac,
            onValueChange = { mac = it; configMessage = null },
            label = { Text("體脂計藍牙 MAC（選填，留空自動配對）") },
            placeholder = { Text("例：AA:BB:CC:DD:EE:FF") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val isScanning = scanState is S400ScanState.Scanning
            Button(
                onClick = {
                    if (isScanning) {
                        scanner.stop()
                    } else {
                        val err = S400BleConfig.save(context, bindKey, mac)
                        if (err != null) {
                            configMessage = err
                        } else {
                            configMessage = null
                            if (S400BleScanner.hasPermission(context)) {
                                scanner.start(bindKey, mac)
                            } else {
                                permLauncher.launch(S400BleScanner.requiredPermissions())
                            }
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (isScanning) Icons.Filled.Stop else Icons.Filled.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isScanning) "停止掃描" else "開始藍牙接收")
            }
            OutlinedButton(onClick = {
                val err = S400BleConfig.save(context, bindKey, mac)
                configMessage = err ?: "已儲存 S400 藍牙設定"
            }) { Text("儲存設定") }
            if (bindKey.isNotBlank() || mac.isNotBlank()) {
                TextButton(onClick = {
                    scanner.stop()
                    S400BleConfig.clear(context)
                    bindKey = ""
                    mac = ""
                    configMessage = "已清除藍牙設定"
                }) { Text("清除") }
            }
        }

        when (val s = scanState) {
            is S400ScanState.Scanning -> {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Text(
                        "正在監聽小米體脂計廣播… 請赤腳站上體脂計完成量測（已偵測 ${s.packetsSeen} 筆小米廣播封包）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            is S400ScanState.Error -> {
                Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            else -> {}
        }

        lastSavedSummary?.let { summary ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        configMessage?.let { msg ->
            val ok = msg.startsWith("已儲存") || msg.startsWith("已清除")
            Text(
                msg,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}
