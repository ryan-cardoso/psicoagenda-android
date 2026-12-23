package br.com.psicoagenda.sync

import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.SyncBaselineEntity
import com.google.gson.Gson
import java.time.Instant
import java.security.MessageDigest

/** Conservador: mudanças simultâneas viram CONFLITO, nunca 'o mais recente ganha'. */
data class SyncConflict(val type: String, val id: String)
data class SyncMergeResult(val merged: Snapshot, val conflicts: List<SyncConflict>,
                           val newRecords: Int, val remoteUpdates: Int)

object SyncMergeEngine {
    private val gson = Gson()

    private fun fingerprint(record: Any): String = MessageDigest.getInstance("SHA-256")
        .digest(gson.toJson(record).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    fun merge(local: Snapshot, remote: Snapshot, baseline: List<SyncBaselineEntity>,
              resolutions: Map<String, String> = emptyMap()): SyncMergeResult {
        require(local.formatVersion == 3 && remote.formatVersion == 3) { "Formatos de banco incompatíveis." }
        require(resolutions.values.all { it in setOf("LOCAL", "REMOTE") }) { "Decisão de conflito inválida." }
        val base = baseline.associateBy { "${it.recordType}|${it.recordId}" }
        val conflicts = mutableListOf<SyncConflict>()
        var additions = 0
        var updates = 0
        fun <T> pick(type: String, first: List<T>, second: List<T>, id: (T) -> String,
                     version: (T) -> Long, immutable: Boolean = false): List<T> {
            val f = first.associateBy(id)
            val s = second.associateBy(id)
            return (f.keys + s.keys).distinct().sorted().mapNotNull { k ->
                val a = f[k]
                val b = s[k]
                when {
                    a == null && b != null -> { additions++; b }
                    b == null -> a
                    gson.toJson(a) == gson.toJson(b) -> a
                    else -> {
                        // Um pagamento, documento, revisão ou auditoria com o mesmo ID e
                        // conteúdo diferente é corrupção ou colisão; NÃO permitir sobrescrita.
                        if (immutable) {
                            conflicts += SyncConflict(type, k)
                            return@mapNotNull a
                        }
                        // Apenas um HASH de conteúdo comprovadamente compartilhado
                        // autoriza escolha automática. Versões iguais podem divergir.
                        val localRecord = requireNotNull(a)
                        val remoteRecord = requireNotNull(b)
                        val known = base["$type|$k"]
                        val previousHash = known?.fingerprint.orEmpty()
                        val localUnchanged = previousHash.isNotBlank() &&
                            version(localRecord) == known?.version && fingerprint(localRecord as Any) == previousHash
                        val remoteUnchanged = previousHash.isNotBlank() &&
                            version(remoteRecord) == known?.version && fingerprint(remoteRecord as Any) == previousHash
                        when {
                            localUnchanged && !remoteUnchanged && version(remoteRecord) > (known?.version ?: 0L) -> {
                                updates++; b
                            }
                            remoteUnchanged && !localUnchanged -> a
                            else -> {
                                val resolution = resolutions["$type|$k"]
                                if (resolution == null) conflicts += SyncConflict(type, k)
                                if (resolution == "REMOTE") { updates++; b } else a
                            }
                        }
                    }
                }
            }
        }
        val merged = Snapshot(
            3, Instant.now().toString(),
            pick("patient", local.patients, remote.patients, { it.id }, { it.version }),
            pick("appointment", local.appointments, remote.appointments, { it.id }, { it.version }),
            pick("payment", local.payments, remote.payments, { it.id }, { it.version }, true),
            pick("block", local.blocks, remote.blocks, { it.id }, { it.version }),
            pick("clinical", local.notes, remote.notes, { it.id }, { it.version }),
            pick("revision", local.revisions, remote.revisions, { it.id }, { it.oldVersion }, true),
            pick("document", local.documents, remote.documents, { it.id }, { it.version }, true),
            pick("waiting", local.waiting, remote.waiting, { it.id }, { it.version }),
            pick("closing", local.closings, remote.closings, { it.month }, { it.version }),
            pick("audit", local.audit, remote.audit, { it.id }, { 1L }, true),
            pick("expense", local.expenses, remote.expenses, { it.id }, { it.version }, true)
        )
        return SyncMergeResult(merged, conflicts, additions, updates)
    }

    /** Guarda o conteúdo REALMENTE recebido do outro aparelho. O resultado mesclado
     * ainda pode não existir no par até a sincronização de volta. */
    fun newBaselines(peer: String, s: Snapshot): List<SyncBaselineEntity> {
        fun <T> tagged(type: String, items: List<T>, id: (T) -> String, v: (T) -> Long) =
            items.map { SyncBaselineEntity("$peer|$type|${id(it)}", peer, type, id(it),
                v(it), fingerprint(it as Any)) }
        return buildList {
            addAll(tagged("patient", s.patients, { it.id }, { it.version }))
            addAll(tagged("appointment", s.appointments, { it.id }, { it.version }))
            addAll(tagged("payment", s.payments, { it.id }, { it.version }))
            addAll(tagged("expense", s.expenses, { it.id }, { it.version }))
            addAll(tagged("block", s.blocks, { it.id }, { it.version }))
            addAll(tagged("clinical", s.notes, { it.id }, { it.version }))
            addAll(tagged("revision", s.revisions, { it.id }, { it.oldVersion }))
            addAll(tagged("document", s.documents, { it.id }, { it.version }))
            addAll(tagged("waiting", s.waiting, { it.id }, { it.version }))
            addAll(tagged("closing", s.closings, { it.month }, { it.version }))
            addAll(tagged("audit", s.audit, { it.id }, { 1L }))
        }
    }
}
