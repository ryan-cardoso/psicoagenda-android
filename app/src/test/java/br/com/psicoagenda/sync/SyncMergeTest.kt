package br.com.psicoagenda.sync

import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.data.SyncBaselineEntity
import org.junit.Assert.*
import org.junit.Test

class SyncMergeTest {
    private fun snapshot(vararg patients: PatientEntity): Snapshot = Snapshot(
        formatVersion = 3, createdAt = "2026-11-11T00:00:00Z", patients = patients.toList(),
        appointments = emptyList(), payments = emptyList(), blocks = emptyList(), notes = emptyList(),
        revisions = emptyList(), documents = emptyList(), waiting = emptyList(),
        closings = emptyList(), audit = emptyList()
    )
    private val baseline = SyncMergeEngine.newBaselines("celular", snapshot(PatientEntity("p", "Pessoa fictícia")))

    @Test fun `consultas criadas com IDs diferentes no mesmo horario devem impedir mesclagem`() {
        val patient = PatientEntity("p", "Pessoa fictícia")
        val appointmentOne = br.com.psicoagenda.data.AppointmentEntity(
            "a-tablet", "p", "2026-11-18", "09:00", durationMinutes = 50)
        val appointmentTwo = br.com.psicoagenda.data.AppointmentEntity(
            "a-celular", "p", "2026-11-18", "09:30", durationMinutes = 50)
        val local = snapshot(patient).copy(appointments = listOf(appointmentOne))
        val remote = snapshot(patient).copy(appointments = listOf(appointmentTwo))
        val result = SyncMergeEngine.merge(local, remote, emptyList())
        assertEquals(2, result.merged.appointments.size)
        assertThrows(IllegalArgumentException::class.java) {
            br.com.psicoagenda.backup.BackupManager.validate(result.merged)
        }
    }

    @Test fun `modificacoes concorrentes exigem decisao`() {
        val previous = PatientEntity("p", "Pessoa fictícia")
        val local = previous.copy(phone = "111", version = 2)
        val remote = previous.copy(phone = "222", version = 2)
        val result = SyncMergeEngine.merge(snapshot(local), snapshot(remote), baseline)
        assertEquals(1, result.conflicts.size)
    }
    @Test fun `decisao local preserva registro local`() {
        val previous = PatientEntity("p", "Pessoa fictícia")
        val result = SyncMergeEngine.merge(snapshot(previous.copy(phone="111",version=2)),
            snapshot(previous.copy(phone="222",version=2)), baseline, mapOf("patient|p" to "LOCAL"))
        assertTrue(result.conflicts.isEmpty())
        assertEquals("111", result.merged.patients.single().phone)
    }
    @Test fun `decisao recebida preserva registro recebido`() {
        val previous = PatientEntity("p", "Pessoa fictícia")
        val result = SyncMergeEngine.merge(snapshot(previous.copy(phone="111",version=2)),
            snapshot(previous.copy(phone="222",version=2)), baseline, mapOf("patient|p" to "REMOTE"))
        assertTrue(result.conflicts.isEmpty())
        assertEquals("222", result.merged.patients.single().phone)
    }
    @Test fun `registro novo chega sem sobrescrever outros`() {
        val a = PatientEntity("p", "Pessoa fictícia")
        val b = PatientEntity("novo", "Pessoa de teste")
        val result = SyncMergeEngine.merge(snapshot(a), snapshot(a,b), baseline)
        assertEquals(2, result.merged.patients.size)
        assertEquals(1, result.newRecords)
        assertTrue(result.conflicts.isEmpty())
    }
    @Test fun `pagamento historico nao pode ser trocado nem com escolha manual`() {
        val current = snapshot().copy(payments = listOf(br.com.psicoagenda.data.PaymentEntity(
            "pay", "appt", 1000, "2026-11-18")))
        val other = snapshot().copy(payments = listOf(br.com.psicoagenda.data.PaymentEntity(
            "pay", "appt", 2000, "2026-11-18")))
        val result = SyncMergeEngine.merge(current, other, emptyList(), mapOf("payment|pay" to "REMOTE"))
        assertEquals(1, result.conflicts.size)
        assertEquals(1000L, result.merged.payments.single().amountCents)
    }
    @Test fun `divergencia sem linha base nunca e aceita em silencio`() {
        val a = PatientEntity("p", "Pessoa fictícia", phone = "001", version = 2)
        val b = PatientEntity("p", "Pessoa fictícia", phone = "002", version = 2)
        assertEquals(1, SyncMergeEngine.merge(snapshot(a), snapshot(b), emptyList()).conflicts.size)
    }
    @Test fun `escolha local nao deve ser substituida por edicao posterior de versao remota`() {
        val original = PatientEntity("p", "Pessoa fictícia")
        val local = original.copy(phone="111", version=2)
        val remote = original.copy(phone="222", version=2)
        val first = SyncMergeEngine.merge(snapshot(local), snapshot(remote), baseline,
            mapOf("patient|p" to "LOCAL"))
        assertTrue(first.conflicts.isEmpty())
        val peerState = SyncMergeEngine.newBaselines("celular", snapshot(remote))
        val second = SyncMergeEngine.merge(first.merged,
            snapshot(remote.copy(phone="333", version=3)), peerState)
        assertEquals(1, second.conflicts.size)
        assertEquals("111", second.merged.patients.single().phone)
    }
    @Test fun `versao sem hash legado exige revisao`() {
        val oldBase = listOf(SyncBaselineEntity(
            key="celular|patient|p", peerId="celular", recordType="patient", recordId="p", version=1))
        val a = PatientEntity("p", "Pessoa fictícia")
        val b = a.copy(phone="011", version=2)
        assertEquals(1, SyncMergeEngine.merge(snapshot(a), snapshot(b), oldBase).conflicts.size)
    }
    @Test fun `conteudo diferente na mesma versao exige revisao`() {
        val a = PatientEntity("p", "Pessoa fictícia")
        val b = a.copy(phone="011")
        assertEquals(1, SyncMergeEngine.merge(snapshot(a), snapshot(b), baseline).conflicts.size)
    }
    @Test fun `escolha recebida pode resolver colisao da previa local`() {
        val patient = PatientEntity("p", "Pessoa fictícia")
        val localSlot = br.com.psicoagenda.data.AppointmentEntity("a", "p", "2026-11-18", "09:00")
        val remoteSlot = localSlot.copy(time = "11:00", version = 2)
        val newSlot = localSlot.copy(id = "b", time = "09:30")
        val local = snapshot(patient).copy(appointments = listOf(localSlot))
        val remote = snapshot(patient).copy(appointments = listOf(remoteSlot, newSlot))
        br.com.psicoagenda.backup.BackupManager.validate(local)
        br.com.psicoagenda.backup.BackupManager.validate(remote)
        assertThrows(IllegalArgumentException::class.java) {
            br.com.psicoagenda.backup.BackupManager.validate(SyncMergeEngine.merge(local, remote, emptyList()).merged)
        }
        val resolved = SyncMergeEngine.merge(local, remote, emptyList(), mapOf("appointment|a" to "REMOTE"))
        assertTrue(resolved.conflicts.isEmpty())
        br.com.psicoagenda.backup.BackupManager.validate(resolved.merged)
        assertEquals(2, resolved.merged.appointments.size)
    }
}

