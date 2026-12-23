package br.com.psicoagenda.backup

import android.content.Context
import androidx.room.withTransaction
import br.com.psicoagenda.data.*
import br.com.psicoagenda.domain.ExpenseRules
import br.com.psicoagenda.security.SecureVault
import br.com.psicoagenda.sync.SyncMergeEngine
import br.com.psicoagenda.sync.SyncMergeResult
import com.google.gson.Gson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backup portátil precisa de senha própria e funciona em outro aparelho.
 * `expenses` fica por último com padrão vazio: backups antigos simplesmente não têm o campo. */
data class Snapshot(
    val formatVersion: Int,
    val createdAt: String,
    val patients: List<PatientEntity>,
    val appointments: List<AppointmentEntity>,
    val payments: List<PaymentEntity>,
    val blocks: List<TimeBlockEntity>,
    val notes: List<ClinicalNoteEntity>,
    val revisions: List<ClinicalRevisionEntity>,
    val documents: List<DocumentEntity>,
    val waiting: List<WaitlistEntity>,
    val closings: List<MonthlyClosingEntity>,
    val audit: List<AuditEventEntity>,
    val expenses: List<ExpenseEntity> = emptyList()
)

data class RestorePreview(val patients: Int, val appointments: Int, val notes: Int,
                          val payments: Int, val documents: Int, val expenses: Int)

object BackupManager {
    private const val MAX_FILE = 40 * 1024 * 1024
    private val gson = Gson()

    private suspend fun readSnapshot(dao: AppDao): Snapshot = Snapshot(
        3, Instant.now().toString(), dao.allPatients(), dao.allAppointments(),
        dao.allPayments(), dao.allBlocks(), dao.allNotes(), dao.allRevisions(), dao.allDocuments(),
        dao.allWaitlist(), dao.allClosings(), dao.allAudit(), dao.allExpenses()
    )

    /**
     * Backups criados antes das despesas de consultório não têm o campo "expenses".
     * Ao desserializar JSON antigo o Gson deixa a propriedade nula mesmo em tipo
     * não nulo do Kotlin; esta função normaliza antes de qualquer validação,
     * mantendo .psa exportados por versões anteriores plenamente utilizáveis.
     */
    internal fun legacyCompatible(s: Snapshot): Snapshot {
        val raw: List<ExpenseEntity>? = s.expenses
        return if (raw == null) s.copy(expenses = emptyList()) else s
    }

    suspend fun capture(db: AppDatabase): Snapshot = db.withTransaction { readSnapshot(db.dao()) }

    suspend fun createPortable(db: AppDatabase, password: CharArray): ByteArray = withContext(Dispatchers.Default) {
        // Limite também na saída: um backup criado aqui deve poder ser aberto depois.
        try {
            val json = gson.toJson(capture(db)).toByteArray(Charsets.UTF_8)
            val zipped = try {
                require(json.size <= MAX_FILE) { "Banco excede o tamanho permitido para backup portátil." }
                BoundedGzip.compress(json, MAX_FILE, 30 * 1024 * 1024)
            } finally { json.fill(0) }
            try {
                val envelope = PortableBackupCipher.encrypt(zipped, password)
                val output = gson.toJson(envelope).toByteArray(Charsets.UTF_8)
                require(output.size <= MAX_FILE) { "Backup criptografado excede 40 MB." }
                output
            } finally { zipped.fill(0) }
        } finally { password.fill('\u0000') }
    }

    suspend fun openPortable(bytes: ByteArray, password: CharArray): Snapshot = withContext(Dispatchers.Default) {
        try {
            require(bytes.size in 100..MAX_FILE) { "Tamanho de arquivo inválido ou excessivo." }
            val envelope = gson.fromJson(bytes.toString(Charsets.UTF_8), PortableEnvelope::class.java)
                ?: error("Arquivo sem cabeçalho.")
            val compressed = PortableBackupCipher.decrypt(envelope, password)
            try {
                val plain = BoundedGzip.decompress(compressed, MAX_FILE, MAX_FILE)
                val snap = try { gson.fromJson(String(plain, Charsets.UTF_8), Snapshot::class.java)
                    ?: error("Backup sem dados.") }
                    finally { plain.fill(0) }
                val normalized = legacyCompatible(snap)
                validate(normalized)
                normalized
            } finally { compressed.fill(0) }
        } catch (_: Exception) {
            throw IllegalArgumentException("Não foi possível abrir: senha incorreta, arquivo modificado ou formato inválido.")
        } finally { password.fill('\u0000') }
    }

    fun preview(s: Snapshot): RestorePreview = RestorePreview(s.patients.size, s.appointments.size,
        s.notes.size, s.payments.size, s.documents.size, s.expenses.size)

