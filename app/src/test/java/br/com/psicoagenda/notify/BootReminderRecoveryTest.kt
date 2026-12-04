package br.com.psicoagenda.notify
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BootReminderRecoveryTest {
    private val utc = ZoneId.of("UTC")
    private val bahia = ZoneId.of("America/Bahia")
    private val now = 1796227200000L // 2026-12-02 16:00 UTC

    @Test fun invalidTimeBetweenTwoFutureEntriesDoesNotBreakRecovery() {
        val entries = listOf("2026-12-04T08:00", "2026-12-04T25:00", "2026-12-04T10:00")
        assertEquals(
            listOf(1796369400000L, 1796376600000L),
            entries.mapNotNull { ReminderTime.futureBootAlarm(it, 30, 0L, now, utc) }
        )
    }

    @Test fun malformedLocalTimeIsNotRestoredFromStaleLegacyTimestamp() {
        assertNull(ReminderTime.futureBootAlarm("", 30, now + 1000L, now, utc))
    }

    @Test fun badLeadDoesNotAbortOtherEntries() {
        assertNull(ReminderTime.futureBootAlarm("2026-12-04T08:00", -1, 0L, now, utc))
    }

    @Test fun validLocalTimeStillFollowsTheCurrentZone() {
        assertEquals(
            1796380200000L, ReminderTime.futureBootAlarm("2026-12-04T08:00", 30, 0L, now, bahia)
        )
    }

    @Test fun legacyWithoutLocalTimeKeepsFutureEpochOnly() {
        assertEquals(now + 1000L, ReminderTime.futureBootAlarm(null, 30, now + 1000L, now, utc))
        assertNull(ReminderTime.futureBootAlarm(null, 30, now, now, utc))
    }
}
