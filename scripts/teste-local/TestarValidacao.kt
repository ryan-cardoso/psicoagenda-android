package br.com.psicoagenda.tests
import br.com.psicoagenda.data.*
import br.com.psicoagenda.backup.*

fun main() {
    var count = 0
    fun pass(text: String, block: () -> Unit) { block(); count++; println("OK $count: $text") }
    fun broken(text: String, s: Snapshot) = pass(text) { check(runCatching { ProductionBackupValidator.validate(s) }.isFailure) }
    val p1 = PatientEntity("p1", "Paciente fictício")
    val a1 = AppointmentEntity("a1", "p1", feeCents=12000)
    val pay = PaymentEntity("pay1", "a1", 5000)
    val good = Snapshot(patients=listOf(p1),appointments=listOf(a1),payments=listOf(pay))
    pass("backup íntegro é aceito") { ProductionBackupValidator.validate(good) }
    broken("IDs duplicados de pacientes",good.copy(patients=listOf(p1,p1)))
    broken("IDs duplicados de pagamentos",good.copy(payments=listOf(pay,pay)))
    broken("pagamento vinculado a sessão inexistente",good.copy(payments=listOf(pay.copy(appointmentId="not_found"))))
    broken("pagamentos acima do valor da sessão",good.copy(payments=listOf(pay.copy(amountCents=14000))))
    broken("data da sessão inválida",good.copy(appointments=listOf(a1.copy(date="not_date"))))
    broken("hora da sessão inválida",good.copy(appointments=listOf(a1.copy(time="26:00"))))
    broken("situação desconhecida",good.copy(appointments=listOf(a1.copy(status="INDEFINIDO"))))
    broken("valor negativo",good.copy(patients=listOf(p1.copy(defaultFeeCents=-1))))
    broken("nota clínica vinculada a outro paciente",good.copy(notes=listOf(ClinicalNoteEntity("n1","Texto",patientId="outro",appointmentId="a1"))))
    broken("nota clínica vazia",good.copy(notes=listOf(ClinicalNoteEntity("n1","  "))))
    broken("histórico clínico sem nota de origem",good.copy(revisions=listOf(ClinicalRevisionEntity("r1","Texto antigo"))))
    broken("anexo vazio",good.copy(documents=listOf(DocumentEntity("d1","Arquivo",encryptedByDatabaseBytes=byteArrayOf()))))
    broken("anexo acima do limite",good.copy(documents=listOf(DocumentEntity("d1","Arquivo",encryptedByDatabaseBytes=ByteArray(5*1024*1024+1)))))
    broken("fechamento mensal inválido",good.copy(closings=listOf(MonthlyClosingEntity("2026-13"))))
    broken("protocolo não suportado",good.copy(formatVersion=99))
    broken("registro da lista de espera sem paciente",good.copy(waiting=listOf(WaitlistEntity("w1",patientId="nao_existe"))))
    pass("histórico válido da nota clínica é aceito") {
        ProductionBackupValidator.validate(good.copy(notes=listOf(ClinicalNoteEntity("n1","Texto")),
            revisions=listOf(ClinicalRevisionEntity("r1","Versão antiga"))))
    }
    broken("dois agendamentos ativos com horários sobrepostos",
        good.copy(appointments=listOf(a1, a1.copy(id="a2",time="09:30"))))
    pass("consulta cancelada não ocupa horário histórico") {
        ProductionBackupValidator.validate(good.copy(appointments=listOf(a1, a1.copy(id="a2",time="09:30",status="CANCELADO"))))
    }
    broken("consulta atravessando meia-noite",
        good.copy(appointments=listOf(a1.copy(time="23:40"))))
    broken("consulta sobreposta ao bloqueio",
        good.copy(blocks=listOf(TimeBlockEntity("b1", startTime="09:20"))))
    broken("bloqueios simultâneos com IDs diferentes",
        good.copy(blocks=listOf(TimeBlockEntity("b1"), TimeBlockEntity("b2", startTime="10:15"))))
    broken("bloqueio atravessando meia-noite",
        good.copy(blocks=listOf(TimeBlockEntity("b1", startTime="23:40"))))
    println("PASSOU: $count cenários de validação de backup (regras extraídas do código real).")
}
