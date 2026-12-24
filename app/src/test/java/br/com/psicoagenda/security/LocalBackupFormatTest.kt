package br.com.psicoagenda.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBackupFormatTest {
    private val samplePayload = ByteArray(40) { it.toByte() }

    @Test fun validV2PayloadRoundTrips() {
        val wrapped = LocalBackupFormat.wrapV2(samplePayload)
        assertTrue(LocalBackupFormat.isV2(wrapped))
        assertArrayEquals(samplePayload, LocalBackupFormat.requireV2Payload(wrapped))
    }

    @Test(expected = IllegalArgumentException::class)
    fun legacyPayloadWithoutPsl2HeaderIsRejected() {
        assertFalse(LocalBackupFormat.isV2(samplePayload))
        LocalBackupFormat.requireV2Payload(samplePayload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wrongMagicHeaderIsRejected() {
        val wrongMagic = byteArrayOf(0x50, 0x53, 0x4C, 0x31) + samplePayload // "PSL1"
        assertFalse(LocalBackupFormat.isV2(wrongMagic))
        LocalBackupFormat.requireV2Payload(wrongMagic)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyPayloadIsRejected() {
        LocalBackupFormat.requireV2Payload(ByteArray(0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun truncatedV2PayloadIsRejected() {
        val truncated = byteArrayOf(0x50, 0x53, 0x4C, 0x32) + ByteArray(28)
        LocalBackupFormat.requireV2Payload(truncated)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wrapV2RejectsUndersizedCiphertext() {
        LocalBackupFormat.wrapV2(ByteArray(28))
    }
}
