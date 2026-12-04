package br.com.psicoagenda.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class ScheduleGapTest {
    private val day = LocalDate.of(2026, 12, 11)
    private fun hour(value: String) = LocalTime.parse(value)
    private fun slot(value: String, length: Int, date: LocalDate = day) =
        Slot(date, hour(value), length)

    @Test fun findsTheOnlyExactGapOnAnOccupiedMorning() {
        assertEquals(listOf(hour("09:50")),
            SchedulingRules.availableTimes(day, hour("08:00"), hour("12:00"),
                listOf(slot("08:00", 110), slot("10:30", 90)), durationMinutes = 40))
    }

    @Test fun preservesRegularOptionsAndKeepsTheEarliestOffGridTime() {
        val busy = listOf(slot("08:00", 20))
        assertEquals(listOf(hour("08:20"), hour("08:30"), hour("09:00")),
            SchedulingRules.availableTimes(day, hour("08:00"), hour("11:00"), busy,
                limit = 3, durationMinutes = 30))
    }

    @Test fun nestedAndAdjacentBlocksLeaveOnlyTheFirstActuallyFreeMinute() {
        val busy = listOf(slot("08:30", 65), slot("08:05", 30), slot("09:35", 20),
            slot("10:25", 45), slot("09:55", 30, day.plusDays(1)))
        assertEquals(listOf(hour("09:55")),
            SchedulingRules.availableTimes(day, hour("08:00"), hour("11:00"), busy, durationMinutes = 30))
    }

    @Test fun clippedBusyPeriodDoesNotSuggestOutsideWorkingHoursOrDuplicateTheGrid() {
        val busy = listOf(slot("06:45", 105), slot("09:00", 50))
        assertEquals(listOf(hour("08:30"), hour("09:50")),
            SchedulingRules.availableTimes(day, hour("08:00"), hour("10:21"), busy, durationMinutes = 30))
    }

    @Test fun emptyAgendaKeepsTheOriginalGridAndLimit() {
        assertEquals(listOf(hour("08:15"), hour("08:45"), hour("09:15")),
            SchedulingRules.availableTimes(day, hour("08:15"), hour("12:00"), emptyList(),
                limit = 3, durationMinutes = 50))
        assertTrue(SchedulingRules.availableTimes(day, hour("08:15"), hour("12:00"),
            listOf(slot("08:15", 40)), limit = 0).isEmpty())
    }
}
