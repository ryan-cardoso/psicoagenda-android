package br.com.psicoagenda.tests
import br.com.psicoagenda.sync.*
import br.com.psicoagenda.data.*
import br.com.psicoagenda.backup.*

fun main() {
    var passed = 0
    fun test(label: String, block: () -> Unit) { block(); passed++; println("OK $passed: $label") }
    fun snap(vararg patient: PatientEntity) = Snapshot(patients=patient.toList())
    val original = PatientEntity("p1", "Ana")
    val local = original.copy(name="Ana LOCAL",version=2)
    val remote = original.copy(name="Ana REMOTO",version=2)
    val baseline = SyncMergeEngine.newBaselines("celular", snap(original))
    test("uma mudança remota, local igual à linha-base") {
        val m = SyncMergeEngine.merge(snap(original),snap(remote),baseline)
        check(m.conflicts.isEmpty() && m.merged.patients.single() == remote)
    }
    test("uma mudança local, remoto igual à linha-base") {
        val m = SyncMergeEngine.merge(snap(local),snap(original),baseline)
        check(m.conflicts.isEmpty() && m.merged.patients.single() == local)
    }
    test("mudanças simultâneas nunca substituídas silenciosamente") {
        val m = SyncMergeEngine.merge(snap(local),snap(remote),baseline)
        check(m.conflicts.size == 1 && m.conflicts.single().type == "patient")
    }
    test("escolha manual manter local") {
        val m = SyncMergeEngine.merge(snap(local),snap(remote),baseline,mapOf("patient|p1" to "LOCAL"))
        check(m.conflicts.isEmpty() && m.merged.patients.single() == local)
    }
    test("escolha manual usar recebido") {
        val m = SyncMergeEngine.merge(snap(local),snap(remote),baseline,mapOf("patient|p1" to "REMOTE"))
        check(m.conflicts.isEmpty() && m.merged.patients.single() == remote)
    }
    test("decisão de conflito inválida rejeitada") {
        check(runCatching { SyncMergeEngine.merge(snap(local),snap(remote),baseline,mapOf("patient|p1" to "SOBRESCREVER")) }.isFailure)
    }
    test("novos registros são unidos sem sobrescrever") {
        val m = SyncMergeEngine.merge(snap(original),snap(original,PatientEntity("p2","Carla")),baseline)
        check(m.merged.patients.size == 2 && m.newRecords == 1)
    }
    test("sem linha-base, divergência exige escolha") {
        check(SyncMergeEngine.merge(snap(local),snap(remote),emptyList()).conflicts.size == 1)
    }
    test("mesmo conteúdo é idempotente") {
        val m = SyncMergeEngine.merge(snap(local),snap(local),baseline)
        check(m.conflicts.isEmpty() && m.newRecords == 0 && m.remoteUpdates == 0)
    }
    test("pagamento histórico divergente é bloqueado mesmo com decisão REMOTE") {
        val a = Snapshot(payments=listOf(PaymentEntity("pay", "a1", 1000)))
        val b = Snapshot(payments=listOf(PaymentEntity("pay", "a1", 2000)))
        val m = SyncMergeEngine.merge(a,b,emptyList(),mapOf("payment|pay" to "REMOTE"))
        check(m.conflicts.any { it.type == "payment" } && m.merged.payments.single().amountCents==1000L)
    }
    test("documento histórico divergente é bloqueado") {
        val a = Snapshot(documents=listOf(DocumentEntity("d1", "Original")))
        val b = Snapshot(documents=listOf(DocumentEntity("d1", "Alterado")))
        check(SyncMergeEngine.merge(a,b,emptyList(),mapOf("document|d1" to "REMOTE")).conflicts.isNotEmpty())
    }
    test("auditoria divergente é bloqueada") {
        val a = Snapshot(audit=listOf(AuditEventEntity("log", "antes")))
        val b = Snapshot(audit=listOf(AuditEventEntity("log", "depois")))
        check(SyncMergeEngine.merge(a,b,emptyList(),mapOf("audit|log" to "REMOTE")).conflicts.isNotEmpty())
    }
    test("baseline preserva identificador do aparelho e versão") {
        val b = SyncMergeEngine.newBaselines("tablet",snap(remote))
        check(b.single().key == "tablet|patient|p1" && b.single().version==2L)
    }
    test("versão do protocolo divergente é recusada") {
        check(runCatching { SyncMergeEngine.merge(Snapshot(formatVersion=99),Snapshot(),emptyList()) }.isFailure)
    }
    test("hash de linha-base existe para detectar conteúdo alterado") {
        val baseForPeer = SyncMergeEngine.newBaselines("celular",snap(original))
        check(baseForPeer.single().fingerprint.length == 64)
    }
    test("desvio de conteúdo com versão inalterada não é aceito automaticamente") {
        val poorlyVersioned = original.copy(name = "Edicao inesperada", version = 1)
        check(SyncMergeEngine.merge(snap(original), snap(poorlyVersioned), baseline).conflicts.size == 1)
    }
    test("linha-base antiga sem hash obriga conciliação manual") {
        val oldBase = listOf(SyncBaselineEntity("celular|patient|p1", "celular", "patient", "p1", 1))
        check(SyncMergeEngine.merge(snap(original), snap(remote), oldBase).conflicts.size == 1)
    }
    test("linha-base recebida não deve ser trocada pelo resultado local mesclado") {
        val chosenLocal = SyncMergeEngine.merge(snap(local), snap(remote), baseline,
            mapOf("patient|p1" to "LOCAL")).merged
        val actualPeerBaseline = SyncMergeEngine.newBaselines("celular",snap(remote))
        check(SyncMergeEngine.merge(chosenLocal, snap(remote), actualPeerBaseline).conflicts.isEmpty())
        val remoteChangedAgain = remote.copy(name = "Ana REMOTO segunda", version = 3)
        check(SyncMergeEngine.merge(chosenLocal, snap(remoteChangedAgain), actualPeerBaseline).conflicts.size == 1)
    }
    test("mudança remota posterior ao estado em comum é identificada e aplicada") {
        val updated = remote.copy(version=3, name="Nova informação remota")
        val peerCurrent = SyncMergeEngine.newBaselines("celular",snap(remote))
        val incoming = SyncMergeEngine.merge(snap(remote), snap(updated), peerCurrent)
        check(incoming.conflicts.isEmpty() && incoming.merged.patients.single()==updated)
    }
    test("alteração local sem mudança remota é preservada mesmo após conflito resolvido") {
        val after = SyncMergeEngine.merge(snap(local), snap(remote), baseline,
            mapOf("patient|p1" to "LOCAL")).merged
        val peerState = SyncMergeEngine.newBaselines("celular",snap(remote))
        val again = SyncMergeEngine.merge(after, snap(remote), peerState)
        check(again.conflicts.isEmpty() && again.merged.patients.single()==local)
    }
    test("hash identifica alteração mesmo que versão tenha aumentado indevidamente no mesmo conteúdo") {
        val remoteAgain = original.copy(version=2)
        val out = SyncMergeEngine.merge(snap(original),snap(remoteAgain),baseline)
        check(out.conflicts.isEmpty() && out.merged.patients.single()==remoteAgain)
    }
        println("PASSOU: $passed cenários de sincronização (lógica simulada, sem Android).")
}
