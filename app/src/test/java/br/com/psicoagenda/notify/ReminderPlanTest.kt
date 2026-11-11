package br.com.psicoagenda.notify

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReminderPlanTest {
    private val zone = ZoneId.of("America/Bahia")
    private val now = LocalDateTime.parse("2026-11-11T08:00").atZone(zone).toInstant().toEpochMilli()
    @Test fun collisionsProduceIndependentPendingIntents() {
        val result = ReminderPlan.plan(listOf(
            ReminderSlot("Aa", "2026-11-12", "11:00", "AGENDADO"),
            ReminderSlot("BB", "2026-11-12", "12:00", "AGENDADO")
        ), 30, now, zone)
        assertEquals(2, result.size)
        assertNotEquals(result[0].code, result[1].code)
    }
    @Test fun oldOrCancelledAppointmentsAreIgnored() {
        val result = ReminderPlan.plan(listOf(
            ReminderSlot("old", "2026-11-10", "09:00", "AGENDADO"),
            ReminderSlot("cancel", "2026-11-12", "10:00", "CANCELADO")
        ), 30, now, zone)
        assertEquals(emptyList<PlannedReminder>(), result)
    }
}
