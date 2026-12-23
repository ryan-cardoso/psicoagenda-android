package br.com.psicoagenda.ui

import android.app.Activity
import android.content.Context
import android.database.Cursor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.psicoagenda.backup.AutoBackupManager
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.*
import br.com.psicoagenda.export.ReportExporter
import br.com.psicoagenda.notify.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import br.com.psicoagenda.domain.ExpenseRules
import br.com.psicoagenda.domain.SchedulingRules
import br.com.psicoagenda.domain.Slot
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBR = Locale.forLanguageTag("pt-BR")

@Composable
fun MoreScreen(onNavigate: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Mais ferramentas", style = MaterialTheme.typography.titleLarge)
        listOf("CLINICAL" to "Prontuários e evoluções", "WAITING" to "Lista de espera",
            "DOCUMENTS" to "Documentos", "REPORTS" to "Relatórios", "SYNC" to "Sincronização local", "CUSTOMIZE" to "Personalização", "SETTINGS" to "Configurações e backup")
            .forEach { (page, title) ->
                Card(Modifier.fillMaxWidth().clickable { onNavigate(page) }) {
                    Text("$title  ›", Modifier.padding(18.dp), fontWeight = FontWeight.SemiBold)
                }
            }
    }
}

@Composable
fun ClinicalScreen(vm: MainViewModel) {
    val patients by vm.patients.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val revisions by vm.revisions.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<ClinicalNoteEntity?>(null) }
    var editOpen by remember { mutableStateOf(false) }
    var viewingHistory by remember { mutableStateOf<ClinicalNoteEntity?>(null) }
    val p = patients.firstOrNull { it.id == selected }
    val current = notes.filter { it.patientId == selected }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Prontuários", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Área clínica separada da agenda e do financeiro. Alterações geram histórico.",
            style = MaterialTheme.typography.bodySmall)
        PatientSelector(patients, selected) { selected = it }
        if (p != null) {
            Button(onClick = { editor = null; editOpen = true }) { Text("＋ Nova evolução") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (current.isEmpty()) item { Text("Ainda não há evolução para este paciente.") }
                items(current, key = { it.id }) { note ->
                    Card(Modifier.fillMaxWidth().clickable { editor = note; editOpen = true }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${note.date} · Versão ${note.version}", fontWeight = FontWeight.Bold)
                            Text(note.content, maxLines = 6)
                            val n = revisions.count { it.noteId == note.id }
                            if (n > 0) {
                                Text("$n versão(ões) anterior(es) preservada(s)",
                                    style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = { viewingHistory = note }) { Text("Ver histórico de versões") }
                            }
                            Text("Toque para editar", color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        } else Text("Selecione um paciente para ver seu histórico.")
    }
    if (editOpen && selected != null) ClinicalNoteDialog(selected!!, editor, vm) { editOpen = false }
    viewingHistory?.let { note ->
        val previous = revisions.filter { it.noteId == note.id }.sortedByDescending { it.oldVersion }
        AlertDialog(onDismissRequest = { viewingHistory = null }, title = { Text("Histórico clínico preservado") },
            text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Versão atual ${note.version} · ${note.date}", fontWeight = FontWeight.Bold)
                Text(note.content)
                HorizontalDivider()
                previous.forEach { revision ->
                    Text("Versão ${revision.oldVersion} · ${revision.oldDate}", fontWeight = FontWeight.Bold)
                    Text(revision.oldContent)
                    HorizontalDivider()
                }
            } }, confirmButton = { TextButton(onClick = { viewingHistory = null }) { Text("Fechar") } })
    }
}

