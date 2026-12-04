package br.com.psicoagenda.domain

import java.math.BigDecimal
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

    /** Inclui o início exato de cada intervalo que cabe, além da grade habitual de 30 min. */
    fun availableTimes(day: LocalDate, workStart: LocalTime, workEnd: LocalTime,
                       busy: List<Slot>, limit: Int = 10, durationMinutes: Int = 50): List<LocalTime> {
        require(limit >= 0) { "Limite inválido." }
        require(durationMinutes in 10..240) { "Duração inválida." }
        val firstMinute = workStart.hour * 60 + workStart.minute
        val lastMinute = workEnd.hour * 60 + workEnd.minute
        val span = lastMinute - firstMinute
        if (limit == 0 || span < durationMinutes) return emptyList()

        // Intervalos meio abertos: um atendimento pode começar no fim exato
        // do anterior. Contar os bloqueios cobre também sessões sobrepostas.
        val changes = IntArray(span + 1)
        for (slot in busy) {
            if (slot.date != day) continue
            val start = maxOf(slot.startMinutes, firstMinute)
            val end = minOf(slot.endMinutes, lastMinute)
            if (start < end) {
                changes[start - firstMinute]++
                changes[end - firstMinute]--
            }
        }

        val result = mutableListOf<LocalTime>()
        fun add(offset: Int) {
            val minute = firstMinute + offset
            result.add(LocalTime.of(minute / 60, minute % 60))
        }

        var occupied = 0
        var gapStart = -1
        for (offset in 0..span) {
            occupied += changes[offset]
            if (offset < span && occupied == 0) {
                if (gapStart < 0) gapStart = offset
            } else if (gapStart >= 0) {
                val lastStart = offset - durationMinutes
                if (gapStart <= lastStart) {
                    add(gapStart)
                    if (result.size == limit) return result
                    // O primeiro ponto da grade estritamente depois do início
                    // exato evita duplicatas quando o intervalo começa na grade.
                    val gridStart = (gapStart / 30 + 1) * 30
                    for (gridOffset in gridStart..lastStart step 30) {
                        add(gridOffset)
                        if (result.size == limit) return result
                    }
                }
                gapStart = -1
            }
        }
        return result
    }

    fun validateSlot(slot: Slot) {
        require(slot.endMinutes <= 24 * 60) { "A sessão não pode terminar depois da meia-noite." }
    }
}

object MoneyRules {
    private val wholePtBr = Regex("""[0-9]{1,3}(?:\.[0-9]{3})+""")
    private val dotAmount = Regex("""(?:[0-9]+(?:\.[0-9]{1,2})?|\.[0-9]{1,2})""")
    private val commaAmount = Regex("""(?:[0-9]+|[0-9]{1,3}(?:\.[0-9]{3})+)?,[0-9]{1,2}""")

    /** Ex.: 120,50 / 120.50 / 1.200,50 -> valor em centavos. */
    fun parseCents(input: String): Long {
        val trimmed = input.trim()
        val isExplicitlyReal = trimmed.startsWith("R$")
        val clean = trimmed.removePrefix("R$").trim()
        require(clean.isNotEmpty()) { "Informe um valor." }
        require(!clean.startsWith('-')) { "Valor não pode ser negativo." }
        require(clean.length <= 48) { "Valor acima do limite aceito." }
        val decimal = when {
            commaAmount.matches(clean) -> clean.replace(".", "").replace(',', '.')
            isExplicitlyReal && wholePtBr.matches(clean) -> clean.replace(".", "")
            dotAmount.matches(clean) -> clean
            else -> throw IllegalArgumentException("Valor inválido. Use até duas casas decimais.")
        }
        return try {
            decimal.toBigDecimal().movePointRight(2).longValueExact()
        } catch (e: ArithmeticException) {
            throw IllegalArgumentException("Valor acima do limite aceito.", e)
        }
    }

    fun formatCents(cents: Long): String =
        java.text.NumberFormat.getCurrencyInstance(java.util.Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))
}

