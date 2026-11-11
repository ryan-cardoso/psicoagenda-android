package br.com.psicoagenda.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RulesTest {
    @Test fun `consultas em sequencia nao conflitam`() {
        val day = LocalDate.of(2026, 12, 1)
        assertFalse(SchedulingRules.overlaps(
            Slot(day, LocalTime.of(9, 0), 50),
            Slot(day, LocalTime.of(9, 50), 50)
        ))
    }

    @Test fun `consultas sobrepostas conflitam`() {
        val day = LocalDate.of(2026, 12, 1)
        assertTrue(SchedulingRules.overlaps(
            Slot(day, LocalTime.of(9, 0), 50),
            Slot(day, LocalTime.of(9, 30), 50)
        ))
    }

    @Test fun `proximas 15 gera 16 datas semanais`() {
        val first = LocalDate.of(2026, 12, 1)
        val dates = SchedulingRules.weeklyDates(first, 15)
        assertEquals(16, dates.size)
        assertEquals(first.plusWeeks(15), dates.last())
    }

    @Test fun `dinheiro e guardado em centavos`() {
        assertEquals(12050L, MoneyRules.parseCents("120,50"))
        assertEquals(12050L, MoneyRules.parseCents("120.50"))
        assertEquals(120050L, MoneyRules.parseCents("1.200,50"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `valor negativo nao e permitido`() {
        MoneyRules.parseCents("-1,00")
    }
}
