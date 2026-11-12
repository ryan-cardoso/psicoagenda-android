package br.com.psicoagenda

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.psicoagenda.data.*
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgendaWorkflowTest {
    @Test fun agendaRecurrenceRescheduleAndPaymentsPreserveHistory() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        System.loadLibrary("sqlcipher")
        val name = "ci-agenda-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(key.clone(), null, false)).build()
        try {
            val repo = AppRepository(db, "teste")
            repo.savePatient(null, "Paciente fictício", "", "PRESENCIAL", "100,00")
            val patient = db.dao().allPatients().single()
            val date = LocalDate.now().plusDays(7)
            val time = LocalTime.of(9, 0)
            repo.blockTime(date.plusWeeks(2), time, 50, "Bloqueio fictício")
            val result = repo.schedule(patient.id, date, time, 50, "100,00", 5)
            assertEquals(5, result.created)
            assertEquals(listOf(date.plusWeeks(2)), result.skippedDates)
            val before = db.dao().allAppointments()
            assertTrue(runCatching { repo.schedule(patient.id, date, time.plusMinutes(30), 50, "100,00", 0) }.isFailure)
            assertEquals(before, db.dao().allAppointments())
            val original = before.single { it.date == date.toString() }
            repo.reschedule(original.id, null, null)
            assertEquals("AGUARDANDO_REMARCACAO", db.dao().findAppointment(original.id)!!.status)
            repo.reschedule(original.id, date, LocalTime.of(11, 0))
            val historical = db.dao().findAppointment(original.id)!!
            assertEquals("REMARCADO", historical.status)
            val active = db.dao().findAppointment(historical.rescheduledTo!!)!!
            assertEquals(original.id, active.rescheduledFrom)
            repo.changeStatus(active.id, "REALIZADO")
            repo.registerPayment(active.id, "40,00", LocalDate.now(), "Pix")
            assertTrue(runCatching { repo.registerPayment(active.id, "61,00", LocalDate.now(), "Pix") }.isFailure)
            assertEquals(4000L, db.dao().amountPaid(active.id))
            assertTrue(runCatching { repo.reschedule(active.id, date.plusDays(1), time) }.isFailure)
            repo.saveClinicalNote(null, patient.id, LocalDate.now(), "Evolução fictícia")
            repo.addDocument(patient.id, "teste.txt", "text/plain", "Documento fictício".toByteArray())
            repo.archivePatient(patient.id)
            assertEquals(6, db.dao().allAppointments().size)
            assertEquals(1, db.dao().allPayments().size)
            assertTrue(db.dao().allPatients().single().archived)
            assertEquals("Evolução fictícia", db.dao().allNotes().single().content)
            assertEquals("teste.txt", db.dao().allDocuments().single().title)
        } finally {
            db.close()
            key.fill(0)
            context.deleteDatabase(name)
        }
    }
}
