package br.com.psicoagenda.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime

/** Regras puras: podem ser testadas sem Android. */
data class Slot(
    val date: LocalDate,
    val time: LocalTime,
    val durationMinutes: Int
) {
    init { require(durationMinutes in 10..240) { "Duração deve ter de 10 a 240 minutos." } }
    val endMinutes: Int get() = time.hour * 60 + time.minute + durationMinutes
    val startMinutes: Int get() = time.hour * 60 + time.minute
}

object SchedulingRules {
    fun overlaps(first: Slot, second: Slot): Boolean =
        first.date == second.date &&
            first.startMinutes < second.endMinutes &&
            second.startMinutes < first.endMinutes

    /** 5 significa cinco próximas sessões, além da primeira. */
    fun weeklyDates(first: LocalDate, additionalSessions: Int, intervalWeeks: Int = 1): List<LocalDate> {
        require(additionalSessions in listOf(0, 5, 10, 15))
        require(intervalWeeks in listOf(1, 2)) { "Recorrência deve ser semanal ou quinzenal." }
        return (0..additionalSessions).map { first.plusWeeks(it.toLong() * intervalWeeks) }
    }

    fun withinWorkingHours(slot: Slot, start: LocalTime, end: LocalTime): Boolean =
        slot.startMinutes >= start.hour * 60 + start.minute &&
            slot.endMinutes <= end.hour * 60 + end.minute

    /** Retorna até o limite de alternativas sem sobreposição ou intervalo bloqueado. */
    fun availableTimes(day: LocalDate, workStart: LocalTime, workEnd: LocalTime,
                       busy: List<Slot>, limit: Int = 10, durationMinutes: Int = 50): List<LocalTime> {
        val result = mutableListOf<LocalTime>()
        require(limit >= 0) { "Limite inválido." }
        require(durationMinutes in 10..240) { "Duração inválida." }
        var minute = workStart.hour * 60 + workStart.minute
        val endMinute = workEnd.hour * 60 + workEnd.minute
        while (minute + durationMinutes <= endMinute && result.size < limit) {
            val start = LocalTime.of(minute / 60, minute % 60)
            val candidate = Slot(day, start, durationMinutes)
            if (busy.none { overlaps(candidate, it) }) result.add(start)
            minute += 30
        }
        return result
    }

    fun validateSlot(slot: Slot) {
        require(slot.endMinutes <= 24 * 60) { "A sessão não pode terminar depois da meia-noite." }
    }
}

object MoneyRules {
    /** Ex.: 120,50 / 120.50 / 1.200,50 -> valor em centavos. */
    fun parseCents(input: String): Long {
        val clean = input.trim().replace("R$", "").replace(" ", "")
        require(clean.isNotEmpty()) { "Informe um valor." }
        val decimal = if (clean.contains(',')) clean.replace(".", "").replace(',', '.') else clean
        val amount = decimal.toBigDecimalOrNull() ?: throw IllegalArgumentException("Valor inválido.")
        require(amount >= BigDecimal.ZERO) { "Valor não pode ser negativo." }
        require(amount.scale() <= 2) { "Use no máximo duas casas decimais." }
        return amount.multiply(BigDecimal(100)).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    }

    fun formatCents(cents: Long): String =
        java.text.NumberFormat.getCurrencyInstance(java.util.Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))
}

