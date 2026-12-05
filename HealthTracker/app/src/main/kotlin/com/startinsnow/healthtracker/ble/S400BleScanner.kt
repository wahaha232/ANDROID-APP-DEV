package com.startinsnow.healthtracker.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

sealed interface S400ScanState {
    data object Idle : S400ScanState
    data class Scanning(val packetsSeen: Int = 0) : S400ScanState
    data class Captured(val reading: S400Reading, val deviceMac: String?) : S400ScanState
    data class Error(val message: String) : S400ScanState
}

/**
 * 監聽小米體脂計 S400 的 MiBeacon (`0xFE95`) BLE 廣播，解密後回傳原始體重／阻抗／心率。
 * 完全不經米家 App 畫面，0 OCR／無障礙誤讀。
 */
class S400BleScanner(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<S400ScanState>(S400ScanState.Idle)
    val state: StateFlow<S400ScanState> = _state.asStateFlow()

    private var scanner: BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    private var lastPacketKey: String? = null
    private var seenCount = 0

    @SuppressLint("MissingPermission")
    fun start(bindKeyHex: String, expectedMac: String?) {
        stop()
        if (!hasPermission(appContext)) {
            _state.value = S400ScanState.Error("尚未授予藍牙掃描權限")
            return
        }
        val key = XiaomiS400Parser.parseHexKey(bindKeyHex)
        if (key == null) {
            _state.value = S400ScanState.Error("請先設定正確的 32 碼 Bind Key")
            return
        }
        val normMac = expectedMac?.takeIf { it.isNotBlank() }?.let(XiaomiS400Parser::normalizeMac)
        val btManager = appContext.getSystemService(BluetoothManager::class.java)
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _state.value = S400ScanState.Error("請先開啟手機藍牙")
            return
        }
        val leScanner = adapter.bluetoothLeScanner
        if (leScanner == null) {
            _state.value = S400ScanState.Error("此裝置不支援低功耗藍牙（BLE）")
            return
        }

        seenCount = 0
        lastPacketKey = null
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val devMac = runCatching { result.device?.address?.uppercase() }.getOrNull()
                if (normMac != null && devMac != null && devMac != normMac) return
                val data = result.scanRecord?.getServiceData(FE95_UUID) ?: return
                seenCount++
                val reading = XiaomiS400Parser.parseServiceData(data, devMac, key)
                if (reading != null && reading.weightKg != null) {
                    if (reading.packetKey != lastPacketKey) {
                        lastPacketKey = reading.packetKey
                        _state.value = S400ScanState.Captured(reading, devMac)
                    }
                } else if (_state.value is S400ScanState.Scanning) {
                    _state.value = S400ScanState.Scanning(seenCount)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                _state.value = S400ScanState.Error("藍牙掃描失敗（錯誤碼 $errorCode）")
                stop()
            }
        }

        val filter = ScanFilter.Builder().setServiceData(FE95_UUID, byteArrayOf()).build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            leScanner.startScan(listOf(filter), settings, cb)
            scanner = leScanner
            callback = cb
            _state.value = S400ScanState.Scanning(0)
        } catch (e: SecurityException) {
            _state.value = S400ScanState.Error("缺少藍牙權限：${e.message}")
        } catch (e: Exception) {
            _state.value = S400ScanState.Error("無法啟動藍牙掃描：${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val s = scanner
        val cb = callback
        scanner = null
        callback = null
        if (s != null && cb != null) {
            runCatching { s.stopScan(cb) }
        }
        if (_state.value is S400ScanState.Scanning) {
            _state.value = S400ScanState.Idle
        }
    }

    companion object {
        private val FE95_UUID = ParcelUuid(UUID.fromString("0000fe95-0000-1000-8000-00805f9b34fb"))

        fun requiredPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }

        fun hasPermission(context: Context): Boolean =
            requiredPermissions().all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
    }
}
