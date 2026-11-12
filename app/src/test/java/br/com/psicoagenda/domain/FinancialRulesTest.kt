package br.com.psicoagenda.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FinancialRulesTest {
    private val date = LocalDate.of(2026, 11, 12)
    @Test fun periodsIncludeLeapYearAndCrossYearWeek() {
        assertEquals(LocalDate.of(2024, 2, 29), FinancialRules.range(LocalDate.of(2024, 2, 10), "MES").second)
        assertEquals(LocalDate.of(2025, 12, 29) to LocalDate.of(2026, 1, 4),
            FinancialRules.range(LocalDate.of(2026, 1, 1), "SEMANA"))
        assertEquals(LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31), FinancialRules.range(date, "ANO"))
    }
    @Test fun partialPaymentsAndUnchargedAbsencesDoNotInflateExpectedBalance() {
        val charges = listOf(
            FinancialCharge(date, 10000, 4000, "REALIZADO"),
            FinancialCharge(date, 10000, 2000, "AGENDADO"),
            FinancialCharge(date, 10000, 0, "FALTOU", true),
            FinancialCharge(date, 10000, 0, "FALTOU"),
            FinancialCharge(date, 10000, 0, "CANCELADO"),
            FinancialCharge(date, 10000, 0, "REMARCADO"),
            FinancialCharge(date, 10000, 0, "AGUARDANDO_REMARCACAO"),
            FinancialCharge(date.plusDays(1), 10000, 0, "REALIZADO"))
        val summary = FinancialRules.summarize(FinancialRules.range(date, "DIA"), charges,
            listOf(FinancialReceipt(date, 4000), FinancialReceipt(date.minusDays(1), 2000)))
        assertEquals(FinancialSummary(4000, 24000, 16000), summary)
    }
    @Test fun receiptBelongsToPaymentDateEvenIfAppointmentIsInAnotherMonth() {
        assertEquals(FinancialSummary(5000, 0, 0), FinancialRules.summarize(
            FinancialRules.range(date, "MES"), listOf(FinancialCharge(date.minusMonths(1), 5000, 5000, "REALIZADO")),
            listOf(FinancialReceipt(date, 5000))))
    }
}
