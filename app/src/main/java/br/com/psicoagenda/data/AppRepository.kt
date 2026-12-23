package br.com.psicoagenda.data

import androidx.room.withTransaction
import br.com.psicoagenda.domain.AppointmentPolicy
import br.com.psicoagenda.domain.ClosingCharge
import br.com.psicoagenda.domain.ClosingReceipt
import br.com.psicoagenda.domain.ExpenseRules
import br.com.psicoagenda.domain.FinancialRules
import br.com.psicoagenda.domain.SeriesOccurrence
import br.com.psicoagenda.domain.MoneyRules
import br.com.psicoagenda.domain.SchedulingRules
import br.com.psicoagenda.domain.Slot
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * Operações transacionais; a chave do banco só é disponibilizada após desbloqueio.
 * Para prontuários reais ainda é necessária validação independente no Android.
 */
class AppRepository(private val database: AppDatabase, private val deviceId: String = "local") {
    val dao = database.dao()
    val patients = dao.observePatients()
    val appointments = dao.observeAppointments()
    val payments = dao.observePayments()
    val expenses = dao.observeExpenses()
    val blocks = dao.observeBlocks()
    val notes = dao.observeNotes()
    val documents = dao.observeDocuments()
    val revisions = dao.observeRevisions()
    val waitlist = dao.observeWaitlist()
    val closings = dao.observeClosings()

    private suspend fun audit(type: String, id: String, action: String, description: String) {
        dao.addAudit(AuditEventEntity(UUID.randomUUID().toString(), System.currentTimeMillis(), type, id, action, deviceId, description))
    }

    suspend fun savePatient(id: String?, name: String, phone: String, modality: String, fee: String,
        email: String = "", birthDate: String = "", guardian: String = "",
        emergencyContact: String = "", adminNotes: String = "",
        colorArgb: Long = 0xFF5967A8) {
        val cleanName = name.trim()
        if (birthDate.isNotBlank()) {
            require(LocalDate.parse(birthDate) <= LocalDate.now()) { "Data de nascimento futura ou inválida." }
        }
        require(email.length <= 180 && phone.length <= 60 && adminNotes.length <= 3000) { "Dados administrativos muito longos." }
        require(cleanName.length in 2..120) { "Informe um nome com pelo menos 2 caracteres." }
        require(modality in listOf("PRESENCIAL", "ONLINE", "HIBRIDO"))
        val feeCents = MoneyRules.parseCents(fee)
        require(colorArgb in 0..0xFFFFFFFFL) { "Cor inválida." }
        database.withTransaction {
            if (id == null) {
                val newId = UUID.randomUUID().toString()
                dao.insertPatient(PatientEntity(
                    id = newId,
                    name = cleanName,
                    phone = phone.trim(),
                    modality = modality,
                    defaultFeeCents = feeCents, email = email.trim(), birthDate = birthDate,
                    guardian = guardian.trim(), emergencyContact = emergencyContact.trim(), adminNotes = adminNotes.trim(),
                    colorArgb = colorArgb
                ))
                audit("patient", newId, "CREATE", "Cadastro administrativo criado")
            } else {
                val previous = dao.findPatient(id) ?: error("Paciente não encontrado.")
                dao.updatePatient(previous.copy(
                    name = cleanName,
                    phone = phone.trim(),
                    modality = modality,
                    defaultFeeCents = feeCents, email = email.trim(), birthDate = birthDate,
                    guardian = guardian.trim(), emergencyContact = emergencyContact.trim(), adminNotes = adminNotes.trim(),
                    colorArgb = colorArgb, updatedAt = System.currentTimeMillis(), version = previous.version + 1
                ))
                audit("patient", id, "UPDATE", "Cadastro administrativo alterado")
            }
        }
    }

    suspend fun archivePatient(id: String) {
        database.withTransaction {
            val current = dao.findPatient(id) ?: error("Paciente não encontrado.")
            dao.updatePatient(current.copy(archived = true, updatedAt = System.currentTimeMillis(), version = current.version + 1))
            audit("patient", id, "ARCHIVE", "Paciente arquivado sem exclusão do histórico")
        }
    }

    data class ScheduleResult(val created: Int, val skippedDates: List<LocalDate>)

