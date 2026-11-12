package br.com.psicoagenda.sync

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.psicoagenda.backup.BackupManager
import br.com.psicoagenda.backup.BoundedGzip
import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.AppDatabase
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import com.google.gson.Gson
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Conexão P2P Nearby: exige conferir token em AMBOS os aparelhos.
 * O arquivo transferido é AES-256-GCM; chave efêmera enviada dentro do canal Nearby já autenticado.
 * No recebimento, TODA mesclagem deve ser confirmada pela usuária e conflitos bloqueiam a gravação. */
class NearbySyncManager(private val context: Context) {
    private val client = Nearby.getConnectionsClient(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val serviceId = "br.com.psicoagenda.app.sync.v1"
    private val strategy = Strategy.P2P_POINT_TO_POINT
    // Independente da ordem de construção da tela/ViewModel: nunca enviar ID vazio.
    private val deviceId = context.getSharedPreferences("psicoagenda_local_preferences", Context.MODE_PRIVATE)
        .let { prefs -> prefs.getString("device_id", null)?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("device_id", it).commit() } }

    var status by mutableStateOf("Desconectado")
        private set
    var foundId by mutableStateOf<String?>(null)
        private set
    var pairingId by mutableStateOf<String?>(null)
        private set
    var pairingDigits by mutableStateOf("")
        private set
    var connectedId by mutableStateOf<String?>(null)
        private set
    var incoming by mutableStateOf<Incoming?>(null)
        private set

    data class Incoming(
        val fromId: String, val snapshot: Snapshot,
        val endpointId: String, val sessionEpoch: Long
    )
    private val sessionGate = SyncSessionGate()
    private var approvedEndpoint: String? = null

    private val incomingFiles = mutableMapOf<Long, Payload>()
    private val metadata = mutableMapOf<Long, JSONObject>()
    private val completedFiles = mutableSetOf<Long>()
    private val sentFiles = mutableMapOf<Long, File>()

