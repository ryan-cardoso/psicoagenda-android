package br.com.psicoagenda.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.domain.AppointmentPolicy
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.data.PaymentEntity
import br.com.psicoagenda.data.AppRepository
import br.com.psicoagenda.domain.ExpenseRules
import br.com.psicoagenda.domain.SchedulingRules
import br.com.psicoagenda.domain.Slot
import br.com.psicoagenda.export.ReceiptGenerator
import br.com.psicoagenda.export.ReceiptRules
import br.com.psicoagenda.export.ReportExporter
import br.com.psicoagenda.notify.WhatsAppLauncher
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun DateButton(date: LocalDate, onSelect: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        DatePickerDialog(context, { _, year, monthIndex, day ->
            onSelect(LocalDate.of(year, monthIndex + 1, day))
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }) { Text(shortDate(date)) }
}

@Composable
private fun TimeButton(time: LocalTime, onSelect: (LocalTime) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, hour, minute ->
            onSelect(LocalTime.of(hour, minute))
        }, time.hour, time.minute, true).show()
    }) { Text(time.toString()) }
}

@Composable
private fun SelectionButton(
    title: String, selected: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(options.firstOrNull { it.first == selected }?.second ?: "Selecionar")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (code, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        expanded = false
                        onSelect(code)
                    })
                }
            }
        }
    }
}

