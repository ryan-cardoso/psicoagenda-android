package br.com.psicoagenda.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class BackupDigestTest {
    @Test fun originalIsAccepted() {
        val data = "exemplo fictício".toByteArray()
        val digest = BackupDigest.of(data)
        assertEquals(32, digest.size)
        BackupDigest.requireMatches(digest, data.copyOf())
    }
    @Test fun tamperedContentIsRejected() {
        val data = "exemplo fictício".toByteArray()
        val digest = BackupDigest.of(data)
        data[0] = (data[0].toInt() xor 1).toByte()
        try { BackupDigest.requireMatches(digest, data); fail("Adulteração não detectada") }
        catch (_: IllegalArgumentException) { /* esperado */ }
    }
    @Test fun invalidHashIsRejected() {
        try { BackupDigest.requireMatches(ByteArray(1), byteArrayOf(2)); fail("Hash inválido aceito") }
        catch (_: IllegalArgumentException) { /* esperado */ }
    }
}
