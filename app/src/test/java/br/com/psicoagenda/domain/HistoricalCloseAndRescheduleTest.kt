package br.com.psicoagenda.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class HistoricalCloseAndRescheduleTest {
    private val dec = YearMonth.of(2026, 12)
    private val start = dec.atDay(1)
    private val end = dec.atEndOfMonth()
    private val session = ClosingCharge("fictícia", start.plusDays(9), 10_000L, "REALIZADO", false)

    @Test fun laterReceiptsDoNotRewriteHistoricalClosingBalance() {
        val receipts = listOf(ClosingReceipt(session.id, start.minusDays(1), 2_000L),
            ClosingReceipt(session.id, end, 3_000L),
            ClosingReceipt(session.id, end.plusDays(1), 5_000L))
        val result = FinancialRules.closing(dec, listOf(session), receipts)
        assertEquals(3_000L, result.receivedCents)
        assertEquals(5_000L, result.dueCents)
    }

    @Test fun closingKeepsCashFromOtherMonthAppointmentsAndExcludesUnchargedAbsence() {
        val absence = session.copy(id = "falta", status = "FALTOU")
        val future = session.copy(id = "futura", date = end.plusDays(2))
        val result = FinancialRules.closing(dec, listOf(absence, future),
            listOf(ClosingReceipt(future.id, end, 3_000L)))
        assertEquals(FinancialSummary(3_000L, 0L, 0L), result)
    }

    @Test fun pendingRescheduleCanReturnToOriginalSlot() {
        val slot = Slot(start, LocalTime.of(10, 7), 50)
        assertTrue(AppointmentPolicy.canRescheduleTo("AGUARDANDO_REMARCACAO", slot, slot))
    }

    @Test fun unchangedStillRejectedForActiveStatusAndNewSlotAllowed() {
        val slot = Slot(start, LocalTime.of(10, 7), 50)
        assertFalse(AppointmentPolicy.canRescheduleTo("AGENDADO", slot, slot))
        assertTrue(AppointmentPolicy.canRescheduleTo("CONFIRMADO", slot, slot.copy(date = start.plusDays(1))))
    }
}
