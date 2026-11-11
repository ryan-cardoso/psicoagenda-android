import br.com.psicoagenda.domain.MoneyRules
import br.com.psicoagenda.domain.SchedulingRules
import br.com.psicoagenda.domain.Slot
import java.time.LocalDate
import java.time.LocalTime

fun main() {
    val day = LocalDate.of(2026, 11, 18)
    check(SchedulingRules.weeklyDates(day, 15).size == 16)
    check(SchedulingRules.weeklyDates(day, 5).last() == day.plusWeeks(5))
    check(SchedulingRules.overlaps(Slot(day, LocalTime.of(9, 0), 50), Slot(day, LocalTime.of(9, 30), 50)))
    check(!SchedulingRules.overlaps(Slot(day, LocalTime.of(9, 0), 50), Slot(day, LocalTime.of(9, 50), 50)))
    check(!SchedulingRules.overlaps(Slot(day, LocalTime.of(9, 0), 50), Slot(day.plusDays(1), LocalTime.of(9, 0), 50)))
    check(MoneyRules.parseCents("120,50") == 12050L)
    check(MoneyRules.parseCents("1.200,50") == 120050L)
    check(MoneyRules.parseCents("120.50") == 12050L)
    check(runCatching { MoneyRules.parseCents("-10") }.isFailure)
    check(runCatching { SchedulingRules.validateSlot(Slot(day, LocalTime.of(23, 50), 50)) }.isFailure)
    println("OK: 10 verificacoes das regras de agenda e valores passaram.")
}