    /** Nunca conservar payloads, metadados ou pré-visualizações após trocar de par. */
    private fun clearTransfers() {
        incoming = null
        incomingFiles.values.forEach { runCatching { it.close() } }
        incomingFiles.clear()
        metadata.clear()
        completedFiles.clear()
        sentFiles.values.forEach { it.delete() }
        sentFiles.clear()
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            foundId = endpointId
            status = "Dispositivo encontrado: ${info.endpointName}. Toque em Conectar."
        }
        override fun onEndpointLost(endpointId: String) {
            if (foundId == endpointId) { foundId = null; status = "Aparelho saiu do alcance." }
        }
    }
    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Um novo pareamento invalida todas as mensagens anteriores.
            sessionGate.invalidate()
            clearTransfers()
            connectedId = null
            approvedEndpoint = null
            pairingId = endpointId
            pairingDigits = info.authenticationDigits
            status = "Compare o código nos dois aparelhos e confirme nos dois."
        }
        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess && approvedEndpoint == endpointId) {
                sessionGate.authenticated(endpointId)
                connectedId = endpointId
                pairingId = null
                approvedEndpoint = null
                client.stopAdvertising(); client.stopDiscovery()
                status = "Conexão autenticada. Você pode transferir os dados."
            } else {
                if (result.status.isSuccess) client.disconnectFromEndpoint(endpointId)
                if (pairingId == endpointId || approvedEndpoint == endpointId) {
                    sessionGate.invalidate()
                    clearTransfers()
                    connectedId = null
                    pairingId = null
                    approvedEndpoint = null
                    status = "Conexão recusada ou não estabelecida."
                }
            }
        }
        override fun onDisconnected(endpointId: String) {
            if (sessionGate.allows(endpointId) || pairingId == endpointId ||
                approvedEndpoint == endpointId) {
                sessionGate.invalidate()
                clearTransfers()
                connectedId = null
                pairingId = null
                approvedEndpoint = null
                status = "Conexão encerrada. Transferências incompletas foram descartadas."
            }
        }
    }
    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (!sessionGate.allows(endpointId)) {
                if (payload.type == Payload.Type.FILE) payload.close()
                return // não aceitar dados de aparelho desconectado ou ainda não autenticado
            }
            try {
                when (payload.type) {
                    Payload.Type.BYTES -> {
                        val bytes = payload.asBytes() ?: error("Metadados ausentes.")
                        require(bytes.size <= SyncTransportLimits.MAX_HEADER_BYTES) {
                            "Cabeçalho de transferência excessivo."
                        }
                        val data = JSONObject(String(bytes, Charsets.UTF_8))
                        if (data.optString("type") != "snapshot-key") return
                        val id = data.getLong("payloadId")
                        val key = Base64.decode(data.getString("key"), Base64.NO_WRAP)
                        try {
                            require(SyncTransportLimits.validHeader(
                                data.getString("deviceId"), deviceId, key, data.getString("sha256")
                            )) { "Metadados de transferência inválidos." }
                        } finally { key.fill(0) }
                        require(!metadata.containsKey(id)) { "Cabeçalho duplicado." }
                        require(metadata.size < SyncTransportLimits.MAX_PENDING_TRANSFERS) {
                            "Muitos arquivos pendentes."
                        }
                        metadata[id] = data
                        processIfReady(id, endpointId)
                    }
                    Payload.Type.FILE -> {
                        require(!incomingFiles.containsKey(payload.id)) { "Arquivo duplicado." }
                        require(incomingFiles.size < SyncTransportLimits.MAX_PENDING_TRANSFERS) {
                            "Muitos arquivos recebidos."
                        }
                        incomingFiles[payload.id] = payload
                        processIfReady(payload.id, endpointId)
                    }
                }
            } catch (_: Exception) {
                if (payload.type == Payload.Type.FILE &&
                    incomingFiles[payload.id] !== payload) payload.close()
                status = "Transferência recusada: mensagem inesperada ou excessiva."
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (!sessionGate.allows(endpointId)) return
            // Atualização de transferência de SAÍDA: não criar entrada de recebimento falsa.
            val outgoing = sentFiles[update.payloadId]
            if (outgoing != null) {
                if (update.status == PayloadTransferUpdate.Status.SUCCESS ||
                    update.status == PayloadTransferUpdate.Status.FAILURE ||
                    update.status == PayloadTransferUpdate.Status.CANCELED) {
                    sentFiles.remove(update.payloadId)?.delete()
                    if (update.status != PayloadTransferUpdate.Status.SUCCESS) {
                        status = "Envio interrompido. O banco local não foi alterado."
                    }
                }
                return
            }
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                // BYTES têm seu próprio ID; apenas um FILE recebido pode ser processado.
                if (incomingFiles.containsKey(update.payloadId)) {
                    completedFiles.add(update.payloadId)
                    processIfReady(update.payloadId, endpointId)
                }
            } else if (update.status == PayloadTransferUpdate.Status.FAILURE ||
                update.status == PayloadTransferUpdate.Status.CANCELED) {
                incomingFiles.remove(update.payloadId)?.close()
                metadata.remove(update.payloadId)
                completedFiles.remove(update.payloadId)
                status = "Transferência interrompida. Os dados locais não foram modificados."
            }
        }
    }

    fun advertise() {
        closeSession()
        status = "Aguardando o outro aparelho..."
        client.startAdvertising("PsicoAgenda", serviceId, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { status = "Não foi possível anunciar. Confira Wi-Fi, Bluetooth e permissões: ${it.message}" }
    }
    fun discover() {
        closeSession()
        status = "Procurando dispositivos próximos..."
        client.startDiscovery(serviceId, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { status = "Busca não iniciada. Confira Wi-Fi, Bluetooth e permissões: ${it.message}" }
    }
    fun requestConnection() {
        val id = foundId ?: return
        client.requestConnection("PsicoAgenda", id, lifecycle)
            .addOnFailureListener { status = "Falha na solicitação: ${it.message}" }
    }
    fun approveToken(accepted: Boolean) {
        val id = pairingId ?: return
        if (accepted) {
            approvedEndpoint = id
            client.acceptConnection(id, payloadCallback)
                .addOnFailureListener {
                    approvedEndpoint = null
                    sessionGate.invalidate()
                    clearTransfers()
                    status = "Falha ao confirmar: ${it.message}"
                }
        } else {
            client.rejectConnection(id)
            approvedEndpoint = null
            sessionGate.invalidate()
            clearTransfers()
        }
        pairingId = null
    }

    fun send(db: AppDatabase) {
        val endpoint = connectedId ?: run { status = "Primeiro conecte os dois aparelhos."; return }
        scope.launch {
            try {
                status = "Preparando transferência criptografada..."
                val snap = BackupManager.capture(db)
                val compressed = withContext(Dispatchers.Default) {
                    val json = Gson().toJson(snap).toByteArray(Charsets.UTF_8)
                    try { BoundedGzip.compress(json, 40 * 1024 * 1024, 40 * 1024 * 1024) }
                    finally { json.fill(0) }
                }
                require(compressed.size <= 40 * 1024 * 1024) { "Dados excedem o limite de 40 MB." }
                val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
                val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                val encrypted = cipher.doFinal(compressed)
                compressed.fill(0)
                // Arquivo temporário só contém bytes CIFRADOS, nunca a planilha/prontuário em texto.
                val tempfile = File(context.cacheDir, "transfer_${UUID.randomUUID()}.enc")
                withContext(Dispatchers.IO) { tempfile.writeBytes(iv + encrypted) }
                val file = Payload.fromFile(tempfile).apply { setSensitive(true) }
                sentFiles[file.id] = tempfile
                val header = JSONObject().put("type", "snapshot-key")
                    .put("payloadId", file.id).put("deviceId", deviceId)
                    .put("key", Base64.encodeToString(key, Base64.NO_WRAP))
                    .put("sha256", sha256(iv + encrypted))
                client.sendPayload(endpoint, Payload.fromBytes(header.toString().toByteArray(Charsets.UTF_8)))
                    .addOnFailureListener { status = "Falha ao enviar metadados: ${it.message}" }
                client.sendPayload(endpoint, file)
                    .addOnSuccessListener { status = "Envio iniciado; aguarde a confirmação de transferência." }
                    .addOnFailureListener { status = "Falha ao enviar arquivo: ${it.message}"; tempfile.delete() }
                key.fill(0)
            } catch (e: Exception) { status = "Não foi possível transferir: ${e.message}" }
        }
    }

    private fun processIfReady(id: Long, endpointId: String) {
        if (!sessionGate.allows(endpointId) || id !in completedFiles) return
        val payload = incomingFiles.remove(id) ?: return
        val meta = metadata.remove(id) ?: run { incomingFiles[id] = payload; return }
        completedFiles.remove(id)
        val generation = sessionGate.epoch
        scope.launch {
            try {
                if (!sessionGate.allows(endpointId, generation)) return@launch
                status = "Conferindo integridade e lendo dados recebidos..."
                require((payload.asFile()?.size ?: Long.MAX_VALUE) <=
                    SyncTransportLimits.MAX_TRANSFER_BYTES.toLong()) { "Arquivo muito grande." }
                val sealed = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(
                        payload.asFile()?.asUri() ?: error("Arquivo não encontrado")
                    )?.use { input ->
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        while (true) {
                            val count = input.read(buffer)
                            if (count == -1) break
                            require(out.size() + count <= SyncTransportLimits.MAX_TRANSFER_BYTES) {
                                "Arquivo de transferência excede limite."
                            }
                            out.write(buffer, 0, count)
                        }
                        out.toByteArray()
                    } ?: error("Arquivo não acessível")
                }
                require(sessionGate.allows(endpointId, generation)) { "Sessão encerrada." }
                require(sha256(sealed) == meta.getString("sha256")) {
                    "Transferência corrompida."
                }
                val key = Base64.decode(meta.getString("key"), Base64.NO_WRAP)
                val compressed = try {
                    require(key.size == 32 && sealed.size > 28) { "Chave ou arquivo inválidos." }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"),
                        GCMParameterSpec(128, sealed.copyOfRange(0, 12)))
                    cipher.doFinal(sealed.copyOfRange(12, sealed.size))
                } finally { key.fill(0); sealed.fill(0) }
                val json = withContext(Dispatchers.Default) {
                    try {
                        BoundedGzip.decompress(compressed,
                            SyncTransportLimits.MAX_TRANSFER_BYTES, SyncTransportLimits.MAX_TRANSFER_BYTES)
                    } finally { compressed.fill(0) }
                }
                val from = meta.getString("deviceId")
                require(from.isNotBlank() && from.length <= 128 && from != deviceId) {
                    "Identificação do aparelho remetente inválida."
                }
                val decoded = try {
                    Gson().fromJson(String(json, Charsets.UTF_8), Snapshot::class.java)
                        ?: error("Mensagem sem conteúdo.")
                } finally { json.fill(0) }
                BackupManager.validate(decoded)
                // O processamento pode levar segundos: uma desconexão invalida este resultado.
                if (!sessionGate.allows(endpointId, generation)) return@launch
                incoming = Incoming(from, decoded, endpointId, generation)
                status = "Transferência recebida. Compare as alterações antes de aplicar."
            } catch (e: Exception) {
                if (sessionGate.allows(endpointId, generation)) {
                    status = "Transferência descartada: ${e.message}. Os dados atuais não mudaram."
                }
            } finally {
                val uri = payload.asFile()?.asUri()
                if (uri != null) {
                    try { context.contentResolver.delete(uri, null, null) }
                    catch (_: Exception) { }
                }
                payload.close()
            }
        }
    }

    fun discardIncoming() { incoming = null; status = "Transferência descartada sem alterar os dados." }
    fun applyIncoming(db: AppDatabase, resolutions: Map<String, String>, onComplete: (String) -> Unit) {
        val received = incoming ?: return
        if (!sessionGate.allows(received.endpointId, received.sessionEpoch)) {
            discardIncoming()
            onComplete("A sessão foi encerrada. Pareie os aparelhos e transfira novamente.")
            return
        }
        scope.launch {
            try {
                require(sessionGate.allows(received.endpointId, received.sessionEpoch)) {
                    "Sessão encerrada antes de aplicar os dados."
                }
                // Estado local, conflitos, restauração, auditoria e linha-base na MESMA transação.
                // Se o usuário editar algo enquanto revê a transferência, o conflito é recalculado.
                val result = BackupManager.mergeFromPeer(db, received.snapshot, received.fromId,
                    resolutions, deviceId)
                incoming = null
                status = "Mesclagem concluída. Transfira no sentido inverso para atualizar o outro aparelho."
                onComplete("${result.newRecords} registros recebidos, ${result.remoteUpdates} atualizados.")
            } catch (e: Exception) {
                status = "Sincronização interrompida sem conclusão: ${e.message}"
                onComplete(status)
            }
        }
    }

    private fun sha256(input: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(input).joinToString("") { "%02x".format(it) }
    private fun closeSession() {
        sessionGate.invalidate()
        clearTransfers()
        client.stopAllEndpoints()
        client.stopDiscovery(); client.stopAdvertising()
        connectedId = null; pairingId = null; foundId = null
        approvedEndpoint = null
    }
    fun close() { closeSession(); scope.cancel() }
}
