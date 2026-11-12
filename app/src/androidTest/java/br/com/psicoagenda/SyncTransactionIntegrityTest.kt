package br.com.psicoagenda

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.data.PatientEntity
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Testa a transação REAL do Room/SQLCipher, sem conexão de rede nem pacientes reais. */
@RunWith(AndroidJUnit4::class)
class SyncTransactionIntegrityTest {
    @Test fun conflictingRemoteAppointmentsNeverPartiallyModifyDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        System.loadLibrary("sqlcipher")
        val name = "ci-merge-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(key.clone(), null, false)).build()
        val peer = "celular-ficticio"
        try {
            val patient = PatientEntity("patient-test", "Paciente ficticio")
            val localAppointment = AppointmentEntity("tablet-session", patient.id,
                "2026-11-18", "09:00", durationMinutes = 50)
            val remoteAppointment = AppointmentEntity("phone-session", patient.id,
                "2026-11-18", "09:30", durationMinutes = 50)
            db.dao().insertPatient(patient)
            db.dao().insertAppointments(listOf(localAppointment))

            // Cada aparelho individualmente possui um agendamento valido.
            val remote = Snapshot(
                formatVersion = 3, createdAt = "2026-11-12T00:00:00Z",
                patients = listOf(patient),
                appointments = listOf(remoteAppointment),
                payments = emptyList(), blocks = emptyList(), notes = emptyList(),
                revisions = emptyList(), documents = emptyList(), waiting = emptyList(),
                closings = emptyList(), audit = emptyList()
            )
            BackupManager.validate(remote)
            val before = BackupManager.capture(db)
            assertEquals(1, before.appointments.size)
            assertEquals(0, db.dao().baselinesForPeer(peer).size)

            // A mesclagem dos dois cria sobreposicao; a transacao DEVE falhar fechada.
            val outcome = runCatching {
                BackupManager.mergeFromPeer(db, remote, peer, emptyMap(), "tablet-ficticio")
            }
            assertTrue("Conflito de horarios foi aceito no banco real", outcome.isFailure)
            val after = BackupManager.capture(db)
            assertEquals(before.patients, after.patients)
            assertEquals(before.appointments, after.appointments)
            assertEquals(before.payments, after.payments)
            assertEquals(before.notes, after.notes)
            assertEquals(before.audit, after.audit)
            assertTrue("Linha-base foi gravada apesar da falha", db.dao().baselinesForPeer(peer).isEmpty())
        } finally {
            db.close()
            key.fill(0)
            context.deleteDatabase(name)
        }
    }
}
