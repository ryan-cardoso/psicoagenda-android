package br.com.psicoagenda.domain

import org.junit.Assert.*
import org.junit.Test

class ExpenseRulesTest {
    @Test fun `categorias obrigatorias do consultório`() {
        assertEquals(
            setOf("SALA_ALUGUEL", "CRP_CONSELHO", "SUPERVISAO", "INTERNET_TELEFONE", "PLATAFORMAS", "OUTROS"),
            ExpenseRules.CODES
        )
        ExpenseRules.CATEGORIES.forEach { (code, label) ->
            assertTrue(ExpenseRules.isKnown(code))
            assertTrue(label.isNotBlank())
        }
    }

    @Test fun `rotulo em portugues e categoria desconhecida cai em outros`() {
        assertEquals("Aluguel da sala", ExpenseRules.label("SALA_ALUGUEL"))
        assertEquals("Anuidade CRP", ExpenseRules.label("CRP_CONSELHO"))
        assertEquals("Supervisão", ExpenseRules.label("SUPERVISAO"))
        assertEquals("Internet e telefone", ExpenseRules.label("INTERNET_TELEFONE"))
        assertEquals("Plataformas", ExpenseRules.label("PLATAFORMAS"))
        assertEquals("Outros", ExpenseRules.label("OUTROS"))
        assertEquals("Outros", ExpenseRules.label("QUALQUER_COISA"))
        assertFalse(ExpenseRules.isKnown("QUALQUER_COISA"))
    }

    @Test fun `total soma centavos e lista vazia zera`() {
        assertEquals(0L, ExpenseRules.totalCents(emptyList()))
        assertEquals(15_000L, ExpenseRules.totalCents(listOf(10_000L, 5_000L)))
    }

    @Test fun `resultado liquido e receitas menos despesas e pode ser negativo`() {
        assertEquals(30_000L, ExpenseRules.netCents(50_000L, 20_000L))
        assertEquals(0L, ExpenseRules.netCents(20_000L, 20_000L))
        assertEquals(-5_000L, ExpenseRules.netCents(15_000L, 20_000L))
    }

    @Test fun `estouro de centavos vira erro em vez de silencioso`() {
        assertThrows(ArithmeticException::class.java) {
            ExpenseRules.totalCents(listOf(Long.MAX_VALUE, 1L))
        }
        assertThrows(ArithmeticException::class.java) {
            ExpenseRules.netCents(Long.MIN_VALUE, 1L)
        }
    }
}