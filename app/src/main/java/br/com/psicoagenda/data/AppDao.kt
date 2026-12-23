package br.com.psicoagenda.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM patients ORDER BY archived ASC, name COLLATE NOCASE")
    fun observePatients(): Flow<List<PatientEntity>>
    @Query("SELECT * FROM appointments ORDER BY date, time")
    fun observeAppointments(): Flow<List<AppointmentEntity>>
    @Query("SELECT * FROM payments ORDER BY paidOn DESC, createdAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>
    @Query("SELECT * FROM expenses ORDER BY date DESC, createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>
    @Query("SELECT * FROM time_blocks ORDER BY date, startTime")
    fun observeBlocks(): Flow<List<TimeBlockEntity>>
    @Query("SELECT * FROM clinical_notes ORDER BY date DESC, createdAt DESC")
    fun observeNotes(): Flow<List<ClinicalNoteEntity>>
    @Query("SELECT * FROM clinical_note_revisions ORDER BY changedAt DESC")
    fun observeRevisions(): Flow<List<ClinicalRevisionEntity>>
    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    fun observeDocuments(): Flow<List<DocumentEntity>>
    @Query("SELECT * FROM waitlist ORDER BY active DESC, createdAt")
    fun observeWaitlist(): Flow<List<WaitlistEntity>>
    @Query("SELECT * FROM monthly_closings ORDER BY month DESC")
    fun observeClosings(): Flow<List<MonthlyClosingEntity>>

    @Query("SELECT * FROM appointments WHERE date = :date")
    suspend fun appointmentsOn(date: String): List<AppointmentEntity>
    @Query("SELECT * FROM time_blocks WHERE date = :date")
    suspend fun blocksOn(date: String): List<TimeBlockEntity>
    @Query("SELECT * FROM appointments WHERE id = :id LIMIT 1")
    suspend fun findAppointment(id: String): AppointmentEntity?
    @Query("SELECT * FROM patients WHERE id = :id LIMIT 1")
    suspend fun findPatient(id: String): PatientEntity?
    @Query("SELECT * FROM clinical_notes WHERE id = :id LIMIT 1")
    suspend fun findNote(id: String): ClinicalNoteEntity?
    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun findDocument(id: String): DocumentEntity?
    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM payments WHERE appointmentId = :id")
    suspend fun amountPaid(id: String): Long

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPatient(patient: PatientEntity)
    @Update suspend fun updatePatient(patient: PatientEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAppointments(items: List<AppointmentEntity>)
    @Update suspend fun updateAppointment(item: AppointmentEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPayment(payment: PaymentEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertExpense(expense: ExpenseEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertBlock(block: TimeBlockEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertNote(note: ClinicalNoteEntity)
    @Update suspend fun updateNote(note: ClinicalNoteEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertRevision(item: ClinicalRevisionEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertDocument(document: DocumentEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertWaitlist(item: WaitlistEntity)
    @Update suspend fun updateWaitlist(item: WaitlistEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun addAudit(event: AuditEventEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun saveClosing(closing: MonthlyClosingEntity)
    @Query("UPDATE appointments SET status = :status, updatedAt = :updatedAt, version = version + 1 WHERE id = :id")
    suspend fun updateAppointmentStatus(id: String, status: String, updatedAt: Long)

    @Query("SELECT * FROM sync_baselines WHERE peerId = :peerId")
    suspend fun baselinesForPeer(peerId: String): List<SyncBaselineEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBaselines(items: List<SyncBaselineEntity>)
    @Query("DELETE FROM sync_baselines") suspend fun deleteBaselines()
    @Query("DELETE FROM sync_baselines WHERE peerId = :peerId")
    suspend fun deleteBaselinesForPeer(peerId: String)
    @Query("SELECT * FROM patients") suspend fun allPatients(): List<PatientEntity>
    @Query("SELECT * FROM appointments") suspend fun allAppointments(): List<AppointmentEntity>
    @Query("SELECT * FROM payments") suspend fun allPayments(): List<PaymentEntity>
    @Query("SELECT * FROM expenses") suspend fun allExpenses(): List<ExpenseEntity>
    @Query("SELECT * FROM time_blocks") suspend fun allBlocks(): List<TimeBlockEntity>
    @Query("SELECT * FROM clinical_notes") suspend fun allNotes(): List<ClinicalNoteEntity>
    @Query("SELECT * FROM clinical_note_revisions") suspend fun allRevisions(): List<ClinicalRevisionEntity>
    @Query("SELECT * FROM documents") suspend fun allDocuments(): List<DocumentEntity>
    @Query("SELECT * FROM waitlist") suspend fun allWaitlist(): List<WaitlistEntity>
    @Query("SELECT * FROM monthly_closings") suspend fun allClosings(): List<MonthlyClosingEntity>
    @Query("SELECT * FROM audit_events") suspend fun allAudit(): List<AuditEventEntity>
    @Query("DELETE FROM monthly_closings") suspend fun deleteClosings()
    @Query("DELETE FROM audit_events") suspend fun deleteAudit()
    @Query("DELETE FROM clinical_note_revisions") suspend fun deleteRevisions()
    @Query("DELETE FROM documents") suspend fun deleteDocuments()
    @Query("DELETE FROM clinical_notes") suspend fun deleteNotes()
    @Query("DELETE FROM waitlist") suspend fun deleteWaitlist()
    @Query("DELETE FROM payments") suspend fun deletePayments()
    @Query("DELETE FROM expenses") suspend fun deleteExpenses()
    @Query("DELETE FROM time_blocks") suspend fun deleteBlocks()
    @Query("DELETE FROM appointments") suspend fun deleteAppointments()
    @Query("DELETE FROM patients") suspend fun deletePatients()
}
