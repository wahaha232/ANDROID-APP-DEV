package com.startinsnow.healthtracker.ble

import com.startinsnow.healthtracker.data.db.HealthRecord
import com.startinsnow.healthtracker.data.db.RecordSource
import com.startinsnow.healthtracker.data.db.RecordType
import com.startinsnow.healthtracker.data.db.SyncState
import com.startinsnow.healthtracker.data.prefs.Sex
import com.startinsnow.healthtracker.data.repository.RecordValidator
import com.startinsnow.healthtracker.importer.ImportIds
import kotlin.math.round

/** 從小米體脂計 S400（MJTZC01YM）MiBeacon v5 廣播解出的一筆原始量測。 */
data class S400Reading(
    val profileId: Int,
    val weightKg: Double?,
    val heartRateBpm: Int?,
    val impedanceLowOhm: Double?,
    val impedanceHighOhm: Double?,
    val packetKey: String,
)

/**
 * 解析小米體脂計 S400（MiBeacon v4/v5 Service Data UUID 0xFE95，Object ID 0x6E16）。
 * 協定與體脂阻抗公式參考開源專案 xiaomi-ble / ESPHome / openScale。
 */
object XiaomiS400Parser {
    const val SERVICE_UUID_16 = 0xFE95
    const val OBJ_S400_SCALE = 0x6E16
    val S400_PRODUCT_IDS = setOf(0x3BD5, 0x48CF)

    private val AAD = byteArrayOf(0x11)

