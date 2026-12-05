package br.com.psicoagenda.domain
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test
class FinancialOverflowTest {
    private val day = LocalDate.of(2026, 12, 5)
    private val max = Long.MAX_VALUE
    @Test fun saturatesEachSummaryComponentIndependently() {
        val due = FinancialCharge(day, max - 1L, 0, "REALIZADO")
        val planned = FinancialCharge(day, 15L, 0, "AGENDADO")
        val receipts = listOf(FinancialReceipt(day, max), FinancialReceipt(day, 1L))
        assertEquals(FinancialSummary(max, max, max - 1L),
            FinancialRules.summarize(day to day, listOf(due, planned), receipts))
        assertEquals(FinancialSummary(0, max, max),
            FinancialRules.summarize(day to day, listOf(due, due), emptyList()))
    }
    @Test fun capsEarlierPaymentsWithoutResettingOutstandingBalance() {
        val charge = ClosingCharge("a", day, 9_000L, "REALIZADO", false)
        val rows = listOf(ClosingReceipt("a", day.minusMonths(1), max),
            ClosingReceipt("a", day, 500L), ClosingReceipt("a", day.plusMonths(1), max))
        assertEquals(FinancialSummary(500L, 0L, 0L),
            FinancialRules.closing(YearMonth.from(day), listOf(charge), rows))
    }
    @Test fun preservesOrdinaryAndExactLimitAmounts() {
        val charge = FinancialCharge(day, 9_000L, 2_000L, "REALIZADO")
        val receipts = listOf(FinancialReceipt(day, 2_000L), FinancialReceipt(day.plusDays(1), 1L))
        assertEquals(FinancialSummary(2_000L, 7_000L, 7_000L),
            FinancialRules.summarize(day to day, listOf(charge), receipts))
        assertEquals(max, FinancialRules.summarize(day to day, emptyList(),
            listOf(FinancialReceipt(day, max - 1L), FinancialReceipt(day, 1L))).receivedCents)
    }
}
