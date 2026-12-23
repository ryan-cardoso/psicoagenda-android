package br.com.psicoagenda.backup

import android.content.Context
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.security.SecureVault
import com.google.gson.Gson
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cinco cópias locais cifradas. Não resistem a perda/desinstalação: exportar .psa externo é obrigatório. */
object AutoBackupManager {
    private const val MAX_SNAPSHOT = 40 * 1024 * 1024
    private const val MAX_ENCRYPTED = 40 * 1024 * 1024 + 256
    private val gson = Gson()

    suspend fun maybeBackup(context: Context, db: AppDatabase) = withContext(Dispatchers.IO) {
        val pref = context.getSharedPreferences("psicoagenda_local_preferences", Context.MODE_PRIVATE)
        if (!pref.getBoolean("auto_backup", true)) return@withContext
        val root = File(context.filesDir, "local_backups")
        check(root.isDirectory || root.mkdirs()) { "Pasta de cópias locais indisponível." }
        val previousFiles = root.listFiles { f ->
            f.isFile && f.name.startsWith("auto_") && f.name.endsWith(".psa_local")
        }.orEmpty().toList()
        val last = pref.getLong("last_auto_backup", 0L)
        // A preferência indica quando houve uma cópia, não se ela continua utilizável.
        if (AutoBackupCadence.canSkip(System.currentTimeMillis(), last, previousFiles) { file ->
                readVerifiedLocalSnapshot(file)
            }) {
            return@withContext
        }
        val snapshot = BackupManager.capture(db)
        BackupManager.validate(snapshot)
        val raw = gson.toJson(snapshot).toByteArray(Charsets.UTF_8)
        val expectedHash = BackupDigest.of(raw)
        val zipped = try { BoundedGzip.compress(raw, MAX_SNAPSHOT, MAX_SNAPSHOT) }
                     finally { raw.fill(0) }
        val encrypted = try { SecureVault.sealLocalBackup(zipped) }
                        finally { zipped.fill(0) }
        require(encrypted.size <= MAX_ENCRYPTED) { "Cópia local grande demais." }
        val orderingTimestamp = AutoBackupCadence.nextFilenameTimestamp(System.currentTimeMillis(), previousFiles)
        val target = File(root, "auto_${orderingTimestamp}_${UUID.randomUUID()}.psa_local")
        val temp = File(root, ".pending_${UUID.randomUUID()}")
        try {
            temp.outputStream().use { stream -> stream.write(encrypted); stream.fd.sync() }
            check(temp.length() == encrypted.size.toLong()) { "Gravação incompleta." }
            // Faz a leitura completa DOS BYTES GRAVADOS: GCM, gzip, JSON, relacionamentos
            // e igualdade dos dados. Criptografia válida, sozinha, não prova que a cópia
            // pode ser restaurada (por exemplo, um gzip/JSON danificado antes de cifrar).
            readVerifiedLocalSnapshot(temp, expectedHash)
            check(temp.renameTo(target)) { "Não foi possível finalizar o backup local." }
            check(pref.edit().putLong("last_auto_backup", System.currentTimeMillis()).commit()) {
                "Não foi possível registrar a cópia local."
            }
            val copies = root.listFiles { f ->
                f.isFile && f.name.startsWith("auto_") && f.name.endsWith(".psa_local")
            }.orEmpty().toList()
            LocalBackupSelector.newestFirst(copies).drop(5).forEach { it.delete() }
        } finally { temp.delete(); encrypted.fill(0) }
    }

    data class RestoredLocalBackup(
        val backupFilename: String,
        val snapshotCreatedAt: String,
        val skippedNewerCopies: Int
    )

    /**
     * Seleciona a cópia válida mais recente. Uma cópia corrompida não impede
     * examinar cópias anteriores; NENHUMA alteração é feita durante a busca.
     * Depois de escolher e validar, a restauração é uma só transação atômica.
     */
    suspend fun restoreLatest(context: Context, db: AppDatabase): RestoredLocalBackup =
        withContext(Dispatchers.IO) {
            val root = File(context.filesDir, "local_backups")
            val candidates = LocalBackupSelector.newestFirst(root.listFiles { f ->
                f.isFile && f.name.startsWith("auto_") && f.name.endsWith(".psa_local")
            }.orEmpty().toList())

            val (file, snapshot) = LocalBackupSelector.latestValid(candidates) { candidate ->
                readVerifiedLocalSnapshot(candidate)
            }
            // Não capturar erros de banco aqui: nunca tentar outra cópia após
            // uma falha da transação, pois isso poderia perder dados recentes.
            BackupManager.replaceAll(db, snapshot)
            RestoredLocalBackup(file.name, snapshot.createdAt, candidates.indexOf(file))
        }

    /** Autenticação, descompactação e conferência de relações ANTES de gravar. */
    private fun readVerifiedLocalSnapshot(file: File, expectedHash: ByteArray? = null): Snapshot {
        require(file.length() in 29..MAX_ENCRYPTED.toLong()) {
            "Cópia local inválida ou muito grande."
        }
        val encrypted = file.readBytes()
        val zipped = try { SecureVault.openLocalBackup(encrypted) }
                     finally { encrypted.fill(0) }
        val json = try { BoundedGzip.decompress(zipped, MAX_SNAPSHOT, MAX_SNAPSHOT) }
                   finally { zipped.fill(0) }
        val snapshot = try {
            if (expectedHash != null) {
                BackupDigest.requireMatches(expectedHash, json)
            }
            gson.fromJson(String(json, Charsets.UTF_8), Snapshot::class.java)
                ?: error("Backup vazio.")
        } finally { json.fill(0) }
        // Cópias locais de versões anteriores não têm despesas; normaliza antes de validar.
        val normalized = BackupManager.legacyCompatible(snapshot)
        BackupManager.validate(normalized)
        return normalized
    }

}
