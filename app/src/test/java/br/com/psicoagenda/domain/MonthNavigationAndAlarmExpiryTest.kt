package br.com.psicoagenda.domain

import br.com.psicoagenda.notify.ReminderTime
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MonthNavigationAndAlarmExpiryTest {
    @Test fun monthNavigationRestoresChosenDayAfterShortFebruary() {
        val january = LocalDate.of(2026, 1, 31)
        val february = FinancialRules.move(january, "MES", 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), february)
        assertEquals(LocalDate.of(2026, 3, 31), FinancialRules.move(february, "MES", 1, 31))
        assertEquals(january, FinancialRules.move(february, "MES", -1, 31))
    }

    @Test fun yearNavigationRestoresLeapDayWithoutChangingMonth() {
        val leap = LocalDate.of(2024, 2, 29)
        val nextYear = FinancialRules.move(leap, "ANO", 1, 29)
        assertEquals(LocalDate.of(2025, 2, 28), nextYear)
        assertEquals(leap, FinancialRules.move(nextYear, "ANO", -1, 29))
    }

    @Test fun dayAndWeekStillAdvanceRelativeToVisibleDate() {
        val selected = LocalDate.of(2026, 2, 27)
        assertEquals(LocalDate.of(2026, 2, 28), FinancialRules.move(selected, "DIA", 1, 31))
        assertEquals(LocalDate.of(2026, 3, 6), FinancialRules.move(selected, "SEMANA", 1, 31))
    }

    @Test fun delayedReminderIsOnlyUsefulBeforeAppointmentStart() {
        val at = 1_800_000_000_000L
        val start = ReminderTime.appointmentStart(at, 30)
        assertEquals(1_800_001_800_000L, start)
        assertTrue(ReminderTime.shouldDeliver(1_800_001_799_999L, start))
        assertFalse(ReminderTime.shouldDeliver(1_800_001_800_000L, start))
        assertFalse(ReminderTime.shouldDeliver(1_800_001_800_001L, start))
    }

    @Test fun oldAlarmWithoutDeadlineRemainsCompatible() {
        assertTrue(ReminderTime.shouldDeliver(1_800_000_000_000L, null))
    }

    @Test fun invalidDeadlineDoesNotOverflow() {
        assertNull(ReminderTime.appointmentStart(Long.MAX_VALUE, 1))
        assertNull(ReminderTime.appointmentStart(1_800_000_000_000L, -1))
    }
}