    suspend fun schedule(
        patientId: String,
        date: LocalDate,
        time: LocalTime,
        durationMinutes: Int,
        feeText: String,
        additionalSessions: Int, intervalWeeks: Int = 1,
        workStart: LocalTime = LocalTime.of(8, 0), workEnd: LocalTime = LocalTime.of(19, 0)
    ): ScheduleResult {
        require(date >= LocalDate.now()) { "Escolha hoje ou uma data futura." }
        val slot = Slot(date, time, durationMinutes)
        SchedulingRules.validateSlot(slot)
        require(SchedulingRules.withinWorkingHours(slot, workStart, workEnd)) {
            "Horário fora do expediente configurado."
        }
        val fee = MoneyRules.parseCents(feeText)
        val dates = SchedulingRules.weeklyDates(date, additionalSessions, intervalWeeks)
        return database.withTransaction {
            val patient = dao.findPatient(patientId)
                ?: throw IllegalArgumentException("Paciente não encontrado.")
            require(!patient.archived) { "Paciente arquivado não pode receber novos agendamentos." }
            val skipped = mutableListOf<LocalDate>()
            val created = mutableListOf<AppointmentEntity>()
            val recurrenceId = if (additionalSessions > 0) UUID.randomUUID().toString() else null
            for ((index, day) in dates.withIndex()) {
                val candidate = Slot(day, time, durationMinutes)
                val existing = dao.appointmentsOn(day.toString()).any { appt ->
                    appt.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(candidate, appt.toSlot())
                }
                val blocked = dao.blocksOn(day.toString()).any { block ->
                    SchedulingRules.overlaps(candidate, block.toSlot())
                }
                if (existing || blocked) {
                    if (index == 0) throw IllegalArgumentException(
                        "Horário inicial ocupado. Escolha outra data ou horário."
                    )
                    skipped += day
                    continue
                }
                created += AppointmentEntity(
                    id = UUID.randomUUID().toString(),
                    patientId = patientId,
                    date = day.toString(),
                    time = time.toString(),
                    durationMinutes = durationMinutes,
                    feeCents = fee,
                    recurrenceId = recurrenceId
                )
            }
            if (created.isNotEmpty()) {
                dao.insertAppointments(created)
                created.forEach { audit("appointment", it.id, "CREATE", "Sessão criada em ${it.date} ${it.time}") }
            }
            ScheduleResult(created.size, skipped)
        }
    }