@Composable
fun PatientFormDialog(current: PatientEntity?, vm: MainViewModel, onDismiss: () -> Unit) {
    var name by remember(current?.id) { mutableStateOf(current?.name.orEmpty()) }
    var phone by remember(current?.id) { mutableStateOf(current?.phone.orEmpty()) }
    var modality by remember(current?.id) { mutableStateOf(current?.modality ?: "PRESENCIAL") }
    var fee by remember(current?.id) { mutableStateOf(current?.let { moneyInput(it.defaultFeeCents) } ?: "120,00") }
    var email by remember(current?.id) { mutableStateOf(current?.email.orEmpty()) }
    var birth by remember(current?.id) { mutableStateOf(current?.birthDate.orEmpty()) }
    var guardian by remember(current?.id) { mutableStateOf(current?.guardian.orEmpty()) }
    var emergency by remember(current?.id) { mutableStateOf(current?.emergencyContact.orEmpty()) }
    var adminNotes by remember(current?.id) { mutableStateOf(current?.adminNotes.orEmpty()) }
    var chosenColor by remember(current?.id) { mutableLongStateOf(current?.colorArgb ?: 0xFF5967A8) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (current == null) "Novo paciente fictício" else "Editar paciente") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("Cadastro administrativo. Não use dados reais nesta versão.", style = MaterialTheme.typography.bodySmall)
                if (DiscreetSettings.enabled && current != null) {
                    // Modo Discreto: o nome real não aparece na tela; ao salvar,
                    // o nome atual é preservado sem alteração.
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(DiscreetSettings.nameFor(current.id, current.name), fontWeight = FontWeight.SemiBold)
                            Text("Modo discreto ativo: o nome real fica oculto e não é alterado aqui. " +
                                "Desative o Modo Discreto para editá-lo.",
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else {
                    OutlinedTextField(name, { name = it }, label = { Text("Nome completo") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                OutlinedTextField(phone, { phone = it }, label = { Text("Telefone (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                SelectionButton("Modalidade", modality,
                    listOf("PRESENCIAL" to "Presencial", "ONLINE" to "Online", "HIBRIDO" to "Híbrida")) { modality = it }
                OutlinedTextField(fee, { fee = it }, label = { Text("Valor por sessão (R$)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(email, { email = it }, label = { Text("E-mail") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(birth, { birth = it }, label = { Text("Nascimento (AAAA-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(guardian, { guardian = it }, label = { Text("Responsável, quando aplicável") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(emergency, { emergency = it }, label = { Text("Contato de emergência") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(adminNotes, { adminNotes = it }, label = { Text("Observações administrativas, não clínicas") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Text("Cor do paciente na agenda", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0xFF5967A8L, 0xFF25865BL, 0xFFB6781BL, 0xFFC04E55L, 0xFF8756B3L).forEach { argb ->
                        val swatch = androidx.compose.ui.graphics.Color(argb)
                        Surface(modifier = Modifier.size(32.dp).clickable { chosenColor = argb },
                            shape = MaterialTheme.shapes.small,
                            color = swatch,
                            border = if (chosenColor == argb) androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface)
                                else null) { }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                // Com o Modo Discreto ligado em edição, o nome real nunca foi
                // exibido nem editado: grava-se o nome já cadastrado.
                val savedName = if (DiscreetSettings.enabled && current != null) current.name else name
                vm.savePatient(current?.id, savedName, phone, modality, fee, onDismiss, email, birth, guardian, emergency, adminNotes, chosenColor)
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun PatientDetailDialog(
    patient: PatientEntity, history: List<AppointmentEntity>,
    onDismiss: () -> Unit, onEdit: () -> Unit, onSchedule: () -> Unit, vm: MainViewModel
) {
    var confirmArchive by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(DiscreetSettings.nameFor(patient.id, patient.name)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("Modalidade: ${patient.modality} · Valor: ${price(patient.defaultFeeCents)}")
                Text("Telefone: ${patient.phone} · E-mail: ${patient.email}")
                Text("Nascimento: ${patient.birthDate.ifBlank { "Não informado" }}")
                Text("Responsável: ${patient.guardian.ifBlank { "Não informado" }}")
                Text("Contato de emergência: ${patient.emergencyContact.ifBlank { "Não informado" }}")
                if (patient.adminNotes.isNotBlank()) Text("Administrativo: ${patient.adminNotes}")
                Text("Histórico (${history.size})", fontWeight = FontWeight.Bold)
                if (history.isEmpty()) Text("Nenhum agendamento ainda.")
                history.forEach { appt ->
                    Text("${shortDate(LocalDate.parse(appt.date))} · ${appt.time} · ${appt.status}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedButton(onClick = onEdit) { Text("Editar") }
                    if (!patient.archived) Button(onClick = onSchedule) { Text("Agendar") }
                }
                if (!patient.archived) TextButton(onClick = { confirmArchive = true }) { Text("Arquivar paciente") }
                else Text("Paciente arquivado · histórico preservado")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Arquivar paciente?") },
            text = { Text("O cadastro não aparecerá mais na lista ativa, mas os atendimentos permanecerão no histórico.") },
            confirmButton = { Button(onClick = { vm.archivePatient(patient.id, onDismiss) }) { Text("Arquivar") } },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Voltar") } }
        )
    }
}

@Composable
fun AppointmentFormDialog(
    patients: List<PatientEntity>, initialDate: LocalDate, vm: MainViewModel,
    initialPatientId: String? = null, onDismiss: () -> Unit
) {
    var patientId by remember { mutableStateOf(initialPatientId ?: patients.firstOrNull()?.id.orEmpty()) }
    var date by remember { mutableStateOf(initialDate) }
    var time by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var duration by remember { mutableStateOf("50") }
    var extra by remember { mutableIntStateOf(0) }
    var interval by remember { mutableIntStateOf(1) }
    var fee by remember { mutableStateOf(patients.find { it.id == patientId }?.let { moneyInput(it.defaultFeeCents) } ?: "0,00") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo agendamento") },
        text = {
            Column(Modifier.heightIn(max = 510.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (patients.isEmpty()) {
                    Text("Cadastre um paciente fictício antes de agendar.")
                } else {
                    // A seleção continua pelo id real; apenas o rótulo é ofuscado.
                    SelectionButton("Paciente", patientId, patients.map { it.id to DiscreetSettings.nameFor(it.id, it.name) }) { value ->
                        patientId = value
                        fee = patients.firstOrNull { it.id == value }?.let { moneyInput(it.defaultFeeCents) } ?: "0,00"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column { Text("Dia", style = MaterialTheme.typography.labelSmall); DateButton(date) { date = it } }
                        Column { Text("Horário", style = MaterialTheme.typography.labelSmall); TimeButton(time) { time = it } }
                    }
                    OutlinedTextField(duration, { duration = it }, label = { Text("Duração em minutos") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(fee, { fee = it }, label = { Text("Valor da sessão (R$)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SelectionButton("Agendar outras sessões semanais", extra.toString(),
                        listOf("0" to "Somente esta sessão", "5" to "+5 próximas", "10" to "+10 próximas", "15" to "+15 próximas")) {
                        extra = it.toInt()
                    }
                    SelectionButton("Intervalo", interval.toString(), listOf("1" to "Semanal", "2" to "Quinzenal")) {
                        interval = it.toInt()
                    }
                    Text("Exemplo: +15 cria 16 consultas no total, contando a primeira. Dias ocupados são ignorados e informados.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(enabled = patients.isNotEmpty(), onClick = {
                vm.schedule(patientId, date, time, duration.toIntOrNull() ?: 0, fee, extra, onDismiss, interval)
            }) { Text("Verificar e salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun BlockTimeDialog(initialDate: LocalDate, vm: MainViewModel, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initialDate) }
    var time by remember { mutableStateOf(LocalTime.of(12, 0)) }
    var duration by remember { mutableStateOf("60") }
    var reason by remember { mutableStateOf("Intervalo") }
    var days by remember { mutableIntStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bloquear horário") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DateButton(date) { date = it }
                    TimeButton(time) { time = it }
                }
                OutlinedTextField(duration, { duration = it }, label = { Text("Duração (minutos)") }, singleLine = true)
                OutlinedTextField(reason, { reason = it }, label = { Text("Motivo") }, singleLine = true)
                SelectionButton("Dias consecutivos", days.toString(),
                    listOf("1" to "Um dia", "3" to "3 dias", "7" to "7 dias", "14" to "14 dias", "30" to "30 dias")) {
                    days = it.toInt()
                }
                Text("Conflitos com sessões já marcadas serão ignorados sem apagar agendamentos.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(onClick = {
            vm.blockRange(date, days, time, duration.toIntOrNull() ?: 0, reason, onDismiss)
        }) { Text("Bloquear") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun AppointmentDetailDialog(
    appt: AppointmentEntity, name: String, paidCents: Long,
    payments: List<PaymentEntity> = emptyList(), patient: PatientEntity? = null,
    vm: MainViewModel, onDismiss: () -> Unit
) {
    var status by remember(appt.id, appt.status) { mutableStateOf(appt.status) }
    val canChangeStatus = AppointmentPolicy.canChangeStatus(appt.status)
    var showPayment by remember { mutableStateOf(false) }
    var showReschedule by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showReceipt by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val left = (appt.feeCents - paidCents).coerceAtLeast(0L)
    AlertDialog(
        onDismissRequest = onDismiss,
        // O título respeita o Modo Discreto; o recibo (abaixo) mantém o nome
        // real porque é gerado a pedido explícito da profissional.
        title = { Text(DiscreetSettings.nameFor(appt.patientId, name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${shortDate(LocalDate.parse(appt.date))} às ${appt.time} · ${appt.durationMinutes} min")
                Text("Sessão: ${price(appt.feeCents)} | Pago: ${price(paidCents)} | Restante: ${price(left)}")
                if (canChangeStatus) {
                    SelectionButton("Situação do atendimento", status,
                        listOf(
                            "AGENDADO" to "Agendado", "CONFIRMADO" to "Confirmado", "PENDENTE" to "Aguardando confirmação",
                            "REALIZADO" to "Realizado", "FALTOU" to "Não compareceu", "CANCELADO" to "Cancelado"
                        )) { status = it }
                } else if (appt.status == "REMARCADO") {
                    Text("Sessão remarcada. Consulte o novo agendamento na agenda.")
                } else {
                    Text("Aguardando remarcação. Use “Remarcar sessão” para definir o novo horário.")
                }
                if (appt.status == "FALTOU") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Cobrar esta falta?", modifier = Modifier.weight(1f))
                        Switch(appt.chargeNoShow, onCheckedChange = { vm.setNoShowCharge(appt.id, it) })
                    }
                }
                if (appt.status in listOf("AGENDADO", "CONFIRMADO", "PENDENTE", "AGUARDANDO_REMARCACAO")) {
                    OutlinedButton(onClick = { showEdit = true }) { Text("Editar dia, horário ou valor") }
                    OutlinedButton(onClick = { showReschedule = true }) { Text("↻ Remarcar sessão") }
                }
                if (left > 0L && AppointmentPolicy.canRegisterPayment(appt.status)) {
                    OutlinedButton(onClick = { showPayment = true }) { Text("Registrar pagamento") }
                }
                if (paidCents > 0L) {
                    OutlinedButton(onClick = { showReceipt = true }) { Text("🧾 Recibo da sessão") }
                }
                val phone = patient?.phone.orEmpty()
                if (phone.isNotBlank()) {
                    OutlinedButton(onClick = {
                        // Abre o wa.me no aplicativo de mensagens; o PsicoAgenda não usa a rede.
                        val opened = runCatching {
                            WhatsAppLauncher.open(context, phone, appt.date, appt.time)
                        }.getOrDefault(false)
                        if (!opened) vm.reportMessage(
                            "Não foi possível abrir o WhatsApp. Confira o telefone cadastrado e se o aplicativo está instalado."
                        )
                    }) { Text("💬 Lembrete por WhatsApp") }
                }
                Text("O histórico é preservado: não apagamos consultas concluídas ou canceladas.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (canChangeStatus) {
                Button(onClick = { vm.changeStatus(appt.id, status, onDismiss) }) { Text("Salvar situação") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
    if (showEdit) EditAppointmentDialog(appt, vm) { showEdit = false; onDismiss() }
    if (showPayment) PaymentFormDialog(appt, left, vm) { showPayment = false; onDismiss() }
    if (showReschedule) RescheduleDialog(appt, vm) { showReschedule = false; onDismiss() }
    if (showReceipt) ReceiptDialog(appt, name, payments, paidCents, vm) { showReceipt = false }
}

/** Recibo administrativo da sessão: texto compartilhável ou PDF. Nunca inclui dados clínicos. */
@Composable
fun ReceiptDialog(
    appt: AppointmentEntity, payerName: String, payments: List<PaymentEntity>,
    paidCents: Long, vm: MainViewModel, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lastPaidOn = payments.maxOfOrNull { it.paidOn }
    val receiptDate = runCatching { LocalDate.parse(lastPaidOn.orEmpty()) }.getOrDefault(LocalDate.now())
    val number = ReceiptRules.number(appt.id, receiptDate)
    val methods = payments.map { it.method }.distinct().joinToString(", ")
    val text = ReceiptGenerator.text(
        ReceiptGenerator.ReceiptData(
            number = number,
            date = receiptDate,
            amountCents = paidCents,
            method = methods,
            professional = Appearance.professionalName,
            payer = payerName
        )
    )
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        ReportExporter.receiptPdf(text, it)
                    } ?: error("Não foi possível gravar o PDF.")
                }
                vm.reportMessage("Recibo em PDF salvo neste aparelho.")
            } catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao gerar o PDF do recibo") }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recibo $number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Text(text, Modifier.padding(13.dp), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Text("Recibo apenas administrativo: não contém dados clínicos, diagnósticos ou evolução.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Recibo $number")
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Compartilhar recibo")) }
                    .onFailure { vm.reportMessage("Não foi possível compartilhar o recibo.") }
            }) { Text("Compartilhar") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pdfLauncher.launch("recibo-$number.pdf") }) { Text("Salvar PDF") }
                TextButton(onClick = onDismiss) { Text("Fechar") }
            }
        }
    )
}

/** Lançamento de despesa do consultório: categoria fixa, valor em reais e descrição opcional. */
@Composable
fun ExpenseFormDialog(initialDate: LocalDate, vm: MainViewModel, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initialDate) }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("OUTROS") }
    var memo by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova despesa do consultório") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("Registro administrativo/financeiro. Não fica vinculado a nenhum paciente.",
                    style = MaterialTheme.typography.bodySmall)
                DateButton(date) { date = it }
                OutlinedTextField(amount, { amount = it }, label = { Text("Valor (R$)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                SelectionButton("Categoria", category, ExpenseRules.CATEGORIES) { category = it }
                OutlinedTextField(memo, { memo = it }, label = { Text("Descrição (opcional)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = amount.isNotBlank(),
                onClick = { vm.addExpense(date, amount, category, memo, onDismiss) }) { Text("Salvar despesa") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun PaymentFormDialog(
    appt: AppointmentEntity, remaining: Long, vm: MainViewModel, onDismiss: () -> Unit
) {
    var amount by remember { mutableStateOf(moneyInput(remaining)) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var method by remember { mutableStateOf("Pix") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar pagamento de teste") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("Saldo máximo: ${price(remaining)}")
                OutlinedTextField(amount, { amount = it }, label = { Text("Valor recebido (R$)") }, singleLine = true)
                DateButton(date) { date = it }
                SelectionButton("Método", method, listOf("Pix" to "Pix", "Dinheiro" to "Dinheiro", "Transferência" to "Transferência", "Cartão" to "Cartão")) { method = it }
            }
        },
        confirmButton = {
            Button(onClick = { vm.registerPayment(appt.id, amount, date, method, onDismiss) }) { Text("Salvar pagamento") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}


@Composable
fun RescheduleDialog(appt: AppointmentEntity, vm: MainViewModel, onDismiss: () -> Unit) {
    var knownDate by remember { mutableStateOf(true) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf(LocalTime.parse(appt.time)) }
    val appointments by vm.appointments.collectAsStateWithLifecycle()
    val blocks by vm.blocks.collectAsStateWithLifecycle()
    val busy = remember(date, appointments, blocks) {
        appointments.filter { it.id != appt.id && it.date == date.toString() &&
            it.status in AppRepository.OCCUPIED_STATUSES }.mapNotNull {
            runCatching { Slot(date, LocalTime.parse(it.time), it.durationMinutes) }.getOrNull()
        } + blocks.filter { it.date == date.toString() }.mapNotNull {
            runCatching { Slot(date, LocalTime.parse(it.startTime), it.durationMinutes) }.getOrNull()
        }
    }
    val context = LocalContext.current
    val preferences = context.getSharedPreferences("psicoagenda_local_preferences", 0)
    val workStart = LocalTime.parse(preferences.getString("work_start", "08:00") ?: "08:00")
    val workEnd = LocalTime.parse(preferences.getString("work_end", "19:00") ?: "19:00")
    val original = Slot(LocalDate.parse(appt.date), LocalTime.parse(appt.time), appt.durationMinutes)
    val proposals = remember(date, busy, workStart, workEnd, original, appt.status) {
        val suggested = SchedulingRules.availableTimes(date, workStart, workEnd, busy,
            limit = 48, durationMinutes = appt.durationMinutes).filter {
                (date != LocalDate.now() || it > LocalTime.now()) &&
                    AppointmentPolicy.canRescheduleTo(appt.status, original, Slot(date, it, appt.durationMinutes))
            }
        val feasibleOriginal = appt.status == "AGUARDANDO_REMARCACAO" && date == original.date &&
            (date != LocalDate.now() || original.time > LocalTime.now()) &&
            SchedulingRules.withinWorkingHours(original, workStart, workEnd) &&
            busy.none { SchedulingRules.overlaps(original, it) }
        (if (feasibleOriginal) listOf(original.time) + suggested else suggested).distinct().take(8)
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Remarcar atendimento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (appt.status == "AGUARDANDO_REMARCACAO")
                    "Se ainda estiver livre, você também pode retomar o horário original."
                else "O compromisso original será preservado no histórico.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Já defini novo dia e horário", modifier = Modifier.weight(1f))
                    Switch(knownDate, onCheckedChange = { knownDate = it })
                }
                if (knownDate) {
                    DateButton(date) { date = it }
                    TimeButton(time) { time = it }
                    Text("Sugestões de horários livres para esta data", style = MaterialTheme.typography.labelSmall)
                    proposals.chunked(4).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.forEach { candidate ->
                                FilterChip(selected = candidate == time, onClick = { time = candidate },
                                    label = { Text(candidate.toString()) })
                            }
                        }
                    }
                    if (proposals.isEmpty()) Text("Não há sugestões livres nessa data; selecione outra.")
                } else Text("A sessão ficará pendente de remarcação e aparecerá no painel.")
            }
        }, confirmButton = { Button(onClick = {
            vm.reschedule(appt.id, if (knownDate) date else null,
                if (knownDate) time else null, onDismiss)
        }) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

/** Atualização individual ou futura de série; conflitos são resolvidos no repositório, dentro de transação. */
@Composable
private fun EditAppointmentDialog(appt: AppointmentEntity, vm: MainViewModel, onDismiss: () -> Unit) {
    var date by remember(appt.id) { mutableStateOf(LocalDate.parse(appt.date)) }
    var time by remember(appt.id) { mutableStateOf(LocalTime.parse(appt.time)) }
    var duration by remember(appt.id) { mutableStateOf(appt.durationMinutes.toString()) }
    var fee by remember(appt.id) { mutableStateOf(moneyInput(appt.feeCents)) }
    var future by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Editar agendamento") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("As alterações ficarão registradas na auditoria. Sessões finalizadas não são modificadas.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateButton(date) { date = it }
                TimeButton(time) { time = it }
            }
            OutlinedTextField(duration, { duration = it.filter(Char::isDigit).take(3) },
                label = { Text("Duração em minutos") }, singleLine = true)
            OutlinedTextField(fee, { fee = it }, label = { Text("Valor da sessão") }, singleLine = true)
            if (appt.recurrenceId != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aplicar às próximas consultas da mesma série", modifier = Modifier.weight(1f))
                Switch(checked = future, onCheckedChange = { future = it })
            }
            Text("Se alguma data entrar em conflito, nenhuma alteração da série será salva.",
                style = MaterialTheme.typography.labelSmall)
        } },
        confirmButton = { Button(onClick = { vm.editAppointment(appt.id, date, time,
            duration.toIntOrNull() ?: 0, fee, future, onDismiss) }) { Text("Salvar alterações") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
