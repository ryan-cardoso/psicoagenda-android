package br.com.psicoagenda.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.sync.SyncConflict
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.sync.NearbySyncManager
import br.com.psicoagenda.sync.SyncMergeEngine
import kotlinx.coroutines.launch

@Composable
fun SyncScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val controller = remember { NearbySyncManager(context) }
    DisposableEffect(controller) { onDispose { controller.close() } }
    val scope = rememberCoroutineScope()
    var upcomingAction by remember { mutableStateOf("DISCOVER") }
    var permissionHint by remember { mutableStateOf("") }
    var preflightError by remember { mutableStateOf("") }
    var previewReady by remember { mutableStateOf(false) }
    var conflicts by remember { mutableIntStateOf(-1) }
    var additions by remember { mutableIntStateOf(0) }
    var conflictItems by remember { mutableStateOf<List<SyncConflict>>(emptyList()) }
    val decisions = remember { mutableStateMapOf<String, String>() }
    var confirmDecisions by remember { mutableStateOf("") }
    val required = remember { when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.NEARBY_WIFI_DEVICES)
        Build.VERSION.SDK_INT >= 31 -> arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_EXTERNAL_STORAGE)
        Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_EXTERNAL_STORAGE)
    } }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it } && results.size == required.size) {
            if (upcomingAction == "ADVERTISE") controller.advertise() else controller.discover()
        } else permissionHint = "São necessárias permissões locais de proximidade para conectar os dois Androids."
    }
    fun begin(action: String) {
        upcomingAction = action
        if (required.all { androidx.core.content.ContextCompat.checkSelfPermission(context, it) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            if (action == "ADVERTISE") controller.advertise() else controller.discover()
        } else permissionLauncher.launch(required)
    }

    LaunchedEffect(controller.incoming) {
        conflicts = -1
        additions = 0
        conflictItems = emptyList()
        decisions.clear()
        confirmDecisions = ""
        preflightError = ""
        previewReady = false
        val remote = controller.incoming ?: return@LaunchedEffect
        try {
            val db = AppDatabase.get(context)
            val local = BackupManager.capture(db)
            val baseline = db.dao().baselinesForPeer(remote.fromId)
            val merged = SyncMergeEngine.merge(local, remote.snapshot, baseline)
            conflicts = merged.conflicts.size
            conflictItems = merged.conflicts
            additions = merged.newRecords
        } catch (e: Exception) { permissionHint = "Falha ao conferir dados recebidos: ${e.message}" }
    }

    // Revalidar a agenda resultante após CADA escolha. Uma escolha recebida
    // pode liberar o horário que a prévia conservadora local mantinha ocupado.
    LaunchedEffect(controller.incoming, decisions.toMap()) {
        previewReady = false
        preflightError = ""
        val remote = controller.incoming ?: return@LaunchedEffect
        try {
            val db = AppDatabase.get(context)
            val local = BackupManager.capture(db)
            val merged = SyncMergeEngine.merge(local, remote.snapshot,
                db.dao().baselinesForPeer(remote.fromId), decisions.toMap())
            BackupManager.validate(merged.merged)
            previewReady = true
        } catch (e: Exception) {
            preflightError = "Agenda ou dados incompatíveis: ${e.message}. " +
                "Revise as escolhas e os horários antes de mesclar."
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sincronização local", style = MaterialTheme.typography.titleLarge)
        Text("Sem servidor de prontuários. Os aparelhos precisam estar próximos, com o PsicoAgenda aberto e desbloqueado nos dois. Ative Wi-Fi e Bluetooth nos dois Androids: o Nearby não liga essas conexões automaticamente.",
            style = MaterialTheme.typography.bodySmall)
        Text("1. Em um aparelho, toque Anunciar. No outro, Procurar.\n2. Compare o mesmo código em ambos.\n3. Transfira os dados e confirme a mesclagem.\n4. Repita no sentido contrário para atualizar os dois.",
            style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { begin("ADVERTISE") }) { Text("Anunciar") }
            OutlinedButton(onClick = { begin("DISCOVER") }) { Text("Procurar") }
        }
        controller.foundId?.let {
            Button(onClick = controller::requestConnection) { Text("Conectar ao aparelho encontrado") }
        }
        controller.pairingId?.let {
            Card { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Confirme que o código abaixo é IGUAL nos dois aparelhos:")
                Text(controller.pairingDigits, style = MaterialTheme.typography.headlineLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { controller.approveToken(true) }) { Text("Códigos iguais") }
                    TextButton(onClick = { controller.approveToken(false) }) { Text("Recusar") }
                }
            } }
        }
        if (controller.connectedId != null) {
            Button(onClick = { controller.send(AppDatabase.get(context)) }) { Text("Enviar alterações deste aparelho") }
        }
        Text(controller.status, color = MaterialTheme.colorScheme.primary)
        if (permissionHint.isNotBlank()) Text(permissionHint, color = MaterialTheme.colorScheme.error)
        controller.incoming?.let { remote ->
            Card { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Dados recebidos", style = MaterialTheme.typography.titleMedium)
                Text("${remote.snapshot.patients.size} pacientes, ${remote.snapshot.appointments.size} sessões, ${remote.snapshot.notes.size} prontuários.")
                if (preflightError.isNotBlank()) {
                    Text(preflightError, color = MaterialTheme.colorScheme.error)
                }
                if (conflicts >= 0) {
                    Text("Novos registros possíveis: $additions · Conflitos: $conflicts")
                    if (conflicts > 0) {
                        Text("A mesclagem está bloqueada até você decidir o destino de CADA conflito. Faça antes um backup criptografado de ambos os aparelhos.",
                            color = MaterialTheme.colorScheme.error)
                        val localSnap = remember(remote) { mutableStateOf<Snapshot?>(null) }
                        LaunchedEffect(remote) { localSnap.value = BackupManager.capture(AppDatabase.get(context)) }
                        conflictItems.forEach { item ->
                            val key = "${item.type}|${item.id}"
                            val immutable = item.type in setOf("payment", "revision", "document", "audit")
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text("Conflito: ${conflictLabel(item.type)}", style = MaterialTheme.typography.titleSmall)
                                    Text("Neste aparelho: ${describeConflict(localSnap.value, item)}", style = MaterialTheme.typography.bodySmall)
                                    Text("Recebido: ${describeConflict(remote.snapshot, item)}", style = MaterialTheme.typography.bodySmall)
                                    if (immutable) {
                                        Text("Registro histórico protegido com mesmo ID e conteúdo diferente. " +
                                            "A transferência está bloqueada: não é permitido apagar ou substituir " +
                                            "pagamentos, documentos, revisões ou auditorias. Preserve backups dos dois aparelhos.",
                                            color = MaterialTheme.colorScheme.error)
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            FilterChip(selected = decisions[key] == "LOCAL", onClick = { decisions[key] = "LOCAL" },
                                                label = { Text("Manter local") })
                                            FilterChip(selected = decisions[key] == "REMOTE", onClick = { decisions[key] = "REMOTE" },
                                                label = { Text("Usar recebido") })
                                        }
                                    }
                                }
                            }
                        }
                        if (conflictItems.all { decisions.containsKey("${it.type}|${it.id}") }) {
                            OutlinedTextField(confirmDecisions, { confirmDecisions = it },
                                label = { Text("Digite CONFIRMAR para aplicar as escolhas") },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else Text("Analisando alterações...")
                val allDecided = conflictItems.all { decisions.containsKey("${it.type}|${it.id}") }
                Button(enabled = previewReady && preflightError.isBlank() &&
                        (conflicts == 0 || (conflicts > 0 && allDecided && confirmDecisions == "CONFIRMAR")),
                    onClick = { controller.applyIncoming(AppDatabase.get(context), decisions.toMap(), vm::reportMessage) }) {
                    Text(if (conflicts == 0) "Mesclar sem conflitos" else "Aplicar decisões confirmadas")
                }
                TextButton(onClick = controller::discardIncoming) { Text("Descartar transferência") }
            } }
        }
        Text("A transferência usa Nearby Connections com confirmação por código. O arquivo temporário é criptografado. Em conflitos, nunca usamos a regra 'última edição vence'.",
            style = MaterialTheme.typography.bodySmall)
    }
}

