package br.com.psicoagenda.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class StressRulesTest {
    @Test fun malformedAmountsAreNotSilentlyChanged() {
        val malformed = listOf("1.2,34", "1..200,50", "1.20.000,50", "12 34", "1e3", "R$1R$2",
            "1e-2", "120,", "1,000.50", "340.00.20", "-10", "NaN", "1,234")
        for (input in malformed) {
            assertTrue("Valor malformado aceito: $input", runCatching { MoneyRules.parseCents(input) }.isFailure)
        }
    }

    @Test fun valuesBeyondSupportedCentsReturnValidationError() {
        assertEquals(Long.MAX_VALUE, MoneyRules.parseCents("92233720368547758,07"))
        assertTrue(runCatching { MoneyRules.parseCents("92233720368547758,08") }
            .exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun formattedBrCurrencyRoundTripsToExactCents() {
        val cases = listOf(0L, 1L, 100L, 250_150L, Long.MAX_VALUE) +
            List(500) { Random(it).nextLong(0, 999_999_999_999L) }
        for (original in cases) {
            assertEquals(original, MoneyRules.parseCents(MoneyRules.formatCents(original)))
        }
        assertEquals(120_050L, MoneyRules.parseCents("  R$ 1.200,50  "))
        assertEquals(12_050L, MoneyRules.parseCents("120.50"))
        assertEquals(50L, MoneyRules.parseCents(",50"))
        assertEquals(50L, MoneyRules.parseCents(".50"))
    }

    @Test fun suggestionsMatchIndependentMinuteModelAcrossGeneratedSchedules() {
        val random = Random(7293)
        val day = LocalDate.of(2028, 2, 29)
        repeat(256) {
            fun time(value: Int) = LocalTime.of(value / 60, value % 60)
            val start = random.nextInt(0, 1080)
            val end = random.nextInt(start + 1, 1440)
            val duration = random.nextInt(10, 241)
            val limit = random.nextInt(0, 14)
            val busy = List(random.nextInt(0, 20)) {
                val length = random.nextInt(10, 241)
                val date = day.plusDays(random.nextInt(-1, 2).toLong())
                Slot(date, time(random.nextInt(0, 1441 - length)), length)
            }
            fun occupied(minute: Int) = busy.any { b -> b.date == day &&
                minute in (b.time.hour * 60 + b.time.minute) until
                (b.time.hour * 60 + b.time.minute + b.durationMinutes) }
            val model = (start..end - duration)
                .filter { candidate -> (candidate - start) % 30 == 0 ||
                    (candidate > start && occupied(candidate - 1)) }
                .filter { candidate -> (candidate until candidate + duration).none(::occupied) }
                .take(limit).map(::time)
            assertEquals("agenda gerada $it", model,
                SchedulingRules.availableTimes(day, time(start), time(end), busy, limit, duration))
        }
    }

    @Test fun crossYearAndLeapMonthRangesIncludeTheirBoundaries() {
        val start = LocalDate.of(1996, 1, 1)
        repeat(35 * 12) {
            val month = YearMonth.from(start.plusMonths(it.toLong()))
            assertEquals(month.atDay(1) to month.atEndOfMonth(), FinancialRules.range(month.atDay(15), "MES"))
        }
        assertEquals(LocalDate.of(2027, 12, 27) to LocalDate.of(2028, 1, 2),
            FinancialRules.range(LocalDate.of(2028, 1, 1), "SEMANA"))
    }
}