    /** Nunca apaga dados em duas etapas. O banco só muda se TODA a restauração for válida. */
    suspend fun replaceAll(db: AppDatabase, s: Snapshot) {
        validate(s)
        db.withTransaction {
            val dao = db.dao()
            replaceRowsInTransaction(dao, s, clearPeerBaselines = true)
            // Restauração de arquivo invalida TODAS as linhas-base anteriores.
            dao.addAudit(AuditEventEntity(UUID.randomUUID().toString(), System.currentTimeMillis(),
                "system", "backup", "RESTORE", "local", "Restauração completa confirmada"))
        }
    }

    /**
     * Sincronização ATÔMICA: lê o estado atual, recalcula conflitos, grava o resultado,
     * registra a auditoria e a linha-base COM UMA ÚNICA transação Room.
     * Se houver erro, nenhuma etapa da mesclagem é gravada.
     */
    suspend fun mergeFromPeer(db: AppDatabase, remote: Snapshot, peer: String,
                              resolutions: Map<String, String>, device: String): SyncMergeResult {
        require(peer.isNotBlank() && peer.length <= 128) { "Identificação do aparelho inválida." }
        // Aparelho antigo pode enviar snapshot sem o campo de despesas.
        val normalizedRemote = legacyCompatible(remote)
        validate(normalizedRemote)
        return db.withTransaction {
            val dao = db.dao()
            val actualLocal = readSnapshot(dao)
            val baseline = dao.baselinesForPeer(peer)
            val result = SyncMergeEngine.merge(actualLocal, normalizedRemote, baseline, resolutions)
            require(result.conflicts.isEmpty()) {
                "Os registros foram alterados ou existem conflitos ainda não resolvidos. Revise antes de aplicar."
            }
            validate(result.merged)
            replaceRowsInTransaction(dao, result.merged, clearPeerBaselines = false)
            for ((record, choice) in resolutions) {
                dao.addAudit(AuditEventEntity(UUID.randomUUID().toString(), System.currentTimeMillis(),
                    "sync", record, "MANUAL_RESOLUTION", device, "Escolha manual: $choice"))
            }
            dao.addAudit(AuditEventEntity(UUID.randomUUID().toString(), System.currentTimeMillis(),
                "sync", peer, "MERGE", device, "Transferência recebida de aparelho próximo"))
            // A linha-base representa o que o OUTRO aparelho enviou, não o banco mesclado.
            // Mantém as linhas-base de quaisquer outros aparelhos.
            dao.deleteBaselinesForPeer(peer)
            dao.upsertBaselines(SyncMergeEngine.newBaselines(peer, normalizedRemote))
            result
        }
    }

    /** Chame apenas dentro de db.withTransaction. */
    private suspend fun replaceRowsInTransaction(
        d: AppDao, s: Snapshot, clearPeerBaselines: Boolean
    ) {
        if (clearPeerBaselines) d.deleteBaselines()
        d.deleteClosings(); d.deleteAudit(); d.deleteDocuments(); d.deleteRevisions(); d.deleteNotes()
        d.deleteWaitlist(); d.deletePayments(); d.deleteExpenses()
        d.deleteBlocks(); d.deleteAppointments(); d.deletePatients()
        s.patients.forEach { d.insertPatient(it) }
        if (s.appointments.isNotEmpty()) d.insertAppointments(s.appointments)
        s.payments.forEach { d.insertPayment(it) }
        s.expenses.forEach { d.insertExpense(it) }
        s.blocks.forEach { d.insertBlock(it) }
        s.notes.forEach { d.insertNote(it) }
        s.revisions.forEach { d.insertRevision(it) }
        s.documents.forEach { d.insertDocument(it) }
        s.waiting.forEach { d.insertWaitlist(it) }
        s.closings.forEach { d.saveClosing(it) }
        s.audit.forEach { d.addAudit(it) }
    }

