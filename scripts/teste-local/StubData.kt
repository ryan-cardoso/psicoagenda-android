package br.com.psicoagenda.data

data class PatientEntity(val id: String, val name: String, val version: Long = 1,
    val defaultFeeCents: Long = 0, val adminNotes: String = "")
data class AppointmentEntity(val id: String, val patientId: String, val version: Long = 1,
    val durationMinutes: Int = 50, val feeCents: Long = 0, val status: String = "AGENDADO",
    val date: String = "2026-11-18", val time: String = "09:00")
data class PaymentEntity(val id: String, val appointmentId: String, val amountCents: Long,
    val version: Long = 1, val paidOn: String = "2026-11-18")
data class TimeBlockEntity(val id: String, val version: Long = 1, val durationMinutes: Int = 30,
    val date: String = "2026-11-18", val startTime: String = "10:00")
data class ClinicalNoteEntity(val id: String, val content: String, val version: Long = 1,
    val patientId: String = "p1", val appointmentId: String? = null, val date: String = "2026-11-18")
data class ClinicalRevisionEntity(val id: String, val oldContent: String, val oldVersion: Long = 1,
    val noteId: String = "n1")
data class DocumentEntity(val id: String, val name: String, val version: Long = 1,
    val patientId: String = "p1", val encryptedByDatabaseBytes: ByteArray = byteArrayOf(1))
data class WaitlistEntity(val id: String, val version: Long = 1, val patientId: String = "p1")
data class MonthlyClosingEntity(val month: String, val version: Long = 1)
data class AuditEventEntity(val id: String, val description: String)
data class SyncBaselineEntity(val key: String, val peerId: String, val recordType: String,
    val recordId: String, val version: Long, val fingerprint: String = "", val syncedAt: Long = 0)
object AppRepository {
    val ALLOWED_STATUSES = setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "REALIZADO", "FALTOU",
        "CANCELADO", "REMARCADO", "AGUARDANDO_REMARCACAO")
}
