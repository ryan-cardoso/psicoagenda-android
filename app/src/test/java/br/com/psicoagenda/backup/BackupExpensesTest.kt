package br.com.psicoagenda.backup

import br.com.psicoagenda.data.ExpenseEntity
import br.com.psicoagenda.data.PatientEntity
import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Despesas dentro do backup criptografado .psa e compatibilidade com arquivos
 * antigos: um JSON sem o campo "expenses" (formato de versões anteriores)
 * continua válido e vira lista vazia após a normalização.
 */
class BackupExpensesTest {
    private val gson = Gson()
    private val person = PatientEntity(id = "test-person", name = "Pessoa fictícia")
    private val expense = ExpenseEntity(id = "test-expense", date = "2026-11-18",
        amountCents = 80_000, category = "SALA_ALUGUEL", memo = "Aluguel da sala")

    private fun sample() = Snapshot(
        formatVersion = 3, createdAt = "2026-11-11T00:00:00Z", patients = listOf(person),
        appointments = emptyList(), payments = emptyList(), blocks = emptyList(),
        notes = emptyList(), revisions = emptyList(), documents = emptyList(),
        waiting = emptyList(), closings = emptyList(), audit = emptyList(),
        expenses = listOf(expense)
    )

    @Test fun `despesa valida atravessa o ciclo json e permanece valida`() {
        val restored = BackupManager.legacyCompatible(
            gson.fromJson(gson.toJson(sample()), Snapshot::class.java)!!
        )
        assertEquals(1, restored.expenses.size)
        assertEquals("SALA_ALUGUEL", restored.expenses.single().category)
        assertEquals(80_000L, restored.expenses.single().amountCents)
        BackupManager.validate(restored)
    }

    @Test fun `backup antigo sem o campo expenses continua utilizavel`() {
        // Simula um .psa de versão anterior: JSON sem a propriedade "expenses".
        val oldJson = (gson.toJsonTree(sample()) as JsonObject)
            .also { it.remove("expenses") }.toString()
        val restored = BackupManager.legacyCompatible(
            gson.fromJson(oldJson, Snapshot::class.java)!!
        )
        assertEquals(0, restored.expenses.size)
        BackupManager.validate(restored)
    }

    @Test fun `categoria desconhecida e recusada`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(expenses = listOf(expense.copy(category = "FORA_DA_LISTA"))))
        }
    }

    @Test fun `valor zero ou negativo e recusado`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(expenses = listOf(expense.copy(amountCents = 0))))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(expenses = listOf(expense.copy(amountCents = -5))))
        }
    }

    @Test fun `data invalida e recusada`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(expenses = listOf(expense.copy(date = "18/11/2026"))))
        }
    }

    @Test fun `ids de despesa duplicados sao recusados`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validate(sample().copy(expenses = listOf(expense, expense)))
        }
    }

    @Test fun `previsao de restauracao informa a quantidade de despesas`() {
        assertEquals(1, BackupManager.preview(sample()).expenses)
    }
}