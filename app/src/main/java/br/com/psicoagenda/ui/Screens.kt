package br.com.psicoagenda.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.data.PaymentEntity
import br.com.psicoagenda.data.TimeBlockEntity
import br.com.psicoagenda.domain.MoneyRules
import br.com.psicoagenda.domain.sumMoney
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PT = Locale.forLanguageTag("pt-BR")
private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT)
private val MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT)
fun shortDate(date: LocalDate): String = date.format(DATE_FORMAT)
fun price(cents: Long): String = if (cents == Long.MAX_VALUE) "≥ ${MoneyRules.formatCents(cents)}" else MoneyRules.formatCents(cents)
fun moneyInput(cents: Long): String = java.math.BigDecimal.valueOf(cents, 2).toPlainString()

private enum class Page(val title: String) {
    HOME("Visão geral"), AGENDA("Agenda"), PATIENTS("Pacientes"), FINANCE("Financeiro"),
    MORE("Mais"), CUSTOMIZE("Personalização"), CLINICAL("Prontuários"), WAITING("Lista de espera"),
    DOCUMENTS("Documentos"), REPORTS("Relatórios"), SYNC("Sincronização"),
    SETTINGS("Configurações")
}

private fun pageIcon(page: Page) = when (page) {
    Page.HOME -> Icons.Outlined.Home
    Page.AGENDA -> Icons.Outlined.CalendarMonth
    Page.PATIENTS -> Icons.Outlined.People
    Page.FINANCE -> Icons.Outlined.Payments
    Page.MORE -> Icons.Outlined.MoreHoriz
    Page.CUSTOMIZE -> Icons.Outlined.Settings
    Page.CLINICAL -> Icons.Outlined.Assignment
    Page.WAITING -> Icons.Outlined.AccessTime
    Page.DOCUMENTS -> Icons.Outlined.Folder
    Page.REPORTS -> Icons.Outlined.BarChart
    Page.SYNC -> Icons.Outlined.Sync
    Page.SETTINGS -> Icons.Outlined.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PsicoAgendaApp(
    vm: MainViewModel,
    onLock: () -> Unit,
    biometricsAvailable: Boolean,
    biometricsEnabled: Boolean,
    biometricNotice: String,
    onToggleBiometrics: () -> Unit
) {
    val patients by vm.patients.collectAsStateWithLifecycle()
    val appointments by vm.appointments.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val blocks by vm.blocks.collectAsStateWithLifecycle()
    var pageName by rememberSaveable { mutableStateOf(Page.HOME.name) }
    val page = Page.valueOf(pageName)
    val snackbarHost = remember { SnackbarHostState() }
    val message = vm.message
    val context = LocalContext.current
    val today = LocalDate.now().toString()
    val briefingPrefs = remember(context) {
        context.getSharedPreferences("psicoagenda_local_preferences", android.content.Context.MODE_PRIVATE)
    }
    var briefingDismissed by remember(today) {
        mutableStateOf(briefingPrefs.getString("briefing_date", "") == today)
    }
    val todayUpcoming = remember(appointments, today) {
        appointments.filter { it.date == today && it.status in setOf("AGENDADO", "CONFIRMADO", "PENDENTE") }
            .filter { ap -> runCatching {
                LocalTime.parse(ap.time).plusMinutes(ap.durationMinutes.toLong()) > LocalTime.now()
            }.getOrDefault(false) }
            .sortedBy { it.time }
    }
    fun dismissBriefing(openAgenda: Boolean = false) {
        briefingPrefs.edit().putString("briefing_date", today).apply()
        briefingDismissed = true
        if (openAgenda) pageName = Page.AGENDA.name
    }

    if (!briefingDismissed && todayUpcoming.isNotEmpty()) {
        AlertDialog(onDismissRequest = { dismissBriefing() },
            title = { Text("Sua agenda de hoje") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Próximo compromisso: ${todayUpcoming.first().time} · " +
                    (patients.firstOrNull { it.id == todayUpcoming.first().patientId }?.name ?: "Paciente"),
                    fontWeight = FontWeight.Bold)
                todayUpcoming.take(8).forEach { ap ->
                    Text("${ap.time} · ${patients.firstOrNull { it.id == ap.patientId }?.name ?: "Paciente"}")
                }
                if (todayUpcoming.size > 8) Text("E mais ${todayUpcoming.size - 8} compromisso(s).")
                Text("Resumo mostrado somente após desbloquear o aplicativo.",
                    style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = { dismissBriefing(true) }) { Text("Abrir agenda") } },
            dismissButton = { TextButton(onClick = { dismissBriefing() }) { Text("Entendi") } }
        )
    }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHost.showSnackbar(message, duration = SnackbarDuration.Long)
            vm.clearMessage()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tablet = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (tablet) {
                NavigationRail {
                    Spacer(Modifier.height(14.dp))
                    Text("✿", fontSize = 30.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(14.dp))
                    listOf(Page.HOME, Page.AGENDA, Page.PATIENTS, Page.FINANCE, Page.MORE).forEach { target ->
                        NavigationRailItem(
                            selected = if (target == Page.MORE) page !in listOf(Page.HOME, Page.AGENDA, Page.PATIENTS, Page.FINANCE) else page == target,
                            onClick = { pageName = target.name },
                            icon = { Icon(pageIcon(target), contentDescription = null) },
                            label = { Text(target.title, maxLines = 1) },
                            alwaysShowLabel = true
                        )
                    }
                }
                VerticalDivider()
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background.copy(alpha = if (Appearance.background != null) 0.88f else 1f),
                snackbarHost = { SnackbarHost(snackbarHost) },
                topBar = {
                    CenterAlignedTopAppBar(
                        title = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Appearance.avatar?.let { avatar ->
                                Image(avatar, contentDescription = "Foto profissional", contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(32.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("✿ PsicoAgenda · ${page.title}", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        } },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                bottomBar = {
                    if (!tablet) {
                        NavigationBar {
                            listOf(Page.HOME, Page.AGENDA, Page.PATIENTS, Page.FINANCE, Page.MORE).forEach { target ->
                                NavigationBarItem(
                                    selected = if (target == Page.MORE) page !in listOf(Page.HOME, Page.AGENDA, Page.PATIENTS, Page.FINANCE) else target == page,
                                    onClick = { pageName = target.name },
                                    icon = { Icon(pageIcon(target), contentDescription = null) },
                                    label = { Text(target.title, maxLines = 1, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            ) { contentPadding ->
                Column(Modifier.fillMaxSize().padding(contentPadding)) {
                    TestWarning()
                    Box(Modifier.fillMaxSize()) {
                        when (page) {
                            Page.HOME -> HomeScreen(patients, appointments, payments, vm)
                            Page.AGENDA -> AgendaScreen(patients, appointments, payments, blocks, vm)
                            Page.PATIENTS -> PatientsScreen(patients, appointments, vm)
                            Page.FINANCE -> FinanceScreen(patients, appointments, payments, vm)
                            Page.CUSTOMIZE -> CustomizeScreen(vm)
                            Page.MORE -> MoreScreen { pageName = it }
                            Page.CLINICAL -> ClinicalScreen(vm)
                            Page.WAITING -> WaitingScreen(vm)
                            Page.DOCUMENTS -> DocumentsScreen(vm)
                            Page.REPORTS -> ReportsScreen(vm)
                            Page.SYNC -> SyncScreen(vm)
                            Page.SETTINGS -> AdvancedSettingsScreen(vm, onLock,
                                biometricsAvailable, biometricsEnabled, biometricNotice, onToggleBiometrics)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TestWarning() {
    Surface(color = Color(0xFFFFF2CD), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = Color(0xFF846013), modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("EM DESENVOLVIMENTO — não cadastre pacientes reais até a validação final.", color = Color(0xFF684A0E), fontSize = 12.sp)
        }
    }
}

@Composable
private fun ContentTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyState(title: String, detail: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(23.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StateLabel(status: String) {
    val color = when (status) {
        "REALIZADO", "CONFIRMADO" -> Color(0xFF287B55)
        "FALTOU", "CANCELADO" -> Color(0xFFB04755)
        "PENDENTE" -> Color(0xFF946319)
        else -> Color(0xFF5273AA)
    }
    Surface(color = color.copy(alpha = 0.11f), shape = MaterialTheme.shapes.small) {
        Text(status.lowercase().replaceFirstChar { it.titlecase(PT) }, color = color,
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun AppointmentItem(appt: AppointmentEntity, patientName: String, paidCents: Long,
                            patientColor: Long = 0xFF5967A8, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(34.dp).background(Color(patientColor)))
            Spacer(Modifier.width(7.dp))
            Text(appt.time, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(shortDate(LocalDate.parse(appt.date)), style = MaterialTheme.typography.labelSmall)
                Text(patientName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${appt.durationMinutes} min · ${price(appt.feeCents)} · Pago ${price(paidCents)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(6.dp))
            StateLabel(appt.status)
        }
    }
}

@Composable
private fun HomeScreen(
    patients: List<PatientEntity>, appts: List<AppointmentEntity>, payments: List<PaymentEntity>, vm: MainViewModel
) {
    val now = LocalDate.now()
    val today = appts.filter { it.date == now.toString() &&
        it.status in br.com.psicoagenda.data.AppRepository.OCCUPIED_STATUSES }.sortedBy { it.time }
    val month = YearMonth.from(now)
    val thisMonthPayments = payments.filter { YearMonth.parse(it.paidOn.take(7)) == month }.sumMoney { it.amountCents }
    val thisMonthDone = appts.count { YearMonth.parse(it.date.take(7)) == month && it.status == "REALIZADO" }
    val names = patients.associateBy { it.id }
    val paidByAppointment = payments.groupBy { it.appointmentId }.mapValues { (_, ps) -> ps.sumMoney { it.amountCents } }
    var details by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ContentTitle("Olá!", "${Appearance.professionalName} · Agenda de ${shortDate(now)}") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("Consultas de hoje", today.size.toString(), Modifier.weight(1f))
                SummaryCard("Realizadas no mês", thisMonthDone.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("Recebido no mês", price(thisMonthPayments), Modifier.weight(1f))
                SummaryCard("Pacientes ativos", patients.count { !it.archived }.toString(), Modifier.weight(1f))
            }
        }
        item { Text("Atendimentos de hoje", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        if (today.isEmpty()) item { EmptyState("Dia sem agendamentos", "Abra a Agenda para criar a primeira consulta.") }
        items(today, key = { it.id }) { item ->
            AppointmentItem(item, names[item.patientId]?.name ?: "Paciente", paidByAppointment[item.id] ?: 0L,
                names[item.patientId]?.colorArgb ?: 0xFF5967A8) { details = item.id }
        }
    }
    br.com.psicoagenda.domain.currentSelection(details, appts) { it.id }?.let { appt ->
        AppointmentDetailDialog(appt, names[appt.patientId]?.name ?: "Paciente", paidByAppointment[appt.id] ?: 0L, vm) {
            details = null
        }
    }
}

internal class AgendaLayoutPreference(context: android.content.Context) {
    private val preferences = context.getSharedPreferences("psicoagenda_appearance", android.content.Context.MODE_PRIVATE)
    fun isEditorial(): Boolean = preferences.getBoolean("agenda_editorial", false)
    fun selectEditorial(enabled: Boolean) {
        preferences.edit().putBoolean("agenda_editorial", enabled).apply()
    }
}

@Composable
private fun AgendaLayoutChoice(editorial: Boolean, onSelect: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(selected = !editorial, onClick = { onSelect(false) }, label = { Text("Agenda clássica") })
        FilterChip(selected = editorial, onClick = { onSelect(true) }, label = { Text("Agenda editorial") })
    }
}

private val EditorialDate = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", PT)
private val EditorialDay = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT)

@Composable
internal fun EditorialWeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val monday = selected.with(DayOfWeek.MONDAY)
    Row(Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0L..6L).forEach { offset ->
            val day = monday.plusDays(offset)
            val active = selected == day
            val foreground = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            FilterChip(
                selected = active, onClick = { onSelect(day) },
                label = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 36.dp)) {
                    Text(day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, PT).take(3).replaceFirstChar { it.titlecase(PT) },
                        style = MaterialTheme.typography.labelMedium, color = foreground)
                    Text(day.dayOfMonth.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif, color = foreground)
                } },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.heightIn(min = 58.dp).semantics { contentDescription = "Dia ${day.format(EditorialDay)}" }
            )
        }
    }
}

@Composable
private fun EditorialAgendaTheme(content: @Composable () -> Unit) {
    // Respect dark mode and zoom; change only the agenda surface, not the rest of the app.
    val old = MaterialTheme.colorScheme
    val scheme = if (Appearance.dark) old.copy(
        primary = Color(0xFFF0B9D7), onPrimary = Color(0xFF402235),
        surface = Color(0xFF291F25), onSurface = Color(0xFFF7EAF0),
        surfaceVariant = Color(0xFF3F3039), onSurfaceVariant = Color(0xFFE0CDD6),
        background = Color(0xFF21191F), outline = Color(0xFFA6909E), outlineVariant = Color(0xFF58444F),
    ) else old.copy(
        primary = Color(0xFF58384E), onPrimary = Color.White,
        surface = Color(0xFFFFFAF4), onSurface = Color(0xFF382539),
        surfaceVariant = Color(0xFFF1E5E9), onSurfaceVariant = Color(0xFF625265),
        background = Color(0xFFF7EEE5), outline = Color(0xFF826C7F), outlineVariant = Color(0xFFDBCBD2),
    )
    MaterialTheme(colorScheme = scheme) { content() }
}

@Composable
private fun EditorialStateLabel(status: String) {
    val strong = status in setOf("REALIZADO", "CONFIRMADO")
    val attention = status in setOf("FALTOU", "CANCELADO", "PENDENTE")
    val bg = when {
        Appearance.dark && strong -> Color(0xFF284536)
        Appearance.dark && attention -> Color(0xFF573C25)
        strong -> Color(0xFFE1EAD9)
        attention -> Color(0xFFF4E4CC)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        Appearance.dark && strong -> Color(0xFFC8E8D0)
        Appearance.dark && attention -> Color(0xFFFFDDAC)
        strong -> Color(0xFF2C5139)
        attention -> Color(0xFF624317)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(status.lowercase().replaceFirstChar { it.titlecase(PT) }, color = fg,
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun AgendaScreen(
    patients: List<PatientEntity>, appts: List<AppointmentEntity>, payments: List<PaymentEntity>,
    blocks: List<TimeBlockEntity>, vm: MainViewModel
) {
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var agendaMode by rememberSaveable { mutableStateOf("SEMANA") }
    val context = LocalContext.current
    val layout = remember(context) { AgendaLayoutPreference(context) }
    var editorial by remember(layout) { mutableStateOf(layout.isEditorial()) }
    val selected = LocalDate.parse(dateText)
    val firstOfWeek = selected.with(DayOfWeek.MONDAY)
    val rangeStart = if (!editorial && agendaMode == "SEMANA") firstOfWeek else selected
    val rangeEnd = if (!editorial && agendaMode == "SEMANA") firstOfWeek.plusDays(6) else selected
    val dayAppointments = appts.filter { it.date >= rangeStart.toString() && it.date <= rangeEnd.toString() }
        .sortedWith(compareBy<AppointmentEntity> { it.date }.thenBy { it.time })
    val dayBlocks = blocks.filter { it.date >= rangeStart.toString() && it.date <= rangeEnd.toString() }
        .sortedWith(compareBy<TimeBlockEntity> { it.date }.thenBy { it.startTime })
    val names = patients.associateBy { it.id }
    val paidByAppointment = payments.groupBy { it.appointmentId }.mapValues { (_, ps) -> ps.sumMoney { it.amountCents } }
    var showAppointmentForm by remember { mutableStateOf(false) }
    var showBlockForm by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<String?>(null) }
    val schedule: @Composable () -> Unit = {
    LazyColumn(modifier = if (editorial) Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        else Modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (editorial) {
                        Text("Agenda editorial", style = MaterialTheme.typography.headlineSmall,
                            fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.onSurface)
                        Text("Toque em um dia para ver os horários.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else ContentTitle("Agenda", "Dia, semana e mês; histórico sempre disponível")
                }
                IconButton(onClick = { dateText = when (if (editorial) "SEMANA" else agendaMode) {
                    "MES" -> selected.minusMonths(1).toString()
                    "DIA" -> selected.minusDays(1).toString()
                    else -> selected.minusWeeks(1).toString()
                } }) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Anterior") }
                IconButton(onClick = { dateText = when (if (editorial) "SEMANA" else agendaMode) {
                    "MES" -> selected.plusMonths(1).toString()
                    "DIA" -> selected.plusDays(1).toString()
                    else -> selected.plusWeeks(1).toString()
                } }) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Próximo") }
            }
        }
        item { AgendaLayoutChoice(editorial) { enabled ->
            layout.selectEditorial(enabled)
            editorial = enabled
        } }
        if (editorial) item { EditorialWeekStrip(selected) { dateText = it.toString() } }
        if (!editorial) item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("DIA" to "Dia", "SEMANA" to "Semana", "MES" to "Mês").forEach { (key, label) ->
                    FilterChip(selected = agendaMode == key, onClick = { agendaMode = key },
                        label = { Text(label) }, modifier = Modifier.weight(1f))
                }
            }
        }
        if (!editorial && agendaMode == "SEMANA") item {
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (0L..6L).forEach { offset ->
                    val day = firstOfWeek.plusDays(offset)
                    val chosen = day == selected
                    FilterChip(selected = chosen, onClick = { dateText = day.toString() },
                        label = { Text("${day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, PT).take(3)}\n${day.dayOfMonth}", fontSize = 11.sp) },
                        modifier = Modifier.widthIn(min = 48.dp))
                }
            }
        }
        if (!editorial && agendaMode == "MES") item {
            val startOfMonth = selected.withDayOfMonth(1)
            val gridStart = startOfMonth.minusDays((startOfMonth.dayOfWeek.value - 1).toLong())
            val counts = appts.filter { it.status != "CANCELADO" && it.status != "REMARCADO" }
                .groupingBy { it.date }.eachCount()
            Card { Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row {
                    listOf("S", "T", "Q", "Q", "S", "S", "D").forEach { text ->
                        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                for (week in 0 until 6) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (index in 0 until 7) {
                            val day = gridStart.plusDays((week * 7L) + index)
                            val count = counts[day.toString()] ?: 0
                            val picked = day == selected
                            Surface(modifier = Modifier.weight(1f).height(52.dp).clickable { dateText = day.toString() },
                                shape = MaterialTheme.shapes.small,
                                color = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (day.month != selected.month) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    else null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium,
                                        color = if (picked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                    if (count > 0) Text("$count", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            } }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateButton(date = selected, onSelect = { dateText = it.toString() })
                OutlinedButton(onClick = { dateText = LocalDate.now().toString() }) { Text("Hoje") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showAppointmentForm = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Agendar")
                }
                OutlinedButton(onClick = { showBlockForm = true }, modifier = Modifier.weight(1f)) { Text("Bloquear horário") }
            }
        }
        item {
            if (editorial) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(selected.format(EditorialDate).replaceFirstChar { it.titlecase(PT) },
                        fontFamily = FontFamily.Serif, style = MaterialTheme.typography.headlineSmall)
                    Text("${dayAppointments.size} consulta(s) · ${dayBlocks.size} bloqueio(s)",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else Text("${shortDate(rangeStart)} a ${shortDate(rangeEnd)} · ${dayAppointments.size} consulta(s)", fontWeight = FontWeight.SemiBold)
        }
        if (dayAppointments.isEmpty() && dayBlocks.isEmpty()) item { EmptyState("Nenhum compromisso", "Não há consultas nem bloqueios no período mostrado.") }
        if (editorial) {
            val entries = (dayAppointments.map { Triple(it.time, it, null as TimeBlockEntity?) } +
                dayBlocks.map { Triple(it.startTime, null as AppointmentEntity?, it) }).sortedBy { it.first }
            items(entries, key = { (_, appointment, block) -> appointment?.let { "a:${it.id}" } ?: "b:${block?.id}" }) { (time, appointment, block) ->
                val name = appointment?.let { names[it.patientId]?.name ?: "Paciente" } ?: "Horário bloqueado"
                val line = appointment?.let { "${it.durationMinutes} min" } ?: block?.let { "${it.reason} · ${it.durationMinutes} min" }.orEmpty()
                Surface(modifier = Modifier.fillMaxWidth().then(
                    if (appointment == null) Modifier else Modifier.clickable { details = appointment.id }
                ), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(time, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text(name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(line, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            EditorialStateLabel(appointment?.status ?: "BLOQUEADO")
                        }
                    }
                }
            }
        } else {
            items(dayAppointments, key = { it.id }) { item ->
                AppointmentItem(item, names[item.patientId]?.name ?: "Paciente", paidByAppointment[item.id] ?: 0L,
                    names[item.patientId]?.colorArgb ?: 0xFF5967A8) { details = item.id }
            }
            items(dayBlocks, key = { it.id }) { block ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF1E6))) {
                    Text("🔒 ${shortDate(LocalDate.parse(block.date))} ${block.startTime} · ${block.reason} (${block.durationMinutes} min)", Modifier.padding(15.dp), fontSize = 13.sp)
                }
            }
        }
        item {
            Text("Use o botão de data para visitar meses antigos. O histórico permanece disponível.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    }
    if (editorial) EditorialAgendaTheme(schedule) else schedule()
    if (showAppointmentForm) {
        AppointmentFormDialog(patients.filter { !it.archived }, selected, vm, onDismiss = { showAppointmentForm = false })
    }
    if (showBlockForm) BlockTimeDialog(selected, vm) { showBlockForm = false }
    br.com.psicoagenda.domain.currentSelection(details, appts) { it.id }?.let { appt ->
        AppointmentDetailDialog(appt, names[appt.patientId]?.name ?: "Paciente", paidByAppointment[appt.id] ?: 0L, vm) { details = null }
    }
}

@Composable
private fun PatientsScreen(patients: List<PatientEntity>, appts: List<AppointmentEntity>, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PatientEntity?>(null) }
    var details by remember { mutableStateOf<PatientEntity?>(null) }
    var newForPatient by remember { mutableStateOf<PatientEntity?>(null) }
    val found = patients.filter {
        it.archived == showArchived && (it.name.contains(query, ignoreCase = true) || it.phone.contains(query))
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ContentTitle("Pacientes", "Cadastros administrativos para teste") }
                Button(onClick = { editing = null; editorOpen = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Novo")
                }
            }
        }
        item { OutlinedTextField(query, { query = it }, label = { Text("Buscar nome ou telefone") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showArchived, onClick = { showArchived = false }, label = { Text("Ativos") })
                FilterChip(selected = showArchived, onClick = { showArchived = true }, label = { Text("Arquivados") })
            }
        }
        if (found.isEmpty()) item { EmptyState("Nenhum paciente encontrado", "Cadastre um paciente fictício para começar.") }
        items(found, key = { it.id }) { patient ->
            Card(Modifier.fillMaxWidth().clickable { details = patient }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).background(Color(patient.colorArgb), CircleShape))
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(patient.name, fontWeight = FontWeight.SemiBold)
                        Text("${patient.modality.lowercase().replaceFirstChar { it.titlecase(PT) }} · ${price(patient.defaultFeeCents)} por sessão",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Ver ›", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    if (editorOpen) PatientFormDialog(editing, vm) { editorOpen = false }
    details?.let { selected ->
        PatientDetailDialog(selected, appts.filter { it.patientId == selected.id }.sortedWith(compareByDescending<AppointmentEntity> { it.date }.thenByDescending { it.time }),
            onDismiss = { details = null }, onEdit = { editing = selected; details = null; editorOpen = true },
            onSchedule = { newForPatient = selected; details = null }, vm = vm)
    }
    newForPatient?.let { p ->
        AppointmentFormDialog(patients.filter { !it.archived }, LocalDate.now(), vm,
            initialPatientId = p.id, onDismiss = { newForPatient = null })
    }
}

@Composable
private fun FinanceScreen(
    patients: List<PatientEntity>, appts: List<AppointmentEntity>, payments: List<PaymentEntity>, vm: MainViewModel
) {
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var period by rememberSaveable { mutableStateOf("MES") }
    val anchor = LocalDate.parse(dateText)
    var preferredDay by rememberSaveable { mutableStateOf(anchor.dayOfMonth) }
    fun movePeriod(step: Long) {
        val next = br.com.psicoagenda.domain.FinancialRules.move(anchor, period, step, preferredDay)
        dateText = next.toString()
        if (period == "DIA" || period == "SEMANA") preferredDay = next.dayOfMonth
    }
    val range = br.com.psicoagenda.domain.FinancialRules.range(anchor, period)
    val monthlyAppointments = appts.filter { it.date >= range.first.toString() && it.date <= range.second.toString() }
    val completed = monthlyAppointments.filter { it.status == "REALIZADO" }
    val perAppointment = payments.groupBy { it.appointmentId }.mapValues { (_, ps) -> ps.sumMoney { it.amountCents } }
    val summary = br.com.psicoagenda.domain.FinancialRules.summarize(range,
        appts.map { br.com.psicoagenda.domain.FinancialCharge(LocalDate.parse(it.date), it.feeCents,
            perAppointment[it.id] ?: 0L, it.status, it.chargeNoShow) },
        payments.map { br.com.psicoagenda.domain.FinancialReceipt(LocalDate.parse(it.paidOn), it.amountCents) })
    val nameById = patients.associateBy { it.id }
    var selected by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item { ContentTitle("Financeiro", "Recebido pela data do pagamento; saldos pela data da consulta") }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("DIA" to "Dia", "SEMANA" to "Semana", "MES" to "Mês", "ANO" to "Ano").forEach { (key, label) ->
                    FilterChip(selected = period == key, onClick = { period = key }, label = { Text(label) })
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { movePeriod(-1) }) {
                    Icon(Icons.Outlined.ChevronLeft, "Período anterior")
                }
                DateButton(date = anchor, onSelect = {
                    preferredDay = it.dayOfMonth
                    dateText = it.toString()
                })
                IconButton(onClick = { movePeriod(1) }) {
                    Icon(Icons.Outlined.ChevronRight, "Próximo período")
                }
            }
            Text("${shortDate(range.first)} a ${shortDate(range.second)}")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("Recebido", price(summary.receivedCents), Modifier.weight(1f))
                SummaryCard("A receber", price(summary.expectedCents), Modifier.weight(1f))
            }
        }
        item { SummaryCard("Pendente de realizadas e faltas cobradas", price(summary.dueCents)) }
        item { Text("A receber inclui sessões agendadas e saldos já devidos. Não inclui canceladas, remarcadas ou faltas sem cobrança.",
            style = MaterialTheme.typography.bodySmall) }
        item { Text("${completed.size} atendimento(s) realizado(s)", fontWeight = FontWeight.SemiBold) }
        if (monthlyAppointments.isEmpty() && summary.receivedCents == 0L) item { EmptyState("Sem movimentos", "As consultas e pagamentos aparecerão aqui.") }
        items(monthlyAppointments.sortedWith(compareByDescending<AppointmentEntity> { it.date }.thenByDescending { it.time }), key = { it.id }) { appt ->
            AppointmentItem(appt, nameById[appt.patientId]?.name ?: "Paciente", perAppointment[appt.id] ?: 0L,
                nameById[appt.patientId]?.colorArgb ?: 0xFF5967A8) { selected = appt.id }
        }
        item { Text("Faltas só entram em pendências quando a cobrança for marcada individualmente. Os fechamentos ficam em Relatórios.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    br.com.psicoagenda.domain.currentSelection(selected, appts) { it.id }?.let { appt ->
        AppointmentDetailDialog(appt, nameById[appt.patientId]?.name ?: "Paciente", perAppointment[appt.id] ?: 0L, vm) { selected = null }
    }
}