    fun parseHexKey(hex: String): ByteArray? {
        val clean = hex.trim().replace(" ", "").replace("-", "")
        if (clean.length != 32 || !clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return ByteArray(16) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    fun normalizeMac(mac: String): String? {
        val clean = mac.trim().uppercase().replace("-", ":")
        if (clean.isEmpty()) return null
        val hex = clean.replace(":", "")
        if (hex.length != 12 || !hex.all { it in '0'..'9' || it in 'A'..'F' }) return null
        return (0 until 12 step 2).joinToString(":") { hex.substring(it, it + 2) }
    }

    internal fun macToReversedBytes(mac: String): ByteArray? {
        val norm = normalizeMac(mac) ?: return null
        val parts = norm.split(':')
        return ByteArray(6) { i -> parts[5 - i].toInt(16).toByte() }
    }

    /**
     * 解密並解析一筆 0xFE95 Service Data。
     * @param serviceData 0xFE95 後面的原始位元組（不含 UUID）
     * @param deviceMac BLE 掃描到的裝置 MAC（封包內沒附 MAC 時使用）
     * @param bindKey 16-byte Bind Key
     */
    fun parseServiceData(serviceData: ByteArray, deviceMac: String?, bindKey: ByteArray): S400Reading? {
        if (serviceData.size < 12 || bindKey.size != 16) return null
        val frameCtrl = u16le(serviceData, 0)
        val version = (frameCtrl ushr 12) and 0x0F
        if (version < 4) return null
        val isEncrypted = (frameCtrl and 0x0008) != 0
        val hasMac = (frameCtrl and 0x0010) != 0
        val hasCap = (frameCtrl and 0x0020) != 0
        val hasObject = (frameCtrl and 0x0040) != 0
        if (!hasObject) return null

        var offset = 5
        val macRev = if (hasMac) {
            if (serviceData.size < offset + 6) return null
            serviceData.copyOfRange(offset, offset + 6).also { offset += 6 }
        } else {
            deviceMac?.let(::macToReversedBytes) ?: return null
        }

        if (hasCap) {
            if (serviceData.size < offset + 1) return null
            val cap = serviceData[offset].toInt() and 0xFF
            offset += 1
            if ((cap and 0x20) != 0) offset += 2 // IO capability
        }

        val payload: ByteArray
        val packetKey: String
        if (isEncrypted) {
            // 尾端固定 3-byte ext_cnt + 4-byte MIC
            if (serviceData.size < offset + 7) return null
            val cipherEnd = serviceData.size - 7
            val extCnt = serviceData.copyOfRange(cipherEnd, cipherEnd + 3)
            val mic = serviceData.copyOfRange(cipherEnd + 3, serviceData.size)
            val ciphertext = serviceData.copyOfRange(offset, cipherEnd)
            val nonce = ByteArray(12)
            System.arraycopy(macRev, 0, nonce, 0, 6)
            System.arraycopy(serviceData, 2, nonce, 6, 3) // productId (2) + frameCnt (1)
            System.arraycopy(extCnt, 0, nonce, 9, 3)
            payload = AesCcm.decrypt(bindKey, nonce, AAD, ciphertext, mic) ?: return null
            packetKey = "${serviceData[4].toInt() and 0xFF}-${extCnt.joinToString("") { "%02x".format(it) }}"
        } else {
            payload = serviceData.copyOfRange(offset, serviceData.size)
            packetKey = "${serviceData[4].toInt() and 0xFF}-plain"
        }

        return parseDecryptedPayload(payload, packetKey)
    }

    /** 解析解密後的 MiBeacon Object 序列，找出 0x6E16 體脂計資料。 */
    internal fun parseDecryptedPayload(payload: ByteArray, packetKey: String): S400Reading? {
        var pos = 0
        while (pos + 3 <= payload.size) {
            val objId = u16le(payload, pos)
            val objLen = payload[pos + 2].toInt() and 0xFF
            pos += 3
            if (pos + objLen > payload.size) break
            if (objId == OBJ_S400_SCALE && objLen >= 5) {
                val profileId = payload[pos].toInt() and 0xFF
                val packed = u32le(payload, pos + 1)
                val rawMass = (packed and 0x7FFL).toInt()
                val rawHr = ((packed ushr 11) and 0x7FL).toInt()
                val rawImp = ((packed ushr 18) and 0x3FFFL).toInt()

                val weightKg = if (rawMass in 1..2046) rawMass / 10.0 else null
                val heartRate = if (rawHr in 1..126) rawHr + 50 else null
                val imp = if (rawImp > 0) rawImp / 10.0 else null
                val impLow = if (rawMass != 0) imp else null
                val impHigh = if (rawMass == 0 && rawHr == 0) imp else null

                if (weightKg != null || impLow != null || impHigh != null) {
                    return S400Reading(profileId, weightKg, heartRate, impLow, impHigh, packetKey)
                }
            }
            pos += objLen
        }
        return null
    }

    /**
     * 依開源 BIA（bodymiscale / openScale）公式，以體重、50 kHz 低頻阻抗、身高、年齡與性別推算體脂率（%）。
     * 資料不足或未赤腳量測（impedance 為 null）時回傳 null，不猜測。
     */
    fun estimateBodyFat(
        weightKg: Double,
        impedanceLowOhm: Double?,
        heightCm: Double?,
        age: Int?,
        sex: Sex,
    ): Double? {
        if (impedanceLowOhm == null || impedanceLowOhm !in 100.0..1500.0) return null
        if (heightCm == null || heightCm !in 100.0..250.0 || age == null || age !in 10..100) return null
        if (sex == Sex.UNSPECIFIED || weightKg !in 20.0..200.0) return null

        var lbm = (heightCm * 9.058 / 100.0) * (heightCm / 100.0)
        lbm += weightKg * 0.32 + 12.226
        lbm -= impedanceLowOhm * 0.0068
        lbm -= age * 0.0542

        val c = when {
            sex == Sex.FEMALE && age <= 49 -> 9.25
            sex == Sex.FEMALE -> 7.25
            else -> 0.8
        }
        val coeff = when {
            sex == Sex.MALE && weightKg < 61.0 -> 0.98
            sex == Sex.FEMALE && weightKg > 60.0 -> {
                var k = 0.96
                if (heightCm > 160.0) k *= 1.03
                k
            }
            sex == Sex.FEMALE && weightKg < 50.0 -> {
                var k = 1.02
                if (heightCm > 160.0) k *= 1.03
                k
            }
            else -> 1.0
        }
        var fat = (1.0 - (((lbm - c) * coeff) / weightKg)) * 100.0
        if (fat > 63.0) fat = 75.0
        fat = fat.coerceIn(5.0, 75.0)
        return round(fat * 10.0) / 10.0
    }

    /** 將 S400 藍牙量測轉成本機紀錄（體重必收，體脂率有值且合理才收）。 */
    fun toRecords(reading: S400Reading, bodyFatPercent: Double?, measuredAt: Long = System.currentTimeMillis()): List<HealthRecord> {
        val hrNote = reading.heartRateBpm?.let { "（心率 $it bpm）" }.orEmpty()
        val note = "來源：S400 藍牙直讀$hrNote"
        fun make(type: RecordType, value: Double) = HealthRecord(
            id = ImportIds.fromMijia(type, measuredAt, value),
            type = type,
            value = value,
            measuredAt = measuredAt,
            source = RecordSource.MIJIA,
            note = note,
            syncState = SyncState.PENDING,
            createdAt = measuredAt,
            updatedAt = measuredAt,
        )
        return buildList {
            reading.weightKg?.takeIf { RecordValidator.validate(RecordType.WEIGHT, it, null) == null }
                ?.let { add(make(RecordType.WEIGHT, it)) }
            bodyFatPercent?.takeIf { RecordValidator.validate(RecordType.BODY_FAT, it, null) == null }
                ?.let { add(make(RecordType.BODY_FAT, it)) }
        }
    }

    private fun u16le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u32le(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFFL) or
            ((b[off + 1].toLong() and 0xFFL) shl 8) or
            ((b[off + 2].toLong() and 0xFFL) shl 16) or
            ((b[off + 3].toLong() and 0xFFL) shl 24)
}