private fun conflictLabel(type: String): String = when (type) {
    "patient" -> "Cadastro"; "appointment" -> "Consulta"; "payment" -> "Pagamento"
    "clinical" -> "Evolução clínica"; "revision" -> "Versão clínica"
    "document" -> "Documento"; "waiting" -> "Lista de espera"
    "block" -> "Bloqueio"; "closing" -> "Fechamento"; "audit" -> "Auditoria"
    else -> "Registro"
}

/** Apenas no aparelho desbloqueado: informação suficiente para decisão explícita. */
private fun describeConflict(snapshot: Snapshot?, conflict: SyncConflict): String {
    if (snapshot == null) return "Consultando..."
    val id = conflict.id
    return when (conflict.type) {
        "patient" -> snapshot.patients.firstOrNull { it.id == id }?.let { "${DiscreetSettings.nameFor(it.id, it.name)} · ${it.phone} · versão ${it.version}" }
        "appointment" -> snapshot.appointments.firstOrNull { it.id == id }?.let { "${it.date} ${it.time} · ${it.status} · versão ${it.version}" }
        "clinical" -> snapshot.notes.firstOrNull { it.id == id }?.let { "${it.date}, versão ${it.version}: ${it.content.take(120)}" }
        "payment" -> snapshot.payments.firstOrNull { it.id == id }?.let { "${it.paidOn} · ${price(it.amountCents)}" }
        "document" -> snapshot.documents.firstOrNull { it.id == id }?.let { "${it.title} · versão ${it.version}" }
        "waiting" -> snapshot.waiting.firstOrNull { it.id == id }?.let { "${it.preferredPeriod} · ${it.note.take(70)}" }
        "block" -> snapshot.blocks.firstOrNull { it.id == id }?.let { "${it.date} ${it.startTime} · ${it.reason}" }
        "closing" -> snapshot.closings.firstOrNull { it.month == id }?.let { "${it.month} · ${price(it.receivedCents)}" }
        "revision" -> snapshot.revisions.firstOrNull { it.id == id }?.let { "Versão ${it.oldVersion} · ${it.oldContent.take(70)}" }
        "audit" -> snapshot.audit.firstOrNull { it.id == id }?.let { "${it.action} · ${it.description.take(70)}" }
        else -> null
    } ?: "Não encontrado"
}

