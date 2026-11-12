package br.com.psicoagenda

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.data.PatientEntity
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Simula duas instalacoes Android independentes, usando bancos SQLCipher com
 * chaves diferentes. Apenas pacientes ficticios, sem conexao e sem tocar no
 * banco principal. Nao equivale ao teste fisico de transferencia Nearby.
 */
@RunWith(AndroidJUnit4::class)
class PortableRecoveryIndependentDatabaseTest {
    @Test fun portableBackupRestoresUnderDifferentSqlCipherKey() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        System.loadLibrary("sqlcipher")
        val sourceName = "ci-source-" + UUID.randomUUID() + ".db"
        val targetName = "ci-target-" + UUID.randomUUID() + ".db"
        val sourceKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val targetKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        assertFalse("Teste requer chaves independentes", sourceKey.contentEquals(targetKey))

        fun openDb(name: String, key: ByteArray): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(key.clone(), null, false))
                .build()

        var source: AppDatabase? = null
        var target: AppDatabase? = null
        try {
            source = openDb(sourceName, sourceKey)
            target = openDb(targetName, targetKey)
            val sourcePatientId = UUID.randomUUID().toString()
            val targetPatientId = UUID.randomUUID().toString()
            source.dao().insertPatient(PatientEntity(
                sourcePatientId, "Paciente inventado na origem", defaultFeeCents = 12000
            ))
            target.dao().insertPatient(PatientEntity(
                targetPatientId, "Paciente inventado no destino", defaultFeeCents = 9000
            ))

            val file = BackupManager.createPortable(
                source, "senha-portatil-independente-2026".toCharArray()
            )
            source.close()
            source = null

            // Um backup .psa nao deve ser aberto com a senha errada e tampouco
            // modificar o banco de destino durante a tentativa.
            assertTrue("Senha incorreta foi aceita",
                runCatching {
                    BackupManager.openPortable(file, "outra-senha-2026-invalida".toCharArray())
                }.isFailure)
            val destinationBefore = target.dao().allPatients()
            assertEquals(1, destinationBefore.size)
            assertEquals(targetPatientId, destinationBefore.single().id)

            val snapshot = BackupManager.openPortable(
                file, "senha-portatil-independente-2026".toCharArray()
            )
            assertEquals(sourcePatientId, snapshot.patients.single().id)
            BackupManager.replaceAll(target, snapshot)
            assertEquals(sourcePatientId, target.dao().allPatients().single().id)
            assertFalse(target.dao().allPatients().any { it.id == targetPatientId })

            // Banco restaurado ainda usa SOMENTE a chave SQLCipher do destino.
            target.close()
            target = null
            target = openDb(targetName, targetKey)
            val recovered = target.dao().allPatients()
            assertEquals(1, recovered.size)
            assertEquals(sourcePatientId, recovered.single().id)
            assertTrue(context.getDatabasePath(targetName).exists())
            val prefix = context.getDatabasePath(targetName).inputStream().use {
                it.readNBytes(16)
            }
            assertFalse("Destino terminou em SQLite sem criptografia",
                prefix.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.UTF_8)))
        } finally {
            source?.close()
            target?.close()
            sourceKey.fill(0)
            targetKey.fill(0)
            context.deleteDatabase(sourceName)
            context.deleteDatabase(targetName)
        }
    }
}
