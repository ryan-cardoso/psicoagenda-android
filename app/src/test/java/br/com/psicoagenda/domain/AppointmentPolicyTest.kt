package br.com.psicoagenda.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AppointmentPolicyTest {
    private val original = LocalDate.of(2026, 12, 3)
    private val newDate = LocalDate.of(2026, 12, 7)
    private val anchor = SeriesOccurrence("base", original, "quinzenal", "AGUARDANDO_REMARCACAO")
    private val future = SeriesOccurrence("próxima", original.plusDays(14), anchor.series, "CONFIRMADO")

    @Test fun selectedPendingAppointmentIsNotLostWhenEditingSeries() {
        val another = future.copy(id = "outra", date = original.plusDays(28))
        assertEquals(newDate, AppointmentPolicy.editDates(anchor, listOf(anchor, future, another), newDate, true)[anchor.id])
    }

    @Test fun pendingLastSessionStillSavesChanges() {
        assertEquals(mapOf(anchor.id to newDate), AppointmentPolicy.editDates(anchor, listOf(anchor), newDate, true))
    }

    @Test fun soleUpcomingOccurrenceKeepsBiweeklyDistance() {
        assertEquals(LocalDate.of(2026, 12, 21),
            AppointmentPolicy.editDates(anchor, listOf(anchor, future), newDate, true)[future.id])
    }

    @Test fun keepsPastCompletedCancelledAndOtherSeriesUnchanged() {
        val activeAnchor = anchor.copy(status = "AGENDADO")
        val unrelated = listOf(
            future.copy(id = "passada", date = original.minusDays(1)),
            future.copy(id = "concluída", status = "REALIZADO"),
            future.copy(id = "cancelada", status = "CANCELADO"),
            future.copy(id = "remarcada", status = "REMARCADO"),
            future.copy(id = "pendência independente", status = "AGUARDANDO_REMARCACAO"),
            future.copy(id = "outra série", series = "semanal")
        )
        assertEquals(mapOf(anchor.id to newDate, future.id to newDate.plusDays(14)),
            AppointmentPolicy.editDates(activeAnchor, unrelated + listOf(activeAnchor, future), newDate, true))
    }

    @Test fun individualEditDoesNotTouchOtherOccurrences() {
        assertEquals(mapOf(anchor.id to newDate),
            AppointmentPolicy.editDates(anchor, listOf(anchor, future), newDate, false))
    }

    @Test fun rescheduleHistoryDoesNotOfferPayment() {
        assertFalse(AppointmentPolicy.canRegisterPayment("REMARCADO"))
        assertFalse(AppointmentPolicy.canRegisterPayment("CANCELADO"))
        assertTrue(AppointmentPolicy.canRegisterPayment("REALIZADO"))
    }

    @Test fun reschedulingStatusesCannotBeChangedFromGenericSelector() {
        assertFalse(AppointmentPolicy.canChangeStatus("REMARCADO"))
        assertFalse(AppointmentPolicy.canChangeStatus("AGUARDANDO_REMARCACAO"))
        assertTrue(AppointmentPolicy.canChangeStatus("CANCELADO"))
        assertTrue(AppointmentPolicy.canChangeStatus("CONFIRMADO"))
    }
}
