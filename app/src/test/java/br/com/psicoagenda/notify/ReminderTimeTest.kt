package br.com.psicoagenda.notify

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ReminderTimeTest {
    @Test fun `lembrete respeita hora local e fuso`() {
        assertEquals(Instant.parse("2026-11-18T12:30:00Z").toEpochMilli(),
            ReminderTime.alarmEpochMillis("2026-11-18T10:00", 30, ZoneId.of("America/Bahia")))
    }
    @Test fun `mudar fuso recalcula alarme`() {
        val bahia = ReminderTime.alarmEpochMillis("2026-11-18T10:00", 30, ZoneId.of("America/Bahia"))
        val utc = ReminderTime.alarmEpochMillis("2026-11-18T10:00", 30, ZoneId.of("UTC"))
        assertNotEquals(bahia, utc)
    }
}
