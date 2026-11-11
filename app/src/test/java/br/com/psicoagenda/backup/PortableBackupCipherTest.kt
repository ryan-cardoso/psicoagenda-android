package br.com.psicoagenda.backup

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

/** Testa a MESMA implementação criptográfica usada pelo backup Android (.psa v3). */
class PortableBackupCipherTest {
    private fun password() = "senha-unica-de-backup-2026".toCharArray()
    private val fakeData = "dados fictícios - PsicoAgenda".repeat(15).toByteArray()

    private fun fails(block: () -> Unit) {
        try { block(); fail("Deveria ter recusado o arquivo") }
        catch (_: IllegalArgumentException) { /* recusa esperada */ }
        catch (_: javax.crypto.AEADBadTagException) { /* dados adulterados */ }
    }

    @Test fun roundTripAndPasswordsCleared() {
        val inputPass = password()
        val envelope = PortableBackupCipher.encrypt(fakeData, inputPass)
        assertTrue(inputPass.all { it == '\u0000' })
        val restorePass = password()
        assertArrayEquals(fakeData, PortableBackupCipher.decrypt(envelope, restorePass))
        assertTrue(restorePass.all { it == '\u0000' })
    }

    @Test fun wrongPasswordFails() {
        val envelope = PortableBackupCipher.encrypt(fakeData, password())
        fails { PortableBackupCipher.decrypt(envelope, "senha-diferente-e-comprida".toCharArray()) }
    }

    @Test fun tamperedCiphertextFails() {
        val envelope = PortableBackupCipher.encrypt(fakeData, password())
        val raw = Base64.getDecoder().decode(envelope.ciphertext)
        raw[raw.lastIndex] = (raw.last().toInt() xor 1).toByte()
        fails { PortableBackupCipher.decrypt(envelope.copy(
            ciphertext = Base64.getEncoder().encodeToString(raw)), password()) }
    }

    @Test fun tamperedIvFails() {
        val envelope = PortableBackupCipher.encrypt(fakeData, password())
        val raw = Base64.getDecoder().decode(envelope.iv)
        raw[0] = (raw[0].toInt() xor 1).toByte()
        fails { PortableBackupCipher.decrypt(envelope.copy(
            iv = Base64.getEncoder().encodeToString(raw)), password()) }
    }

    @Test fun wrongProtocolFailsBeforeKeyDerivation() {
        val envelope = PortableBackupCipher.encrypt(fakeData, password())
        fails { PortableBackupCipher.decrypt(envelope.copy(version = 999), password()) }
        fails { PortableBackupCipher.decrypt(envelope.copy(iterations = 1), password()) }
    }

    @Test fun weakPasswordFails() {
        val weak = "123".toCharArray()
        fails { PortableBackupCipher.encrypt(fakeData, weak) }
        assertTrue(weak.all { it == '\u0000' })
    }
}
