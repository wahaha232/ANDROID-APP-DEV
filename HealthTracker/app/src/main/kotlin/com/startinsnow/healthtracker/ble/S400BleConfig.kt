package com.startinsnow.healthtracker.ble

import android.content.Context

/** 保存小米體脂計 S400 的 BLE Bind Key 與選填 MAC（存在 App 私有 SharedPreferences，不進系統備份）。 */
object S400BleConfig {
    private const val PREFS = "s400_ble_config"
    private const val KEY_BIND = "bind_key"
    private const val KEY_MAC = "mac"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun bindKey(context: Context): String = prefs(context).getString(KEY_BIND, "").orEmpty()

    fun mac(context: Context): String = prefs(context).getString(KEY_MAC, "").orEmpty()

    /** 驗證並儲存設定；回傳錯誤訊息，成功回傳 null。 */
    fun save(context: Context, bindKey: String, mac: String): String? {
        val cleanKey = bindKey.trim().replace(" ", "").replace("-", "").lowercase()
        if (XiaomiS400Parser.parseHexKey(cleanKey) == null) {
            return "Bind Key 格式不正確：需要 32 碼十六進位字元（0–9、a–f）"
        }
        val trimmedMac = mac.trim()
        val normMac = if (trimmedMac.isEmpty()) "" else {
            XiaomiS400Parser.normalizeMac(trimmedMac) ?: return "MAC 位址格式不正確（例：AA:BB:CC:DD:EE:FF，或留空自動配對）"
        }
        prefs(context).edit().putString(KEY_BIND, cleanKey).putString(KEY_MAC, normMac).apply()
        return null
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