    /** Edição atômica de uma consulta ou das futuras ocorrências ativas da mesma série.
     * Nunca altera silenciosamente sessões já realizadas, canceladas ou remarcadas. */
    suspend fun editAppointment(
        id: String, date: LocalDate, time: LocalTime, duration: Int, feeText: String,
        futureSeries: Boolean = false,
        workStart: LocalTime = LocalTime.of(8, 0), workEnd: LocalTime = LocalTime.of(19, 0)
    ): Int {
        require(date >= LocalDate.now()) { "A nova data deve ser hoje ou no futuro." }
        val proposed = Slot(date, time, duration)
        SchedulingRules.validateSlot(proposed)
        require(SchedulingRules.withinWorkingHours(proposed, workStart, workEnd)) {
            "Novo horário fora do expediente."
        }
        val cents = MoneyRules.parseCents(feeText)
        return database.withTransaction {
            val current = dao.findAppointment(id) ?: error("Consulta não encontrada.")
            require(current.status in setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "AGUARDANDO_REMARCACAO")) {
                "Essa consulta já tem histórico encerrado; use um novo agendamento."
            }
            val candidates = if (futureSeries && current.recurrenceId != null) {
                dao.allAppointments().filter { it.recurrenceId == current.recurrenceId && it.date >= current.date }
            } else emptyList()
            val editDates = AppointmentPolicy.editDates(current.toOccurrence(),
                candidates.map { it.toOccurrence() }, date, futureSeries)
            val originals = candidates.associateBy { it.id } + (current.id to current)
            val changes = editDates.map { (id, newDate) ->
                val old = originals.getValue(id)
                old.copy(date = newDate.toString(), time = time.toString(),
                    durationMinutes = duration, feeCents = cents, version = old.version + 1,
                    updatedAt = System.currentTimeMillis())
            }
            val affectedIds = changes.map { it.id }.toSet()
            for (candidate in changes) {
                val slot = candidate.toSlot()
                require(dao.appointmentsOn(candidate.date).none {
                    it.id !in affectedIds && it.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(slot, it.toSlot())
                }) { "Conflito na data ${candidate.date}; nenhuma alteração foi salva." }
                require(dao.blocksOn(candidate.date).none { SchedulingRules.overlaps(slot, it.toSlot()) }) {
                    "Horário bloqueado na data ${candidate.date}; nenhuma alteração foi salva."
                }
                require(SchedulingRules.withinWorkingHours(slot, workStart, workEnd)) {
                    "Fora do expediente na data ${candidate.date}."
                }
                require(dao.amountPaid(candidate.id) <= cents) {
                    "O novo valor é menor que um pagamento registrado na data ${candidate.date}."
                }
            }
            for (i in changes.indices) for (j in i + 1 until changes.size) {
                val a = changes[i]; val b = changes[j]
                require(a.date != b.date || !SchedulingRules.overlaps(a.toSlot(), b.toSlot())) {
                    "Duas consultas da mesma série ficariam sobrepostas."
                }
            }
            changes.forEach { changed ->
                val original = originals.getValue(changed.id)
                dao.updateAppointment(changed)
                audit("appointment", changed.id, "EDIT", "De ${original.date} ${original.time} para ${changed.date} ${changed.time}; valor atualizado")
            }
            changes.size
        }
    }

    suspend fun blockTime(date: LocalDate, time: LocalTime, duration: Int, reason: String) {
        require(date >= LocalDate.now()) { "Bloqueie um horário de hoje ou do futuro." }
        val slot = Slot(date, time, duration)
        SchedulingRules.validateSlot(slot)
        database.withTransaction {
            require(dao.appointmentsOn(date.toString()).none {
                it.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(slot, it.toSlot())
            }) { "Há uma consulta ocupando esse horário." }
            require(dao.blocksOn(date.toString()).none { SchedulingRules.overlaps(slot, it.toSlot()) }) {
                "Esse horário já está bloqueado."
            }
            val id = UUID.randomUUID().toString()
            dao.insertBlock(TimeBlockEntity(
                id = id,
                date = date.toString(), startTime = time.toString(),
                durationMinutes = duration, reason = reason.trim().ifBlank { "Indisponível" }
            ))
            audit("block", id, "CREATE", "Horário bloqueado em $date $time")
        }
    }

    suspend fun blockRange(first: LocalDate, days: Int, start: LocalTime,
                           duration: Int, reason: String): Pair<Int, Int> {
        require(first >= LocalDate.now()) { "Não é possível bloquear datas passadas." }
        require(days in 1..60) { "Escolha de 1 a 60 dias consecutivos." }
        SchedulingRules.validateSlot(Slot(first, start, duration))
        return database.withTransaction {
            var added = 0
            var skipped = 0
            repeat(days) { offset ->
                val date = first.plusDays(offset.toLong())
                val slot = Slot(date, start, duration)
                val occupied = dao.appointmentsOn(date.toString()).any {
                    it.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(slot, it.toSlot())
                } || dao.blocksOn(date.toString()).any { SchedulingRules.overlaps(slot, it.toSlot()) }
                if (occupied) skipped++ else {
                    val id = UUID.randomUUID().toString()
                    dao.insertBlock(TimeBlockEntity(id, date.toString(), start.toString(), duration,
                        reason.trim().ifBlank { "Indisponível" }))
                    audit("block", id, "CREATE", "Bloqueio de período em $date")
                    added++
                }
            }
            added to skipped
        }
    }

    suspend fun changeStatus(id: String, status: String) {
        require(status in ALLOWED_STATUSES && AppointmentPolicy.canChangeStatus(status)) {
            "Use o fluxo próprio para remarcar uma consulta."
        }
        database.withTransaction {
            val current = requireNotNull(dao.findAppointment(id)) { "Consulta não encontrada." }
            require(AppointmentPolicy.canChangeStatus(current.status)) {
                "Finalize a remarcação pela agenda para preservar o histórico."
            }
            require(!(status == "CANCELADO" && dao.amountPaid(id) > 0L)) {
                "Há um pagamento registrado; resolva a situação financeira antes de cancelar."
            }
            if (current.status == status) return@withTransaction
            // Reativar uma consulta cancelada não pode criar dois atendimentos no mesmo horário.
            if (status in OCCUPIED_STATUSES && current.status !in OCCUPIED_STATUSES) {
                val slot = current.toSlot()
                require(dao.appointmentsOn(current.date).none {
                    it.id != id && it.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(slot, it.toSlot())
                }) { "Esse horário passou a estar ocupado por outra consulta." }
                require(dao.blocksOn(current.date).none {
                    SchedulingRules.overlaps(slot, it.toSlot())
                }) { "Esse horário foi bloqueado." }
            }
            dao.updateAppointmentStatus(id, status, System.currentTimeMillis())
            audit("appointment", id, "STATUS", "Situação alterada de ${current.status} para $status")
        }
    }

    suspend fun registerPayment(appointmentId: String, amount: String, date: LocalDate, method: String) {
        val cents = MoneyRules.parseCents(amount)
        require(cents > 0) { "O pagamento precisa ser maior que zero." }
        require(date <= LocalDate.now()) { "Não registre recebimento em data futura." }
        database.withTransaction {
            val appt = dao.findAppointment(appointmentId) ?: error("Consulta não encontrada.")
            require(AppointmentPolicy.canRegisterPayment(appt.status)) {
                "Sessão cancelada ou remarcada não recebe novos pagamentos; abra a sessão ativa."
            }
            val current = dao.amountPaid(appointmentId)
            require(cents <= appt.feeCents - current) { "O valor ultrapassa o saldo da consulta." }
            val paymentId = UUID.randomUUID().toString()
            dao.insertPayment(PaymentEntity(
                id = paymentId,
                appointmentId = appointmentId,
                amountCents = cents,
                paidOn = date.toString(),
                method = method
            ))
            audit("payment", paymentId, "CREATE", "Recebimento registrado para $appointmentId; valor em centavos: $cents")
        }
    }

    /** Despesa administrativa do consultório; nunca cria vínculo com paciente ou prontuário. */
    suspend fun addExpense(date: LocalDate, amount: String, category: String, memo: String) {
        val cents = MoneyRules.parseCents(amount)
        require(cents > 0L) { "A despesa precisa ser maior que zero." }
        require(ExpenseRules.isKnown(category)) { "Categoria de despesa inválida." }
        require(date <= LocalDate.now()) { "Não registre despesa em data futura." }
        val cleanMemo = memo.trim()
        require(cleanMemo.length <= 300) { "Descrição muito longa (máximo de 300 caracteres)." }
        database.withTransaction {
            val id = UUID.randomUUID().toString()
            dao.insertExpense(ExpenseEntity(
                id = id,
                date = date.toString(),
                amountCents = cents,
                category = category,
                memo = cleanMemo
            ))
            audit("expense", id, "CREATE",
                "Despesa de ${ExpenseRules.label(category)} registrada em $date; valor em centavos: $cents")
        }
    }

    /** Dados totalmente fictícios para demonstrar a interface; não contém prontuário. */
    suspend fun insertDemoData() {
        database.withTransaction {
            require(dao.findPatient("demo-patient-01") == null) { "Os exemplos já foram inseridos." }
            val now = LocalDate.now()
            val people = listOf(
                PatientEntity("demo-patient-01", "Ana Exemplo", "", "ONLINE", 15000),
                PatientEntity("demo-patient-02", "Bruno Teste", "", "PRESENCIAL", 12000),
                PatientEntity("demo-patient-03", "Carla Demonstração", "", "HIBRIDO", 10000)
            )
            people.forEach { dao.insertPatient(it) }
            val appointments = listOf(
                AppointmentEntity("demo-appt-01", people[0].id, now.minusDays(1).toString(), "09:00", 50, 15000, "REALIZADO"),
                AppointmentEntity("demo-appt-02", people[1].id, now.toString(), "14:00", 50, 12000, "AGENDADO"),
                AppointmentEntity("demo-appt-03", people[2].id, now.plusDays(1).toString(), "10:00", 50, 10000, "CONFIRMADO")
            )
            dao.insertAppointments(appointments)
            dao.insertPayment(PaymentEntity("demo-payment-01", appointments[0].id, 7500, now.toString(), "Pix"))
        }
    }


    /** Criar evolução clínica em tabela independente, nunca como uma sessão fictícia. */
    suspend fun saveClinicalNote(id: String?, patientId: String, date: LocalDate, content: String,
                                 appointmentId: String? = null) {
        val trimmed = content.trim()
        require(trimmed.isNotBlank()) { "O registro clínico não pode ficar vazio." }
        require(trimmed.length <= 25000) { "O registro deve ter no máximo 25 mil caracteres." }
        database.withTransaction {
            requireNotNull(dao.findPatient(patientId)) { "Paciente não encontrado." }
            if (appointmentId != null) {
                require(dao.findAppointment(appointmentId)?.patientId == patientId) { "Sessão não pertence a este paciente." }
            }
            if (id == null) {
                val newId = UUID.randomUUID().toString()
                dao.insertNote(ClinicalNoteEntity(newId, patientId, appointmentId, date.toString(), trimmed))
                audit("clinical", newId, "CREATE", "Registro clínico criado")
            } else {
                val previous = dao.findNote(id) ?: error("Registro não encontrado.")
                require(previous.patientId == patientId) { "Paciente divergente." }
                dao.insertRevision(ClinicalRevisionEntity(UUID.randomUUID().toString(), id,
                    previous.date, previous.content, previous.version))
                dao.updateNote(previous.copy(date = date.toString(), content = trimmed,
                    updatedAt = System.currentTimeMillis(), version = previous.version + 1))
                audit("clinical", id, "UPDATE", "Registro clínico alterado (versão ${previous.version + 1})")
            }
        }
    }

    suspend fun addDocument(patientId: String, name: String, mime: String, bytes: ByteArray) {
        require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "Arquivo deve ter até 5 MB." }
        require(name.isNotBlank() && name.length <= 150) { "Nome do arquivo inválido." }
        database.withTransaction {
            requireNotNull(dao.findPatient(patientId)) { "Paciente não encontrado." }
            val id = UUID.randomUUID().toString()
            dao.insertDocument(DocumentEntity(id, patientId, name, mime, bytes.clone()))
            audit("document", id, "CREATE", "Documento incluído")
        }
    }

    suspend fun addToWaitlist(patientId: String, days: String, period: String, note: String) {
        require(period in setOf("MANHA", "TARDE", "NOITE", "QUALQUER")) { "Período inválido." }
        database.withTransaction {
            requireNotNull(dao.findPatient(patientId)) { "Paciente não encontrado." }
            val id = UUID.randomUUID().toString()
            dao.insertWaitlist(WaitlistEntity(id, patientId, days, period, note.trim()))
            audit("waitlist", id, "CREATE", "Incluído na lista de espera")
        }
    }

    suspend fun finishWaiting(id: String) {
        database.withTransaction {
            val item = dao.allWaitlist().firstOrNull { it.id == id } ?: error("Solicitação não encontrada.")
            dao.updateWaitlist(item.copy(active = false, updatedAt = System.currentTimeMillis(), version = item.version + 1))
            audit("waitlist", id, "CLOSE", "Solicitação da lista de espera encerrada")
        }
    }

    /** Preserva a sessão original; o próximo atendimento tem identificador próprio. */
    suspend fun reschedule(id: String, newDate: LocalDate?, newTime: LocalTime?,
        workStart: LocalTime = LocalTime.of(8, 0), workEnd: LocalTime = LocalTime.of(19, 0)) {
        database.withTransaction {
            val old = dao.findAppointment(id) ?: error("Sessão não encontrada.")
            require(old.status in setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "AGUARDANDO_REMARCACAO")) {
                "Sessões encerradas não podem ser remarcadas; crie um novo agendamento."
            }
            if (newDate == null || newTime == null) {
                dao.updateAppointment(old.copy(status = "AGUARDANDO_REMARCACAO",
                    updatedAt = System.currentTimeMillis(), version = old.version + 1))
                audit("appointment", id, "RESCHEDULE_PENDING", "Aguardando novo dia e horário")
                return@withTransaction
            }
            require(newDate >= LocalDate.now()) { "Informe um dia de hoje em diante." }
            val proposed = Slot(newDate, newTime, old.durationMinutes)
            val original = old.toSlot()
            require(AppointmentPolicy.canRescheduleTo(old.status, original, proposed)) {
                "Escolha uma nova data ou um novo horário diferente do original."
            }
            SchedulingRules.validateSlot(proposed)
            require(SchedulingRules.withinWorkingHours(proposed, workStart, workEnd)) {
                "A nova consulta está fora do expediente configurado."
            }
            require(dao.appointmentsOn(newDate.toString()).none {
                it.id != id && it.status in OCCUPIED_STATUSES && SchedulingRules.overlaps(proposed, it.toSlot())
            }) { "Existe outra sessão nesse horário." }
            require(dao.blocksOn(newDate.toString()).none { SchedulingRules.overlaps(proposed, it.toSlot()) }) {
                "Horário bloqueado."
            }
            if (proposed == original) {
                dao.updateAppointmentStatus(id, "AGENDADO", System.currentTimeMillis())
                audit("appointment", id, "RESCHEDULE_RESUMED", "Consulta retomada no horário original")
                return@withTransaction
            }
            require(dao.amountPaid(id) == 0L) {
                "Há pagamentos vinculados à sessão; ajuste financeiro antes da remarcação."
            }
            val newId = UUID.randomUUID().toString()
            val replacement = old.copy(id = newId, date = newDate.toString(), time = newTime.toString(),
                status = "AGENDADO", rescheduledFrom = id, rescheduledTo = null,
                createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis(), version = 1)
            dao.updateAppointment(old.copy(status = "REMARCADO", rescheduledTo = newId,
                updatedAt = System.currentTimeMillis(), version = old.version + 1))
            dao.insertAppointments(listOf(replacement))
            audit("appointment", id, "RESCHEDULE", "Remarcada para $newId")
            audit("appointment", newId, "CREATE", "Criada pela remarcação de $id")
        }
    }

    suspend fun setNoShowCharge(id: String, charge: Boolean) {
        database.withTransaction {
            val appt = dao.findAppointment(id) ?: error("Sessão não encontrada.")
            require(appt.status == "FALTOU") { "Esta decisão de cobrança é destinada às faltas." }
            dao.updateAppointment(appt.copy(chargeNoShow = charge,
                updatedAt = System.currentTimeMillis(), version = appt.version + 1))
            audit("appointment", id, "CHARGE_POLICY", "Cobrança por falta: $charge")
        }
    }

    suspend fun closeMonth(month: String) {
        val ym = java.time.YearMonth.parse(month)
        require(!ym.isAfter(java.time.YearMonth.now())) { "Não feche meses futuros." }
        database.withTransaction {
            val appts = dao.allAppointments().filter { it.date.startsWith(month) }
            val summary = FinancialRules.closing(ym, appts.map {
                ClosingCharge(it.id, LocalDate.parse(it.date), it.feeCents, it.status, it.chargeNoShow)
            }, dao.allPayments().map {
                ClosingReceipt(it.appointmentId, LocalDate.parse(it.paidOn), it.amountCents)
            })
            val existing = dao.allClosings().firstOrNull { it.month == month }
            require(existing == null) { "Este mês já foi fechado. O fechamento histórico é imutável; confira os novos lançamentos nos relatórios atuais." }
            dao.saveClosing(MonthlyClosingEntity(month, appts.count { it.status == "REALIZADO" },
                appts.count { it.status == "FALTOU" }, appts.count { it.status == "CANCELADO" },
                summary.receivedCents, summary.dueCents, System.currentTimeMillis(), 1))
            audit("closing", month, "CREATE", "Fechamento original do período registrado e preservado")
        }
    }

    private fun AppointmentEntity.toOccurrence() =
        SeriesOccurrence(id, LocalDate.parse(date), recurrenceId, status)

    private fun AppointmentEntity.toSlot() =
        Slot(LocalDate.parse(date), LocalTime.parse(time), durationMinutes)
    private fun TimeBlockEntity.toSlot() =
        Slot(LocalDate.parse(date), LocalTime.parse(startTime), durationMinutes)

    companion object {
        val OCCUPIED_STATUSES = setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "REALIZADO", "FALTOU")
        val ALLOWED_STATUSES = setOf("AGENDADO", "CONFIRMADO", "PENDENTE", "REALIZADO", "FALTOU", "CANCELADO", "REMARCADO", "AGUARDANDO_REMARCACAO")
    }
}
