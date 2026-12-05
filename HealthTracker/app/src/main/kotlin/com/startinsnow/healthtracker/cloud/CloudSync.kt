package com.startinsnow.healthtracker.cloud

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.startinsnow.healthtracker.BuildConfig
import com.startinsnow.healthtracker.data.db.HealthRecordDao
import com.startinsnow.healthtracker.ocr.PhotoStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 組裝雲端同步與更新用的元件。
 *
 * 設定來源（優先順序）：
 * 1. 使用者在 App 內「雲端同步」輸入的 Supabase 網址與 anon 公開金鑰（存在本機 SharedPreferences）。
 * 2. 建置時寫在 local.properties 的 supabase.url／supabase.anonKey。
 *
 * anon key 本來就是給用戶端用的公開金鑰，資料安全靠 Supabase RLS；絕不要放 service_role 金鑰。
 * engine 用 Compose mutableStateOf 保存，使用者在設定頁存好設定後，各畫面會立即重組、不必重開 App。
 */
class CloudSync(context: Context, private val dao: HealthRecordDao) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val pendingCount: kotlinx.coroutines.flow.Flow<Int> = dao.observePendingCount()

    var engine by mutableStateOf<SyncEngine?>(null)
        private set

    val isConfigured: Boolean get() = engine != null

    val sessions: SessionStore = DataStoreSessionStore(appContext)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        engine = build(readUrl(), readKey())
    }

    /** 目前使用的設定（給畫面顯示；金鑰不直接顯示）。 */
    fun configuredUrl(): String? = readUrl()

    /** App 內設定或建置時的 anon key（只給雲端更新等內部功能使用，不顯示在畫面）。 */
    fun configuredAnonKey(): String? = readKey()

    fun hasRuntimeConfig(): Boolean = prefs.getString(KEY_URL, null)?.isNotBlank() == true

    /** 儲存使用者輸入的雲端設定；回傳錯誤訊息，成功回傳 null。 */
    fun configure(url: String, anonKey: String): String? {
        val u = normalizeSupabaseUrl(url)
        val k = sanitizeKey(anonKey)
        if (!isSupabaseUrl(u)) return "網址格式應為 https://xxxx.supabase.co（實際讀到：$u）"
        if (k.length < 30) return "anon 金鑰格式不正確（請貼上 Supabase 的 anon public key）"
        if (k.any { it.isWhitespace() || it.code < 0x20 || it.code > 0x7E }) {
            return "anon 金鑰含有無效字元或換行，請重新複製貼上"
        }
        anonKeyProblem(k)?.let { return it }
        val prevUrl = readUrl()
        prefs.edit().putString(KEY_URL, u).putString(KEY_KEY, k).apply()
        if (prevUrl != null && prevUrl != u) {
            bgScope.launch {
                sessions.save(null)
                sessions.setCursor(null)
            }
        }
        engine = build(u, k)
        return null
    }

    /** 移除 App 內設定，回到建置時的預設值（如果有的話）。 */
    fun clearConfig() {
        val prevUrl = readUrl()
        prefs.edit().remove(KEY_URL).remove(KEY_KEY).apply()
        val nextUrl = readUrl()
        if (prevUrl != nextUrl) {
            bgScope.launch {
                sessions.save(null)
                sessions.setCursor(null)
            }
        }
        engine = build(nextUrl, readKey())
    }

    private fun readUrl(): String? =
        (prefs.getString(KEY_URL, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.SUPABASE_URL.trim().takeIf { it.startsWith("https://") && it.isNotBlank() })
            ?.let { normalizeSupabaseUrl(it) }
            ?.takeIf { isSupabaseUrl(it) }

    private fun readKey(): String? =
        prefs.getString(KEY_KEY, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.SUPABASE_ANON_KEY.trim().takeIf { it.isNotBlank() }

    private fun build(url: String?, key: String?): SyncEngine? {
        if (url.isNullOrBlank() || key.isNullOrBlank()) return null
        return SyncEngine(
            store = RoomSyncStore(dao = dao),
            api = SupabaseApi(url, key),
            sessions = sessions,
            readPhoto = { path -> File(path).takeIf { it.isFile }?.readBytes() },
            savePhoto = { id, bytes -> PhotoStore.saveBytes(appContext, id, bytes)?.absolutePath },
            photoExists = { path -> path != null && File(path).isFile },
            deleteLocalPhoto = { path -> PhotoStore.delete(path) },
        )
    }

    private companion object {
        const val PREFS = "cloud_config"
        const val KEY_URL = "url"
        const val KEY_KEY = "anon_key"
    }
}

/**
 * 網址必須是 https，且主機名稱「剛好以 .supabase.co 結尾」。
 * 只檢查「包含 .supabase.co」不夠：https://x.supabase.co.evil.com 也含有它，登入時帳密就會送去別人的網站。
 */
internal fun isSupabaseUrl(url: String): Boolean {
    val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
        host.endsWith(".supabase.co") && host.length > ".supabase.co".length &&
        host.removeSuffix(".supabase.co").all { it.isLetterOrDigit() || it == '-' }
}

private fun sanitizeKey(input: String): String =
    input.replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\r\\n]"), "").trim()

/**
 * 擋掉不該放進 App 的金鑰：secret／service_role 能繞過資料保護，只准用 anon（publishable）公開金鑰。
 * 回傳錯誤訊息；沒問題回傳 null。JWT 格式的金鑰會解碼看 role 欄位。
 */
internal fun anonKeyProblem(key: String): String? {
    val k = sanitizeKey(key)
    if (k.startsWith("sb_secret_")) return "這是 secret 金鑰，絕不能放在 App 裡；請改貼 anon／publishable 公開金鑰"
    val parts = k.split('.')
    if (parts.size == 3) {
        val role = runCatching {
            val json = String(java.util.Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            Regex(""""role"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.get(1)
        }.getOrNull()
        if (role != null && role != "anon") return "這把金鑰的角色是「$role」，不是 anon 公開金鑰（絕不能使用 service_role）"
    }
    return null
}

/**
 * 只保留 Supabase 專案根網址。
 * 使用者常直接貼上 REST 端點（https://xxx.supabase.co/rest/v1/）、帶空白／零寬字元、大寫 Https 或省略 https://；
 * 這裡統一清理並取出 https://<host>。
 */
internal fun normalizeSupabaseUrl(input: String): String {
    val cleaned = input.replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\s]+"), "")
    val withScheme = if (!cleaned.contains("://") && cleaned.contains(".supabase.co", ignoreCase = true)) {
        "https://$cleaned"
    } else {
        cleaned
    }
    val uri = runCatching { java.net.URI(withScheme) }.getOrNull()
    if (uri != null && uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
        return "https://${uri.host.lowercase()}"
    }
    // URI 解析失敗時，嘗試直接抓出 https://<host>.supabase.co
    Regex("""(?i)https://([a-z0-9-]+\.supabase\.co)""").find(withScheme)?.let { m ->
        return "https://${m.groupValues[1].lowercase()}"
    }
    return withScheme
        .trimEnd('/')
        .replace(Regex("(?i)/(rest|auth|storage)/v1$"), "")
        .trimEnd('/')
}
