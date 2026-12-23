package br.com.psicoagenda.export

import br.com.psicoagenda.data.ExpenseEntity
import org.junit.Assert.*
import org.junit.Test

/** O CSV de despesas reusa o helper BR: BOM UTF-8, ponto e vírgula e guarda contra injeção. */
class ReportExporterCsvTest {
    private fun expense(memo: String = "Aluguel da sala", amountCents: Long = 80_000) =
        ExpenseEntity(id = "e1", date = "2026-11-03", amountCents = amountCents,
            category = "SALA_ALUGUEL", memo = memo)

    @Test fun `csv tem bom utf8 separador ponto e virgula e colunas esperadas`() {
        val csv = ReportExporter.expensesCsv(listOf(expense()))
        assertTrue("CSV de despesas deve começar com BOM UTF-8", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Data;Categoria;Valor;Descrição"))
        assertTrue(csv.contains("\"2026-11-03\";\"Aluguel da sala\";\"800.00\";\"Aluguel da sala\""))
    }

    @Test fun `valor em centavos vira reais com duas casas`() {
        val csv = ReportExporter.expensesCsv(listOf(expense(amountCents = 123_456)))
        assertTrue(csv.contains("\"1234.56\""))
        val vazio = ReportExporter.expensesCsv(listOf(expense(amountCents = 5)))
        assertTrue(vazio.contains("\"0.05\""))
    }

    @Test fun `formula injection e neutralizada com apostrofo`() {
        val payloads = listOf("=CMD|'/C calc'!A0", "+1+1", "@SUM(A1:A9)", "-2+3", "\t=1+1", "\r@HYPERLINK")
        payloads.forEach { payload ->
            val csv = ReportExporter.expensesCsv(listOf(expense(memo = payload)))
            assertTrue("Injeção não neutralizada: '$payload'", csv.contains("'${payload.take(4)}"))
        }
    }

    @Test fun `linhas ordenadas por data e lista vazia so tem cabecalho`() {
        val csv = ReportExporter.expensesCsv(listOf(
            expense().copy(id = "b", date = "2026-11-20"),
            expense().copy(id = "a", date = "2026-11-02")))
        // O BOM UTF-8 é proteção do CSV (verificada no teste acima) e ocupa o início da
        // primeira linha; a divisão em linhas deve ignorá-lo, como já faz o ramo de lista vazia.
        val lines = csv.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList()
        assertEquals("Data;Categoria;Valor;Descrição", lines.first())
        assertTrue(lines[1].contains("\"2026-11-02\""))
        assertTrue(lines[2].contains("\"2026-11-20\""))
        assertTrue(ReportExporter.expensesCsv(emptyList())
            .removePrefix("\uFEFF").trim() == "Data;Categoria;Valor;Descrição")
    }
}