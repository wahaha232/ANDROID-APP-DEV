package com.startinsnow.healthtracker.ble

import com.startinsnow.healthtracker.data.db.RecordType
import com.startinsnow.healthtracker.data.prefs.Sex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaomiS400ParserTest {
    private val bindKeyHex = "0123456789abcdef0123456789abcdef"
    private val bindKey = XiaomiS400Parser.parseHexKey(bindKeyHex)!!
    private val macStr = "A4:C1:38:2F:29:19"
    private val macRev = XiaomiS400Parser.macToReversedBytes(macStr)!!

    private fun buildEncryptedS400Packet(
        weightTenths: Int,
        heartRateRaw: Int,
        impTenths: Int,
        profileId: Int = 1,
        includeMac: Boolean = true,
        frameCnt: Int = 0x42,
        extCnt: ByteArray = byteArrayOf(0x01, 0x02, 0x03),
    ): ByteArray {
        val packed = (weightTenths.toLong() and 0x7FFL) or
            ((heartRateRaw.toLong() and 0x7FL) shl 11) or
            ((impTenths.toLong() and 0x3FFFL) shl 18)
        // Object header: 0x6E16 (LE -> 0x16, 0x6E), len = 9, profileId, 4-byte packed, 4 padding bytes
        val plain = byteArrayOf(
            0x16, 0x6E, 0x09,
            profileId.toByte(),
            (packed and 0xFF).toByte(),
            ((packed ushr 8) and 0xFF).toByte(),
            ((packed ushr 16) and 0xFF).toByte(),
            ((packed ushr 24) and 0xFF).toByte(),
            0x00, 0x00, 0x00, 0x00,
        )
        // Frame Control: version=5 (0x5000) | encrypted (0x0008) | object (0x0040) | optional mac (0x0010)
        val fc = 0x5048 or (if (includeMac) 0x0010 else 0)
        val productId = 0x3BD5 // S400
        val header = byteArrayOf(
            (fc and 0xFF).toByte(), ((fc ushr 8) and 0xFF).toByte(),
            (productId and 0xFF).toByte(), ((productId ushr 8) and 0xFF).toByte(),
            frameCnt.toByte(),
        )
        val nonce = macRev + header.copyOfRange(2, 5) + extCnt
        val (cipher, mic) = AesCcm.encrypt(bindKey, nonce, byteArrayOf(0x11), plain, tagLen = 4)
        return header + (if (includeMac) macRev else byteArrayOf()) + cipher + extCnt + mic
    }

    @Test fun aesCcmRoundTripAndTamperRejection() {
        val nonce = ByteArray(12) { it.toByte() }
        val plain = "hello s400".toByteArray()
        val (ct, tag) = AesCcm.encrypt(bindKey, nonce, byteArrayOf(0x11), plain, 4)
        assertArrayEquals(plain, AesCcm.decrypt(bindKey, nonce, byteArrayOf(0x11), ct, tag))
        // Tamper 1 bit in tag -> must fail verification
        val badTag = tag.copyOf().apply { this[0] = (this[0].toInt() xor 0x01).toByte() }
        assertNull(AesCcm.decrypt(bindKey, nonce, byteArrayOf(0x11), ct, badTag))
    }

    @Test fun parsesEncryptedS400WeightHeartRateAndLowImpedance() {
        // 68.4 kg (684), HR 72 bpm (raw 22 = 72 - 50), 50kHz impedance 485.2 ohm (4852)
        val packet = buildEncryptedS400Packet(weightTenths = 684, heartRateRaw = 22, impTenths = 4852, includeMac = true)
        val r = XiaomiS400Parser.parseServiceData(packet, deviceMac = null, bindKey = bindKey)!!
        assertEquals(1, r.profileId)
        assertEquals(68.4, r.weightKg!!, 0.001)
        assertEquals(72, r.heartRateBpm)
        assertEquals(485.2, r.impedanceLowOhm!!, 0.001)
        assertNull(r.impedanceHighOhm)
    }

    @Test fun parsesPacketWithoutEmbeddedMacUsingDeviceMac() {
        val packet = buildEncryptedS400Packet(weightTenths = 712, heartRateRaw = 0, impTenths = 0, includeMac = false)
        val r = XiaomiS400Parser.parseServiceData(packet, deviceMac = macStr, bindKey = bindKey)!!
        assertEquals(71.2, r.weightKg!!, 0.001)
        assertNull(r.heartRateBpm)
        assertNull(r.impedanceLowOhm)
    }

    @Test fun parsesSecondPacketHighFrequencyImpedance() {
        val packet = buildEncryptedS400Packet(weightTenths = 0, heartRateRaw = 0, impTenths = 4105, includeMac = true)
        val r = XiaomiS400Parser.parseServiceData(packet, deviceMac = null, bindKey = bindKey)!!
        assertNull(r.weightKg)
        assertNull(r.impedanceLowOhm)
        assertEquals(410.5, r.impedanceHighOhm!!, 0.001)
    }

    @Test fun wrongBindKeyReturnsNull() {
        val packet = buildEncryptedS400Packet(weightTenths = 684, heartRateRaw = 22, impTenths = 4852)
        val wrongKey = XiaomiS400Parser.parseHexKey("fedcba9876543210fedcba9876543210")!!
        assertNull(XiaomiS400Parser.parseServiceData(packet, deviceMac = macStr, bindKey = wrongKey))
    }

    @Test fun estimateBodyFatProducesRealisticPercentageAndHandlesMissingProfile() {
        val fat = XiaomiS400Parser.estimateBodyFat(weightKg = 68.4, impedanceLowOhm = 485.0, heightCm = 172.0, age = 35, sex = Sex.MALE)
        assertNotNull(fat)
        assertTrue("Expected realistic body fat %, got $fat", fat!! in 10.0..35.0)
        assertNull(XiaomiS400Parser.estimateBodyFat(68.4, null, 172.0, 35, Sex.MALE))
        assertNull(XiaomiS400Parser.estimateBodyFat(68.4, 485.0, null, 35, Sex.MALE))
        assertNull(XiaomiS400Parser.estimateBodyFat(68.4, 485.0, 172.0, 35, Sex.UNSPECIFIED))
    }

    @Test fun toRecordsProducesWeightAndOptionalBodyFat() {
        val r = S400Reading(profileId = 1, weightKg = 68.4, heartRateBpm = 72, impedanceLowOhm = 485.0, impedanceHighOhm = null, packetKey = "1-010203")
        val recs = XiaomiS400Parser.toRecords(r, bodyFatPercent = 21.3, measuredAt = 1_700_000_000_000L)
        assertEquals(listOf(RecordType.WEIGHT, RecordType.BODY_FAT), recs.map { it.type })
        assertTrue(recs.first().note.contains("心率 72 bpm"))
    }

    @Test fun hexKeyAndMacValidation() {
        assertNotNull(XiaomiS400Parser.parseHexKey("01234567 89ABCDEF 01234567 89abcdef"))
        assertNull(XiaomiS400Parser.parseHexKey("1234"))
        assertEquals("AA:BB:CC:DD:EE:FF", XiaomiS400Parser.normalizeMac("aa-bb-cc-dd-ee-ff"))
        assertNull(XiaomiS400Parser.normalizeMac("invalid"))
    }
}