    /** Backup/sincronização são entradas externas: conferir integridade ANTES de substituir qualquer registro. */
    fun validate(s: Snapshot) {
        require(s.formatVersion == 3) { "Formato de dados incompatível." }
        fun idsUnique(ids: List<String>, label: String) {
            require(ids.all { it.isNotBlank() && it.length <= 180 } && ids.toSet().size == ids.size) {
                "$label: IDs ausentes ou repetidos."
            }
        }
        idsUnique(s.patients.map { it.id }, "Pacientes")
        idsUnique(s.appointments.map { it.id }, "Consultas")
        idsUnique(s.payments.map { it.id }, "Pagamentos")
        idsUnique(s.expenses.map { it.id }, "Despesas")
        idsUnique(s.blocks.map { it.id }, "Bloqueios")
        idsUnique(s.notes.map { it.id }, "Prontuários")
        idsUnique(s.revisions.map { it.id }, "Revisões")
        idsUnique(s.documents.map { it.id }, "Documentos")
        idsUnique(s.waiting.map { it.id }, "Lista de espera")
        idsUnique(s.closings.map { it.month }, "Fechamentos")
        idsUnique(s.audit.map { it.id }, "Auditoria")

        val patients = s.patients.map { it.id }.toSet()
        val appts = s.appointments.associateBy { it.id }
        val notes = s.notes.map { it.id }.toSet()
        require(s.patients.all { it.name.isNotBlank() && it.name.length <= 120 && it.defaultFeeCents >= 0L &&
            it.version > 0 && it.adminNotes.length <= 3000 }) { "Cadastro de paciente inválido." }
        require(s.appointments.all {
            it.patientId in patients && it.durationMinutes in 10..240 && it.feeCents >= 0L &&
                it.version > 0 && it.status in AppRepository.ALLOWED_STATUSES &&
                runCatching { LocalDate.parse(it.date); LocalTime.parse(it.time) }.isSuccess
        }) { "Consulta com dados inválidos ou sem paciente." }
        require(s.blocks.all { it.durationMinutes in 10..240 && it.version > 0 &&
            runCatching { LocalDate.parse(it.date); LocalTime.parse(it.startTime) }.isSuccess
        }) { "Bloqueio de horário inválido." }

        // Uma mesclagem pode adicionar consultas de IDs diferentes no MESMO horário.
        // Sem esta verificação, o sync diria "sucesso" e deixaria a agenda duplicada.
        // Datas históricas CANCELADAS/REMARCADAS não ocupam horário.
        val occupied = setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "REALIZADO", "FALTOU")
        data class Interval(val begin: Int, val end: Int)
        fun interval(time: String, duration: Int): Interval {
            val start = LocalTime.parse(time).toSecondOfDay() / 60
            return Interval(start, start + duration)
        }
        fun collides(a: Interval, b: Interval) = a.begin < b.end && b.begin < a.end
        require(s.appointments.all { interval(it.time, it.durationMinutes).end <= 1440 } &&
            s.blocks.all { interval(it.startTime, it.durationMinutes).end <= 1440 }) {
            "Consulta ou bloqueio atravessa a meia-noite."
        }
        for ((day, appointments) in s.appointments.filter { it.status in occupied }.groupBy { it.date }) {
            val slots = appointments.map { interval(it.time, it.durationMinutes) }
            for (i in slots.indices) for (j in i + 1 until slots.size) {
                require(!collides(slots[i], slots[j])) {
                    "Conflito de agenda em $day: duas consultas ocupam o mesmo horário. Corrija antes de importar/sincronizar."
                }
            }
            for (block in s.blocks.filter { it.date == day }) {
                require(slots.none { collides(it, interval(block.startTime, block.durationMinutes)) }) {
                    "Conflito em $day: consulta coincide com horário bloqueado. Corrija antes de importar/sincronizar."
                }
            }
        }
        for ((day, blocks) in s.blocks.groupBy { it.date }) {
            val slots = blocks.map { interval(it.startTime, it.durationMinutes) }
            for (i in slots.indices) for (j in i + 1 until slots.size) {
                require(!collides(slots[i], slots[j])) { "Conflito entre bloqueios em $day." }
            }
        }
        require(s.payments.all { it.appointmentId in appts && it.amountCents > 0L && it.version > 0 &&
            runCatching { LocalDate.parse(it.paidOn) }.isSuccess }) { "Pagamento inválido." }
        val bySession = s.payments.groupBy { it.appointmentId }
        require(bySession.all { (id, list) ->
            val fee = requireNotNull(appts[id]).feeCents
            list.fold(0L) { total, payment -> Math.addExact(total, payment.amountCents) } <= fee
        }) { "Pagamentos superiores ao valor da consulta." }
        require(s.expenses.all { it.amountCents > 0L && ExpenseRules.isKnown(it.category) &&
            it.version > 0 && it.memo.length <= 300 &&
            runCatching { LocalDate.parse(it.date) }.isSuccess
        }) { "Despesa do consultório inválida." }
        require(s.notes.all { it.patientId in patients && it.version > 0 && it.content.isNotBlank() &&
            it.content.length <= 25_000 && (it.appointmentId == null ||
                appts[it.appointmentId]?.patientId == it.patientId) &&
            runCatching { LocalDate.parse(it.date) }.isSuccess
        }) { "Prontuário inválido ou associado a outro paciente." }
        require(s.revisions.all { it.noteId in notes && it.oldVersion > 0 }) { "Histórico de prontuário inválido." }
        require(s.documents.all { it.patientId in patients && it.version > 0 &&
            it.encryptedByDatabaseBytes.size in 1..(5 * 1024 * 1024) }) { "Documento inválido." }
        require(s.waiting.all { it.patientId in patients && it.version > 0 }) { "Lista de espera inválida." }
        require(s.closings.all { it.version > 0 && runCatching { YearMonth.parse(it.month) }.isSuccess }) {
            "Fechamento mensal inválido."
        }
    }

}