@Composable
private fun ClinicalNoteDialog(patientId: String, current: ClinicalNoteEntity?, vm: MainViewModel,
                               onDismiss: () -> Unit) {
    var date by remember(current?.id) { mutableStateOf(current?.date?.let(LocalDate::parse) ?: LocalDate.now()) }
    var content by remember(current?.id) { mutableStateOf(current?.content ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (current == null) "Nova evolução clínica" else "Editar evolução") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Registro sigiloso. Inclua apenas informações pertinentes ao atendimento.",
                    style = MaterialTheme.typography.bodySmall)
                DateButton(date) { date = it }
                OutlinedTextField(content, { content = it }, label = { Text("Evolução") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp), minLines = 6)
                if (current != null) Text("A versão anterior será preservada no banco.", style = MaterialTheme.typography.labelSmall)
            }
        }, confirmButton = {
            Button(enabled = content.isNotBlank(), onClick = {
                vm.saveClinicalNote(current?.id, patientId, date, content, current?.appointmentId, onDismiss)
            }) { Text("Salvar") }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
private fun PatientSelector(patients: List<PatientEntity>, selectedId: String?, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(patients.firstOrNull { it.id == selectedId }?.let { DiscreetSettings.nameFor(it.id, it.name) + if (it.archived) " (arquivado)" else "" } ?: "Escolher paciente")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            patients.forEach { item ->
                DropdownMenuItem(text = { Text(DiscreetSettings.nameFor(item.id, item.name) + if (item.archived) " (arquivado)" else "") }, onClick = { expanded = false; onSelect(item.id) })
            }
        }
    }
}

@Composable
fun WaitingScreen(vm: MainViewModel) {
    val patients by vm.patients.collectAsStateWithLifecycle()
    val waiting by vm.waitlist.collectAsStateWithLifecycle()
    val appointments by vm.appointments.collectAsStateWithLifecycle()
    val blocks by vm.blocks.collectAsStateWithLifecycle()
    val names = patients.associateBy { it.id }
    var showForm by remember { mutableStateOf(false) }
    var suggestionFor by remember { mutableStateOf<WaitlistEntity?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Lista de espera", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item { Button(onClick = { showForm = true }) { Text("＋ Adicionar solicitação") } }
        if (waiting.none { it.active }) item { Text("Nenhuma solicitação ativa.") }
        items(waiting.filter { it.active }, key = { it.id }) { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(names[item.patientId]?.let { DiscreetSettings.nameFor(it.id, it.name) } ?: "Paciente arquivado", fontWeight = FontWeight.Bold)
                    Text("Dias: ${item.requestedDays.ifBlank { "flexível" }} · ${item.preferredPeriod}")
                    if (item.note.isNotBlank()) Text(item.note)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextButton(onClick = { suggestionFor = item }) { Text("Ver horários livres") }
                        TextButton(onClick = { vm.finishWaiting(item.id) }) { Text("Marcar resolvida") }
                    }
                }
            }
        }
    }
    if (showForm) WaitingForm(patients.filter { !it.archived }, vm) { showForm = false }
    suggestionFor?.let { request ->
        val person = names[request.patientId]
        val prefs = LocalContext.current.getSharedPreferences("psicoagenda_local_preferences", 0)
        val from = runCatching { LocalTime.parse(prefs.getString("work_start", "08:00")) }.getOrDefault(LocalTime.of(8,0))
        val to = runCatching { LocalTime.parse(prefs.getString("work_end", "19:00")) }.getOrDefault(LocalTime.of(19,0))
        val suggestions = remember(request, appointments, blocks) {
            suggestFreeAppointments(request, appointments, blocks, from, to)
        }
        AlertDialog(onDismissRequest = { suggestionFor = null }, title = { Text("Horários possíveis · ${person?.let { DiscreetSettings.nameFor(it.id, it.name) } ?: "Paciente"}") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preferência declarada: ${request.requestedDays} · ${request.preferredPeriod}",
                    style = MaterialTheme.typography.bodySmall)
                if (suggestions.isEmpty()) Text("Não foram encontrados horários nos próximos 14 dias. Ajuste o expediente ou escolha outra semana.")
                suggestions.forEach { (day, time) ->
                    OutlinedButton(onClick = {
                        val p = person ?: return@OutlinedButton
                        vm.schedule(p.id, day, time, 50, moneyInput(p.defaultFeeCents), 0,
                            { suggestionFor = null })
                    }, modifier = Modifier.fillMaxWidth()) { Text("${shortDate(day)} às $time · agendar") }
                }
                Text("A disponibilidade é conferida novamente ao salvar. A solicitação de espera fica ativa até você resolvê-la.",
                    style = MaterialTheme.typography.bodySmall)
            } }, confirmButton = { TextButton(onClick = { suggestionFor = null }) { Text("Fechar") } })
    }
}

