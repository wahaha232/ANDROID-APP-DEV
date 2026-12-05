package com.startinsnow.healthtracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.startinsnow.healthtracker.BuildConfig
import com.startinsnow.healthtracker.cloud.CloudSync
import com.startinsnow.healthtracker.data.prefs.Sex
import com.startinsnow.healthtracker.data.prefs.UserSettings
import com.startinsnow.healthtracker.data.prefs.UserSettingsRepository
import com.startinsnow.healthtracker.data.repository.HealthRecordRepository
import com.startinsnow.healthtracker.data.repository.RecordValidator
import com.startinsnow.healthtracker.ui.theme.AppCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private data class SettingsTab(val label: String, val icon: ImageVector)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(repo: UserSettingsRepository, records: HealthRecordRepository, cloud: CloudSync) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf(Sex.UNSPECIFIED) }
    var birthYear by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var gLow by remember { mutableStateOf("") }
    var gHigh by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var group by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(com.startinsnow.healthtracker.update.UpdateNav.openUpdate) {
        if (com.startinsnow.healthtracker.update.UpdateNav.openUpdate) {
            group = 6 // 關於（App 更新在這裡）
            com.startinsnow.healthtracker.update.UpdateNav.openUpdate = false
        }
    }

    // 只在進入畫面時載入一次，之後以輸入框內容為準。
    LaunchedEffect(Unit) {
        val s = repo.settings.first()
        name = s.displayName
        sex = s.sex
        birthYear = s.birthYear?.toString().orEmpty()
        height = s.heightCm?.toString().orEmpty()
        target = s.targetWeightKg?.toString().orEmpty()
        gLow = s.glucoseLow?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty()
        gHigh = s.glucoseHigh?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty()
    }

    val tabs = remember {
        listOf(
            SettingsTab("個人資料", Icons.Outlined.Person),
            SettingsTab("匯入資料", Icons.Outlined.Download),
            SettingsTab("雲端同步", Icons.Outlined.CloudSync),
            SettingsTab("報告", Icons.Outlined.Description),
            SettingsTab("備份與隱私", Icons.Outlined.Lock),
            SettingsTab("提醒與安全", Icons.Outlined.Notifications),
            SettingsTab("關於", Icons.Outlined.Info),
        )
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 用 FlowRow 讓 7 個分組自動換行，避免「關於／App 更新」藏在橫向捲動最右邊而找不到。
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, tab ->
                FilterChip(
                    selected = group == i,
                    onClick = { group = i },
                    leadingIcon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tab.label) },
                )
            }
        }

        if (group == 0) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("個人設定", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(name, { name = it }, label = { Text("顯示名稱") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Sex.UNSPECIFIED to "不指定", Sex.MALE to "男", Sex.FEMALE to "女").forEach { (s, label) ->
                            FilterChip(selected = sex == s, onClick = { sex = s }, label = { Text(label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(birthYear, { birthYear = it }, label = { Text("出生年（西元）") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(height, { height = it }, label = { Text("身高（cm）") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(target, { target = it }, label = { Text("目標體重（kg）") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Text("血糖目標範圍（mg/dL，選填）", style = MaterialTheme.typography.titleSmall)
                    Text("請依醫師的建議自行填寫。App 只會在趨勢圖畫出範圍、統計落在範圍內的比例，不會判斷數值好壞。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(gLow, { gLow = it }, label = { Text("下限") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(gHigh, { gHigh = it }, label = { Text("上限") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    Button(onClick = {
                        val by = birthYear.toIntOrNull()
                        val h = height.toDoubleOrNull()
                        val t = target.toDoubleOrNull()
                        val lo = gLow.toDoubleOrNull()
                        val hi = gHigh.toDoubleOrNull()
                        message = when {
                            (gLow.isNotBlank() && lo == null) || (gHigh.isNotBlank() && hi == null) -> "目標範圍請填數字"
                            RecordValidator.validateGlucoseRange(lo, hi) != null -> RecordValidator.validateGlucoseRange(lo, hi)
                            birthYear.isNotBlank() && (by == null || by !in 1900..2100) -> "出生年請填 1900–2100"
                            height.isNotBlank() && (h == null || h !in 100.0..250.0) -> "身高請填 100–250 cm"
                            target.isNotBlank() && (t == null || t !in 20.0..300.0) -> "目標體重請填 20–300 kg"
                            else -> {
                                scope.launch { repo.save(UserSettings(name.trim(), sex, by, h, t, lo, hi)) }
                                "已儲存"
                            }
                        }
                    }) { Text("儲存") }
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val look by repo.settings.collectAsState(initial = UserSettings())
                    Text("新增紀錄的樣式", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = look.addAsSheet, onClick = { scope.launch { repo.saveAddAsSheet(true) } }, label = { Text("底部面板") })
                        FilterChip(selected = !look.addAsSheet, onClick = { scope.launch { repo.saveAddAsSheet(false) } }, label = { Text("對話框") })
                    }
                    Text("總覽圖表可在卡片上切換「趨勢／日曆／時段」，會記住你上次選的。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (group == 1) {
            AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { S400BleSection(records, repo) } }
            AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { ImportSection(records, cloud) } }
        }
        if (group == 2) {
            AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { CloudSection(cloud) } }
            AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { UpdateSection(cloud, repo) } }
        }
        if (group == 3) AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { ReportSection(records, repo) } }
        if (group == 4) AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { BackupSection(records) } }
        if (group == 5) AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { ReminderLockSection(repo) } }
        if (group == 6) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("關於", style = MaterialTheme.typography.titleLarge)
                    Text("血糖記錄　版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", style = MaterialTheme.typography.bodyMedium)
                    Text("資料預設只存在這支手機；登入並同步後才會上傳到您自己的雲端。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AppCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { UpdateSection(cloud, repo) } }
        }
    }
}
