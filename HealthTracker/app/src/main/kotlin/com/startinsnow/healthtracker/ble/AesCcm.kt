package com.startinsnow.healthtracker.ble

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 純 RFC 3610 AES-128-CCM 解密與驗證（建構於標準 AES/ECB/NoPadding 之上）。
 * Android 各版本與 JVM 單元測試環境不一定內建 JCA AES/CCM Provider，自實作可確保 100% 跨版本一致。
 */
internal object AesCcm {
    private const val BLOCK = 16

    /**
     * 解密並驗證 MIC 標籤；金鑰錯誤或封包損毀回傳 null。
     * MiBeacon v4/v5 使用 16-byte key、12-byte nonce、1-byte AAD (0x11)、4-byte tag。
     */
    fun decrypt(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        ciphertext: ByteArray,
        tag: ByteArray,
    ): ByteArray? {
        if (key.size != 16 || nonce.size !in 7..13 || tag.size !in setOf(4, 6, 8, 10, 12, 14, 16)) return null
        val l = 15 - nonce.size
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))

        // 1. CTR 解密：A_0 用於保護 tag，A_1..A_n 用於解密 ciphertext
        val s0 = cipher.doFinal(counterBlock(nonce, l, 0))
        val plaintext = ByteArray(ciphertext.size)
        var offset = 0
        var ctr = 1
        while (offset < ciphertext.size) {
            val stream = cipher.doFinal(counterBlock(nonce, l, ctr++))
            val n = minOf(BLOCK, ciphertext.size - offset)
            for (i in 0 until n) plaintext[offset + i] = (ciphertext[offset + i].toInt() xor stream[i].toInt()).toByte()
            offset += n
        }

        // 2. CBC-MAC 驗證：B_0 || AAD || plaintext
        val x = ByteArray(BLOCK)
        val b0 = ByteArray(BLOCK)
        val hasAad = if (aad.isNotEmpty()) 0x40 else 0x00
        val mPrime = ((tag.size - 2) / 2) and 0x07
        val lPrime = (l - 1) and 0x07
        b0[0] = (hasAad or (mPrime shl 3) or lPrime).toByte()
        System.arraycopy(nonce, 0, b0, 1, nonce.size)
        var remLen = plaintext.size
        for (i in BLOCK - 1 downTo BLOCK - l) {
            b0[i] = (remLen and 0xFF).toByte()
            remLen = remLen ushr 8
        }
        cbcMacBlock(cipher, x, b0)

        if (aad.isNotEmpty()) {
            // 僅支援短 AAD (< 2^16 - 2^8)；MiBeacon AAD 長度固定為 1
            val aadBuf = ByteArray(2 + aad.size)
            aadBuf[0] = ((aad.size ushr 8) and 0xFF).toByte()
            aadBuf[1] = (aad.size and 0xFF).toByte()
            System.arraycopy(aad, 0, aadBuf, 2, aad.size)
            cbcMacPadded(cipher, x, aadBuf)
        }
        if (plaintext.isNotEmpty()) {
            cbcMacPadded(cipher, x, plaintext)
        }

        val expectedTag = ByteArray(tag.size) { i -> (x[i].toInt() xor s0[i].toInt()).toByte() }
        return if (MessageDigest.isEqual(expectedTag, tag)) plaintext else null
    }

    /** 加密（供單元測試建立真實 MiBeacon v5 測試封包使用）。 */
    internal fun encrypt(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        plaintext: ByteArray,
        tagLen: Int = 4,
    ): Pair<ByteArray, ByteArray> {
        val l = 15 - nonce.size
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))

        val x = ByteArray(BLOCK)
        val b0 = ByteArray(BLOCK)
        val hasAad = if (aad.isNotEmpty()) 0x40 else 0x00
        val mPrime = ((tagLen - 2) / 2) and 0x07
        val lPrime = (l - 1) and 0x07
        b0[0] = (hasAad or (mPrime shl 3) or lPrime).toByte()
        System.arraycopy(nonce, 0, b0, 1, nonce.size)
        var remLen = plaintext.size
        for (i in BLOCK - 1 downTo BLOCK - l) {
            b0[i] = (remLen and 0xFF).toByte()
            remLen = remLen ushr 8
        }
        cbcMacBlock(cipher, x, b0)
        if (aad.isNotEmpty()) {
            val aadBuf = ByteArray(2 + aad.size)
            aadBuf[0] = ((aad.size ushr 8) and 0xFF).toByte()
            aadBuf[1] = (aad.size and 0xFF).toByte()
            System.arraycopy(aad, 0, aadBuf, 2, aad.size)
            cbcMacPadded(cipher, x, aadBuf)
        }
        if (plaintext.isNotEmpty()) cbcMacPadded(cipher, x, plaintext)

        val s0 = cipher.doFinal(counterBlock(nonce, l, 0))
        val tag = ByteArray(tagLen) { i -> (x[i].toInt() xor s0[i].toInt()).toByte() }
        val ciphertext = ByteArray(plaintext.size)
        var offset = 0
        var ctr = 1
        while (offset < plaintext.size) {
            val stream = cipher.doFinal(counterBlock(nonce, l, ctr++))
            val n = minOf(BLOCK, plaintext.size - offset)
            for (i in 0 until n) ciphertext[offset + i] = (plaintext[offset + i].toInt() xor stream[i].toInt()).toByte()
            offset += n
        }
        return ciphertext to tag
    }

    private fun counterBlock(nonce: ByteArray, l: Int, counter: Int): ByteArray {
        val a = ByteArray(BLOCK)
        a[0] = ((l - 1) and 0x07).toByte()
        System.arraycopy(nonce, 0, a, 1, nonce.size)
        var c = counter
        for (i in BLOCK - 1 downTo BLOCK - l) {
            a[i] = (c and 0xFF).toByte()
            c = c ushr 8
        }
        return a
    }

    private fun cbcMacPadded(cipher: Cipher, x: ByteArray, data: ByteArray) {
        var off = 0
        val block = ByteArray(BLOCK)
        while (off < data.size) {
            val n = minOf(BLOCK, data.size - off)
            block.fill(0)
            System.arraycopy(data, off, block, 0, n)
            cbcMacBlock(cipher, x, block)
            off += n
        }
    }

    private fun cbcMacBlock(cipher: Cipher, x: ByteArray, block: ByteArray) {
        for (i in 0 until BLOCK) x[i] = (x[i].toInt() xor block[i].toInt()).toByte()
        val out = cipher.doFinal(x)
        System.arraycopy(out, 0, x, 0, BLOCK)
    }
}