private fun suggestFreeAppointments(request: WaitlistEntity, appts: List<AppointmentEntity>,
                                    blocks: List<TimeBlockEntity>, from: LocalTime, to: LocalTime): List<Pair<LocalDate,LocalTime>> {
    val periodStart = when (request.preferredPeriod) {
        "TARDE" -> LocalTime.NOON; "NOITE" -> LocalTime.of(18,0); else -> from
    }
    val periodEnd = when (request.preferredPeriod) {
        "MANHA" -> LocalTime.NOON; "TARDE" -> LocalTime.of(18,0); else -> to
    }
    if (periodStart >= periodEnd || from >= to) return emptyList()
    val allowedStart = if (periodStart > from) periodStart else from
    val allowedEnd = if (periodEnd < to) periodEnd else to
    if (allowedStart >= allowedEnd) return emptyList()
    val today = LocalDate.now()
    return (0L..13L).asSequence().flatMap { offset ->
        val day = today.plusDays(offset)
        val text = request.requestedDays.lowercase(java.util.Locale.forLanguageTag("pt-BR"))
        val dayNames = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")
        val namedAny = dayNames.any { text.contains(it) }
        if (namedAny && !text.contains(dayNames[day.dayOfWeek.value - 1])) return@flatMap emptySequence<Pair<LocalDate,LocalTime>>()
        val occupied = appts.filter { it.date == day.toString() &&
            it.status in AppRepository.OCCUPIED_STATUSES }.mapNotNull {
                runCatching { Slot(day, LocalTime.parse(it.time), it.durationMinutes) }.getOrNull()
            } + blocks.filter { it.date == day.toString() }.mapNotNull {
                runCatching { Slot(day, LocalTime.parse(it.startTime), it.durationMinutes) }.getOrNull()
            }
        SchedulingRules.availableTimes(day, allowedStart, allowedEnd, occupied, limit = 50)
            .asSequence().filter { day != today || it > LocalTime.now() }
            .map { day to it }
    }.take(8).toList()
}

@Composable
private fun WaitingForm(patients: List<PatientEntity>, vm: MainViewModel, onDismiss: () -> Unit) {
    var patient by remember { mutableStateOf(patients.firstOrNull()?.id) }
    var days by remember { mutableStateOf("") }
    var period by remember { mutableStateOf("QUALQUER") }
    var note by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Nova solicitação de horário") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PatientSelector(patients, patient) { patient = it }
                OutlinedTextField(days, { days = it }, label = { Text("Dias preferidos (ex.: terça e quinta)") })
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text("Período: $period") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf("QUALQUER", "MANHA", "TARDE", "NOITE").forEach { opt ->
                            DropdownMenuItem(text = { Text(opt) }, onClick = { period = opt; expanded = false })
                        }
                    }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Observação administrativa") })
            }
        }, confirmButton = {
            Button(enabled = patient != null, onClick = {
                patient?.let { vm.addWaiting(it, days, period, note, onDismiss) }
            }) { Text("Salvar") }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
fun DocumentsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val patients by vm.patients.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle()
    var patientId by remember { mutableStateOf<String?>(null) }
    var selectedDocument by remember { mutableStateOf<DocumentEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && patientId != null) scope.launch {
            try {
                val id = patientId ?: return@launch
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readLimited(5 * 1024 * 1024 + 1) }
                        ?: error("Não foi possível ler o documento.")
                }
                val name = nameFromUri(context, uri)
                vm.addDocument(id, name, context.contentResolver.getType(uri) ?: "application/octet-stream", bytes) {}
            } catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao anexar arquivo") }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val doc = selectedDocument
        if (uri != null && doc != null) scope.launch {
            try { withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(doc.encryptedByDatabaseBytes) }
                    ?: error("Não foi possível escrever o arquivo.")
            }; vm.reportMessage("Documento exportado.") }
            catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao exportar") }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Documentos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Arquivos são armazenados dentro do banco cifrado. Limite: 5 MB por documento.",
            style = MaterialTheme.typography.bodySmall)
        PatientSelector(patients, patientId) { patientId = it }
        Button(enabled = patientId != null, onClick = { picker.launch(arrayOf("application/pdf", "image/*", "text/plain")) }) {
            Text("＋ Anexar documento")
        }
        val listed = documents.filter { it.patientId == patientId }
        if (listed.isEmpty()) Text("Sem documentos para este paciente.")
        listed.forEach { doc ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(doc.title, fontWeight = FontWeight.SemiBold)
                        Text("${doc.encryptedByDatabaseBytes.size / 1024} KB", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { selectedDocument = doc; save.launch(doc.title) }) { Text("Exportar") }
                }
            }
        }
    }
}

