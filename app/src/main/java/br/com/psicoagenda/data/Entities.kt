package br.com.psicoagenda.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dados administrativos separados das notas de evolução. Valores sempre em centavos. */
@Entity(tableName = "patients", indices = [Index(value = ["name"])])
data class PatientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val modality: String = "PRESENCIAL",
    val defaultFeeCents: Long = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val email: String = "",
    val birthDate: String = "",
    val guardian: String = "",
    val emergencyContact: String = "",
    val adminNotes: String = "",
    val colorArgb: Long = 0xFF5967A8,
    val version: Long = 1
)

@Entity(tableName = "appointments", foreignKeys = [ForeignKey(
    entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patientId"],
    onDelete = ForeignKey.RESTRICT
)], indices = [Index(value = ["patientId"]), Index(value = ["date", "time"]), Index(value = ["recurrenceId"])])
data class AppointmentEntity(
    @PrimaryKey val id: String,
    val patientId: String,
    val date: String,
    val time: String,
    val durationMinutes: Int = 50,
    val feeCents: Long = 0,
    val status: String = "AGENDADO",
    val recurrenceId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val modality: String = "PRESENCIAL",
    val kind: String = "Sessão",
    val adminReminder: String = "",
    val rescheduledFrom: String? = null,
    val rescheduledTo: String? = null,
    val chargeNoShow: Boolean = false,
    val version: Long = 1
)

@Entity(tableName = "payments", foreignKeys = [ForeignKey(
    entity = AppointmentEntity::class, parentColumns = ["id"], childColumns = ["appointmentId"],
    onDelete = ForeignKey.RESTRICT
)], indices = [Index(value = ["appointmentId"]), Index(value = ["paidOn"])])
data class PaymentEntity(
    @PrimaryKey val id: String,
    val appointmentId: String,
    val amountCents: Long,
    val paidOn: String,
    val method: String = "Pix",
    val createdAt: Long = System.currentTimeMillis(),
    val memo: String = "",
    val version: Long = 1
)

/** Despesas administrativas do consultório. Valor sempre em centavos; sem vínculo com pacientes. */
@Entity(tableName = "expenses", indices = [Index(value = ["date"])])
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val date: String,
    val amountCents: Long,
    val category: String,
    val memo: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Long = 1
)

@Entity(tableName = "time_blocks", indices = [Index(value = ["date"])])
data class TimeBlockEntity(
    @PrimaryKey val id: String,
    val date: String,
    val startTime: String,
    val durationMinutes: Int,
    val reason: String = "Horário bloqueado",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Long = 1
)

@Entity(tableName = "clinical_notes", foreignKeys = [ForeignKey(
    entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patientId"],
    onDelete = ForeignKey.RESTRICT
)], indices = [Index(value = ["patientId", "date"])])
data class ClinicalNoteEntity(
    @PrimaryKey val id: String,
    val patientId: String,
    val appointmentId: String? = null,
    val date: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Long = 1
)

@Entity(tableName = "clinical_note_revisions", indices = [Index(value = ["noteId"])])
data class ClinicalRevisionEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val oldDate: String,
    val oldContent: String,
    val oldVersion: Long,
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "documents", foreignKeys = [ForeignKey(
    entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patientId"],
    onDelete = ForeignKey.RESTRICT
)], indices = [Index(value = ["patientId"])])
data class DocumentEntity(
    @PrimaryKey val id: String,
    val patientId: String,
    val title: String,
    val mimeType: String,
    val encryptedByDatabaseBytes: ByteArray,
    val createdAt: Long = System.currentTimeMillis(),
    val version: Long = 1
)

@Entity(tableName = "waitlist", indices = [Index(value = ["patientId"])])
data class WaitlistEntity(
    @PrimaryKey val id: String,
    val patientId: String,
    val requestedDays: String = "",
    val preferredPeriod: String = "QUALQUER",
    val note: String = "",
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Long = 1
)

/** Eventos são somente acrescentados; não podem ser sobrescritos pela interface. */
@Entity(tableName = "audit_events", indices = [Index(value = ["entityType", "entityId"])])
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val occurredAt: Long,
    val entityType: String,
    val entityId: String,
    val action: String,
    val deviceId: String,
    val description: String
)

@Entity(tableName = "monthly_closings")
data class MonthlyClosingEntity(
    @PrimaryKey val month: String,
    val completed: Int,
    val noShows: Int,
    val cancelled: Int,
    val receivedCents: Long,
    val dueCents: Long,
    val closedAt: Long,
    val version: Long = 1
)

@Entity(tableName = "sync_baselines", indices = [Index(value = ["peerId"])])
data class SyncBaselineEntity(
    @PrimaryKey val key: String,
    val peerId: String,
    val recordType: String,
    val recordId: String,
    val version: Long,
    // O hash do conteúdo evita tratar edições de igual versão como iguais.
    // Em bancos antigos, hash vazio força resolução conservadora.
    @ColumnInfo(defaultValue = "''") val fingerprint: String = "",
    val syncedAt: Long = System.currentTimeMillis()
)
