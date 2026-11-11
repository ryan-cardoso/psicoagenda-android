package br.com.psicoagenda.backup

import br.com.psicoagenda.data.*
import org.junit.Assert.*
import org.junit.Test

/** Casos negativos executados no Gradle (testDebugUnitTest) quando o SDK estiver disponível. */
class BackupValidationTest {
    private val person = PatientEntity(id = "test-person", name = "Pessoa fictícia")
    private val appointment = AppointmentEntity(id = "test-appt", patientId = person.id,
        date = "2026-11-18", time = "09:00", feeCents = 12_000)
    private val payment = PaymentEntity(id = "test-pay", appointmentId = appointment.id,
        paidOn = "2026-11-18", amountCents = 5_000)

    private fun sample() = Snapshot(
        formatVersion = 3, createdAt = "2026-11-11T00:00:00Z", patients = listOf(person),
        appointments = listOf(appointment), payments = listOf(payment), blocks = emptyList(),
        notes = emptyList(), revisions = emptyList(), documents = emptyList(), waiting = emptyList(),
        closings = emptyList(), audit = emptyList()
    )

    @Test fun `backup consistente aceito`() { BackupManager.validate(sample()) }

    @Test fun `pagamento sem consulta recusado`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(payments = listOf(payment.copy(appointmentId = "inexistente"))))
        }
    }

    @Test fun `pagamentos maiores que valor da sessao recusados`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(payments = listOf(payment.copy(amountCents = 13_000))))
        }
    }

    @Test fun `nota de outro paciente recusada`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(notes = listOf(ClinicalNoteEntity(
                id = "nota", patientId = "desconhecido", date = "2026-11-18", content = "Fictício"))))
        }
    }

    @Test fun `identificadores duplicados recusados`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(patients = listOf(person, person)))
        }
    }
}