private fun nameFromUri(context: Context, uri: android.net.Uri): String {
    var result = "documento"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) result = cursor.getString(0) ?: result
    }
    return result.take(150)
}

@Composable
fun ReportsScreen(vm: MainViewModel) {
    val patients by vm.patients.collectAsStateWithLifecycle()
    val appts by vm.appointments.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val closings by vm.closings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var month by remember { mutableStateOf(YearMonth.now()) }
    val monthText = month.toString()
    val here = appts.filter { it.date.startsWith(monthText) }
    val received = payments.filter { it.paidOn.startsWith(monthText) }.sumOf { it.amountCents }
    val monthExpenses = expenses.filter { it.date.startsWith(monthText) }
    val expensesTotal = ExpenseRules.totalCents(monthExpenses.map { it.amountCents })
    val paidById = payments.groupBy { it.appointmentId }.mapValues { (_, values) -> values.sumOf { it.amountCents } }
    val due = here.filter { it.status == "REALIZADO" || (it.status == "FALTOU" && it.chargeNoShow) }
        .sumOf { (it.feeCents - (paidById[it.id] ?: 0L)).coerceAtLeast(0L) }
    val names = patients.associateBy { it.id }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            try { withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(ReportExporter.csv(here, names, paidById).toByteArray(Charsets.UTF_8))
                } ?: error("Não foi possível exportar")
            }; vm.reportMessage("CSV exportado.") }
            catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao exportar") }
        }
    }
    val expensesCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            try { withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(ReportExporter.expensesCsv(monthExpenses).toByteArray(Charsets.UTF_8))
                } ?: error("Não foi possível exportar")
            }; vm.reportMessage("CSV de despesas exportado.") }
            catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao exportar despesas") }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            try { withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    ReportExporter.pdf(monthText, here, names, received, due, output)
                } ?: error("Não foi possível exportar")
            }; vm.reportMessage("Relatório PDF exportado.") }
            catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao exportar PDF") }
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Relatórios", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item { Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹ Anterior") }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ptBR)), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("Próximo ›") }
        } }
        item { Text("Realizadas: ${here.count { it.status == "REALIZADO" }}") }
        item { Text("Faltas: ${here.count { it.status == "FALTOU" }} · Canceladas: ${here.count { it.status == "CANCELADO" }}") }
        item { Text("Recebido: ${price(received)} · Pendente: ${price(due)}") }
        item { Text("Despesas do mês: ${price(expensesTotal)} · Resultado líquido: " +
            "${price(ExpenseRules.netCents(received, expensesTotal))}") }
        item { Text("ATENÇÃO: PDF e CSV exportados não são criptografados. Escolha uma pasta local " +
            "protegida e não compartilhe documentos com identificações de pacientes em serviços externos.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        item { Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { csvLauncher.launch("psicoagenda-$monthText.csv") }) { Text("Exportar CSV") }
            OutlinedButton(onClick = { expensesCsvLauncher.launch("psicoagenda-despesas-$monthText.csv") }) { Text("Exportar CSV de despesas") }
            OutlinedButton(onClick = { pdfLauncher.launch("psicoagenda-$monthText.pdf") }) { Text("Exportar PDF") }
        } }
        item { Button(enabled = closings.none { it.month == monthText },
            onClick = { vm.closeMonth(monthText) }) { Text(if (closings.any { it.month == monthText }) "Mês fechado (registro preservado)" else "Registrar fechamento do mês") } }
        val closing = closings.firstOrNull { it.month == monthText }
        if (closing != null) item {
            Card { Column(Modifier.padding(13.dp)) {
                Text("Fechamento salvo · revisão ${closing.version}", fontWeight = FontWeight.Bold)
                Text("Recebido: ${price(closing.receivedCents)} · Pendente: ${price(closing.dueCents)}")
                Text("O fechamento original nunca é sobrescrito. Novos pagamentos aparecem nos relatórios atuais, mas não alteram o registro fechado.",
                    style = MaterialTheme.typography.bodySmall)
            } }
        }
        item {
            val year = month.year
            val annualReceived = payments.filter { it.paidOn.startsWith("$year-") }.sumOf { it.amountCents }
            val annualCompleted = appts.count { it.date.startsWith("$year-") && it.status == "REALIZADO" }
            Card { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Visão anual · $year", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Recebido no ano: ${price(annualReceived)} · Realizadas: $annualCompleted")
                (1..12).forEach { number ->
                    val key = "%04d-%02d".format(java.util.Locale.ROOT, year, number)
                    val value = payments.filter { it.paidOn.startsWith(key) }.sumOf { it.amountCents }
                    val done = appts.count { it.date.startsWith(key) && it.status == "REALIZADO" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(java.time.Month.of(number).getDisplayName(java.time.format.TextStyle.SHORT, ptBR),
                            Modifier.width(58.dp), style = MaterialTheme.typography.bodySmall)
                        Text("${price(value)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text("$done sessões", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } }
        }
        items(here.sortedByDescending { it.date + it.time }, key = { it.id }) { item ->
            Text("${item.date} ${item.time} · ${DiscreetSettings.nameFor(item.patientId, names[item.patientId]?.name)} · ${item.status}")
        }
        item { Text("Despesas do mês", fontWeight = FontWeight.Bold) }
        if (monthExpenses.isEmpty()) item { Text("Nenhuma despesa registrada neste mês.") }
        items(monthExpenses.sortedByDescending { it.date }, key = { it.id }) { expense ->
            Text("${expense.date} · ${ExpenseRules.label(expense.category)} · ${price(expense.amountCents)}" +
                (if (expense.memo.isNotBlank()) " · ${expense.memo}" else ""),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun AdvancedSettingsScreen(
    vm: MainViewModel, onLock: () -> Unit,
    biometricsAvailable: Boolean, biometricsEnabled: Boolean,
    biometricNotice: String, onToggleBiometrics: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheduledAppointments by vm.appointments.collectAsStateWithLifecycle()
    var exportPassword by remember { mutableStateOf("") }
    var importPassword by remember { mutableStateOf("") }
    var requestExport by remember { mutableStateOf(false) }
    var requestRestore by remember { mutableStateOf(false) }
    var pendingSnapshot by remember { mutableStateOf<Snapshot?>(null) }
    var confirmRestore by remember { mutableStateOf("") }
    var backupEnabled by remember { mutableStateOf(context.getSharedPreferences("psicoagenda_local_preferences", 0).getBoolean("auto_backup", true)) }
    var leadMinutes by remember { mutableStateOf(context.getSharedPreferences("psicoagenda_local_preferences", 0).getInt("reminder_minutes", 30).toString()) }
    var startWork by remember { mutableStateOf(context.getSharedPreferences("psicoagenda_local_preferences", 0).getString("work_start", "08:00") ?: "08:00") }
    var endWork by remember { mutableStateOf(context.getSharedPreferences("psicoagenda_local_preferences", 0).getString("work_end", "19:00") ?: "19:00") }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.reportMessage(if (granted) "Notificações autorizadas." else "Permissão recusada. Os avisos podem não aparecer.")
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            try {
                val bytes = BackupManager.createPortable(AppDatabase.get(context), exportPassword.toCharArray())
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Não foi possível gravar o backup.") }
                vm.reportMessage("Backup criptografado exportado.")
            } catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao gerar backup") }
            finally { exportPassword = "" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readLimited(40 * 1024 * 1024 + 1) }
                    ?: error("Não foi possível ler o backup.") }
                pendingSnapshot = BackupManager.openPortable(bytes, importPassword.toCharArray())
                confirmRestore = ""
            } catch (e: Exception) { vm.reportMessage(e.message ?: "Erro ao abrir backup") }
            finally { importPassword = "" }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text("Configurações", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Cofre SQLCipher protegido por senha e Android Keystore.")
        Button(onClick = onLock) { Text("🔒 Bloquear aplicativo agora") }
        Text("Desbloqueio biométrico (opcional)", style = MaterialTheme.typography.titleMedium)
        Text("A biometria forte fica vinculada somente a este aparelho. Sua senha principal continua funcionando; se as digitais mudarem, use a senha.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
            onClick = onToggleBiometrics,
            enabled = biometricsEnabled || biometricsAvailable
        ) {
            Text(if (biometricsEnabled) "Desativar desbloqueio biométrico"
                 else "Ativar desbloqueio biométrico")
        }
        if (!biometricsAvailable && !biometricsEnabled) {
            Text("Este aparelho não oferece biometria forte configurada. O desbloqueio por senha permanece disponível.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (biometricNotice.isNotBlank()) {
            Text(biometricNotice, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        HorizontalDivider()
        Text("Modo discreto", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ocultar nomes dos pacientes nas telas", style = MaterialTheme.typography.bodyMedium)
                Text("Agenda, listas e cards mostram um código estável (ex.: Paciente QF) em vez do nome real. " +
                    "Registros, busca, relatórios, recibo, backup e sincronização não são alterados. " +
                    "O ícone de olho na barra superior também alterna o modo.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(DiscreetSettings.enabled, onCheckedChange = { DiscreetSettings.setEnabled(context, it) })
        }

        HorizontalDivider()
        Text("Backup e recuperação", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { requestExport = true }) { Text("Exportar backup criptografado .psa") }
        OutlinedButton(onClick = { requestRestore = true }) { Text("Importar backup .psa") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Backup automático no próprio aparelho", Modifier.weight(1f))
            Switch(checked = backupEnabled, onCheckedChange = {
                backupEnabled = it
                context.getSharedPreferences("psicoagenda_local_preferences", 0)
                    .edit().putBoolean("auto_backup", it).apply()
            })
        }
        Text("Cópias locais automáticas são feitas quando o app está aberto e desbloqueado. Não sobrevivem à perda ou desinstalação do aparelho.",
            style = MaterialTheme.typography.bodySmall)
        Text("Para trocar de tablet ou celular: primeiro exporte um arquivo .psa e guarde a senha do BACKUP separadamente. No novo Android, crie um cofre com senha própria, abra Configurações e importe o .psa. Confira os dados antes de apagar o aparelho antigo. A senha do aplicativo antigo não substitui a senha do backup.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        var confirmLocal by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { confirmLocal = true }) { Text("Restaurar última cópia local válida") }
        if (confirmLocal) AlertDialog(onDismissRequest = { confirmLocal = false }, title = { Text("Substituir dados atuais?") },
            text = { Text("A restauração vai substituir TODO o banco deste aparelho. " +
                "Se a cópia mais recente estiver corrompida, uma cópia válida anterior poderá ser usada, " +
                "inclusive com dados mais antigos. Exporte um backup portátil antes, se possível.") },
            confirmButton = { Button(onClick = {
                confirmLocal = false
                scope.launch {
                    try {
                        val result = AutoBackupManager.restoreLatest(context, AppDatabase.get(context))
                        val warnings = if (result.skippedNewerCopies > 0)
                            "${result.skippedNewerCopies} cópia(s) mais recente(s) rejeitada(s). " else ""
                        vm.reportMessage("Cópia local restaurada: ${result.snapshotCreatedAt}. " +
                            warnings + "Confira os dados restaurados.")
                    }
                    catch (e: Exception) { vm.reportMessage(e.message ?: "Falha ao restaurar") }
                }
            }) { Text("Confirmar") } },
            dismissButton = { TextButton(onClick = { confirmLocal = false }) { Text("Cancelar") } })
        HorizontalDivider()
        Text("Expediente", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(startWork, { startWork = it.take(5) }, modifier = Modifier.weight(1f),
                label = { Text("Início HH:mm") }, singleLine = true)
            OutlinedTextField(endWork, { endWork = it.take(5) }, modifier = Modifier.weight(1f),
                label = { Text("Fim HH:mm") }, singleLine = true)
        }
        Button(onClick = {
            try {
                val b = java.time.LocalTime.parse(startWork)
                val e = java.time.LocalTime.parse(endWork)
                require(b < e) { "Fim precisa ser depois do início." }
                context.getSharedPreferences("psicoagenda_local_preferences", 0).edit()
                    .putString("work_start", b.toString()).putString("work_end", e.toString()).apply()
                vm.reportMessage("Expediente atualizado.")
            } catch (e: Exception) { vm.reportMessage("Informe horários válidos, por exemplo 08:00 e 19:00.") }
        }) { Text("Salvar expediente") }
        HorizontalDivider()
        Text("Lembretes", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(leadMinutes, { leadMinutes = it.filter(Char::isDigit).take(3) },
            label = { Text("Minutos antes do compromisso") }, singleLine = true)
        Button(onClick = {
            val minutes = (leadMinutes.toIntOrNull() ?: 30).coerceIn(5, 180)
            context.getSharedPreferences("psicoagenda_local_preferences", 0).edit()
                .putInt("reminder_minutes", minutes).apply()
            try {
                ReminderScheduler.schedule(context, scheduledAppointments)
                vm.reportMessage("Antecedência atualizada e lembretes reagendados.")
            } catch (_: Exception) {
                vm.reportMessage("Antecedência salva, mas não foi possível atualizar os avisos. Confira as permissões.")
            }
        }) { Text("Salvar antecedência") }
        if (android.os.Build.VERSION.SDK_INT >= 33) Button(onClick = {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Autorizar notificações no Android") }
        Text("As notificações mostram somente um aviso genérico, sem nomes ou detalhes de pacientes.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Dados fictícios", style = MaterialTheme.typography.titleMedium)
        Button(onClick = vm::addDemoData) { Text("Inserir 3 pacientes de demonstração") }
        Text("VERSÃO DE DESENVOLVIMENTO: execute a validação Android e os testes de recuperação antes de inserir dados reais.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
    }
    if (requestExport) AlertDialog(onDismissRequest = { requestExport = false },
        title = { Text("Senha do backup") }, text = {
            Column {
                Text("Use uma senha diferente da senha do aplicativo, com ao menos 10 caracteres. Guarde-a em local seguro.")
                OutlinedTextField(exportPassword, { exportPassword = it },
                    visualTransformation = PasswordVisualTransformation(), label = { Text("Senha para exportação") })
            }
        }, confirmButton = { Button(enabled = exportPassword.length >= 10, onClick = {
            requestExport = false
            exportLauncher.launch("psicoagenda-${LocalDate.now()}.psa")
        }) { Text("Escolher destino") } },
        dismissButton = { TextButton(onClick = { requestExport = false; exportPassword = "" }) { Text("Cancelar") } })
    if (requestRestore) AlertDialog(onDismissRequest = { requestRestore = false },
        title = { Text("Abrir backup criptografado") }, text = {
            Column {
                Text("A senha do backup pode ser diferente da senha usada neste aparelho.")
                OutlinedTextField(importPassword, { importPassword = it },
                    visualTransformation = PasswordVisualTransformation(), label = { Text("Senha do backup") })
            }
        }, confirmButton = { Button(enabled = importPassword.isNotBlank(), onClick = {
            requestRestore = false
            importLauncher.launch(arrayOf("*/*"))
        }) { Text("Escolher arquivo") } },
        dismissButton = { TextButton(onClick = { requestRestore = false; importPassword = "" }) { Text("Cancelar") } })
    pendingSnapshot?.let { snapshot ->
        val preview = BackupManager.preview(snapshot)
        AlertDialog(onDismissRequest = { pendingSnapshot = null }, title = { Text("Confirmar restauração") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Este backup contém ${preview.patients} pacientes, ${preview.appointments} consultas, ${preview.notes} evoluções, ${preview.payments} pagamentos, ${preview.documents} documentos e ${preview.expenses} despesas.")
                Text("A operação SUBSTITUIRÁ todos os dados deste dispositivo. Faça um backup externo antes.",
                    color = MaterialTheme.colorScheme.error)
                OutlinedTextField(confirmRestore, { confirmRestore = it }, label = { Text("Digite SUBSTITUIR") })
            } }, confirmButton = { Button(enabled = confirmRestore == "SUBSTITUIR", onClick = {
                pendingSnapshot = null
                scope.launch {
                    try { BackupManager.replaceAll(AppDatabase.get(context), snapshot); vm.reportMessage("Backup restaurado.") }
                    catch (e: Exception) { vm.reportMessage(e.message ?: "Falha na restauração") }
                }
            }) { Text("Substituir dados") } },
            dismissButton = { TextButton(onClick = { pendingSnapshot = null }) { Text("Cancelar") } })
    }
}

