package br.com.psicoagenda.backup
import br.com.psicoagenda.data.*

data class Snapshot(val formatVersion: Int = 3, val createdAt: String = "teste",
    val patients: List<PatientEntity> = emptyList(), val appointments: List<AppointmentEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(), val blocks: List<TimeBlockEntity> = emptyList(),
    val notes: List<ClinicalNoteEntity> = emptyList(), val revisions: List<ClinicalRevisionEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(), val waiting: List<WaitlistEntity> = emptyList(),
    val closings: List<MonthlyClosingEntity> = emptyList(), val audit: List<AuditEventEntity> = emptyList())
