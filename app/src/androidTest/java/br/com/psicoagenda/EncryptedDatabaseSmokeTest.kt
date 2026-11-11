package br.com.psicoagenda

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.google.gson.Gson
import br.com.psicoagenda.backup.PortableEnvelope
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.security.SecureVault
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Somente em EMULADOR NOVO (GitHub Actions).
 * NAO executar sobre instalacao com dados reais: configura e grava no cofre de teste.
 */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseSmokeTest {
    @Test fun encryptedRoomDatabaseSurvivesLockAndReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // CI sobe uma instalacao limpa a cada execucao. Nunca destrua um cofre preexistente.
        assumeFalse("Somente em instalacao vazia de testes", SecureVault.isConfigured(context))
        AppDatabase.lockAndClose()
        val password = "Senha-de-teste-APENAS-CI-2026".toCharArray()
        SecureVault.configure(context, password)
        val id = UUID.randomUUID().toString()
        val database = AppDatabase.get(context)
        database.dao().insertPatient(PatientEntity(id, "Paciente ficticio para teste", defaultFeeCents = 15000))
        assertTrue(database.dao().allPatients().any { it.id == id })

        // Testa o backup portátil REAL no banco SQLCipher, com senha diferente
        // daquela usada para abrir o cofre, e restauração de dados fictícios.
        val portable = BackupManager.createPortable(database, "senha-backup-somente-emulador-2026".toCharArray())
        val restored = BackupManager.openPortable(portable, "senha-backup-somente-emulador-2026".toCharArray())
        assertTrue(restored.patients.any { it.id == id })

        // Uma senha incorreta jamais deve permitir abrir um backup.
        assertTrue("Backup aceitou senha incorreta",
            runCatching {
                BackupManager.openPortable(portable, "senha-ERRADA-de-teste-2026".toCharArray())
            }.isFailure)

        // Mesmo um único byte alterado no conteúdo cifrado deve invalidar o backup.
        val gson = Gson()
        val envelope = gson.fromJson(String(portable, Charsets.UTF_8), PortableEnvelope::class.java)
        val first = envelope.ciphertext.first()
        val changed = (if (first == 'A') 'B' else 'A') + envelope.ciphertext.substring(1)
        val corrupted = gson.toJson(envelope.copy(ciphertext = changed))
            .toByteArray(Charsets.UTF_8)
        assertTrue("Backup adulterado foi aceito",
            runCatching {
                BackupManager.openPortable(corrupted, "senha-backup-somente-emulador-2026".toCharArray())
            }.isFailure)

        val additionalId = UUID.randomUUID().toString()
        database.dao().insertPatient(PatientEntity(additionalId, "Paciente fictício transitório"))
        assertTrue(database.dao().allPatients().any { it.id == additionalId })
        BackupManager.replaceAll(database, restored)
        assertFalse(database.dao().allPatients().any { it.id == additionalId })
        assertTrue(database.dao().allPatients().any { it.id == id })

        // SQLCipher no formato normal nao deve deixar o cabecalho SQLite em texto claro.
        val file = context.getDatabasePath("psicoagenda.db")
        assertTrue("Banco nao foi criado", file.exists())
        val prefix = file.inputStream().use { it.readNBytes(16) }
        assertFalse("Banco ficou em texto claro", prefix.contentEquals("SQLite format 3\u0000".toByteArray()))

        // Nenhum dado fictício pode aparecer em texto legível no arquivo do banco.
        val expectedMarker = "Paciente ficticio para teste".toByteArray(Charsets.UTF_8)
        val databaseBytes = file.readBytes()
        assertFalse("Nome de paciente apareceu no banco cifrado",
            databaseBytes.asList().windowed(expectedMarker.size).any { part ->
                part == expectedMarker.asList()
            })

        AppDatabase.lockAndClose()
        assertFalse(SecureVault.isOpen())
        assertTrue("Banco abriu com cofre bloqueado",
            runCatching { AppDatabase.get(context) }.isFailure)
        assertTrue("Senha errada conseguiu abrir o cofre",
            runCatching {
                SecureVault.unlock(context, "senha-invalida-para-este-cofre".toCharArray())
            }.isFailure)
        assertFalse("Cofre abriu com senha incorreta", SecureVault.isOpen())
        SecureVault.unlock(context, "Senha-de-teste-APENAS-CI-2026".toCharArray())
        assertEquals(1, AppDatabase.get(context).dao().allPatients().count { it.id == id })
        AppDatabase.lockAndClose()
    }
}
