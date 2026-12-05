package br.com.psicoagenda.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class FinancialCharge(val date: LocalDate, val feeCents: Long, val paidCents: Long,
    val status: String, val chargeNoShow: Boolean = false)
data class FinancialReceipt(val date: LocalDate, val cents: Long)
data class FinancialSummary(val receivedCents: Long, val expectedCents: Long, val dueCents: Long)

internal data class ClosingCharge(
    val id: String, val date: LocalDate, val feeCents: Long, val status: String, val chargeNoShow: Boolean
)
internal data class ClosingReceipt(val appointmentId: String, val date: LocalDate, val cents: Long)

/** Monetary input is non-negative; cap totals before addition rather than wrapping. */
internal inline fun <T> Iterable<T>.sumMoney(amount: (T) -> Long): Long {
    var total = 0L
    for (row in this) {
        val next = amount(row).coerceAtLeast(0L)
        if (next > Long.MAX_VALUE - total) return Long.MAX_VALUE
        total += next
    }
    return total
}

object FinancialRules {
    internal fun closing(month: YearMonth, charges: List<ClosingCharge>,
                         receipts: List<ClosingReceipt>): FinancialSummary {
        val range = month.atDay(1) to month.atEndOfMonth()
        val paidAtClose = receipts.filter { it.date <= range.second }
            .groupBy { it.appointmentId }.mapValues { (_, rows) -> rows.sumMoney { it.cents } }
        return summarize(range, charges.map {
            FinancialCharge(it.date, it.feeCents, paidAtClose[it.id] ?: 0L, it.status, it.chargeNoShow)
        }, receipts.map { FinancialReceipt(it.date, it.cents) })
    }

    fun range(date: LocalDate, period: String): Pair<LocalDate, LocalDate> = when (period) {
        "DIA" -> date to date
        "SEMANA" -> date.with(DayOfWeek.MONDAY).let { it to it.plusDays(6) }
        "MES" -> YearMonth.from(date).let { it.atDay(1) to it.atEndOfMonth() }
        "ANO" -> LocalDate.of(date.year, 1, 1) to LocalDate.of(date.year, 12, 31)
        else -> error("Período inválido")
    }

    /** Preserve the chosen day when a shorter month temporarily clips it. */
    fun move(date: LocalDate, period: String, step: Long, preferredDay: Int = date.dayOfMonth): LocalDate = when (period) {
        "DIA" -> date.plusDays(step)
        "SEMANA" -> date.plusWeeks(step)
        "MES" -> YearMonth.from(date).plusMonths(step).let { it.atDay(preferredDay.coerceIn(1, it.lengthOfMonth())) }
        "ANO" -> YearMonth.from(date).plusYears(step).let { it.atDay(preferredDay.coerceIn(1, it.lengthOfMonth())) }
        else -> error("Período inválido")
    }

    fun summarize(range: Pair<LocalDate, LocalDate>, charges: List<FinancialCharge>,
        receipts: List<FinancialReceipt>): FinancialSummary {
        fun contains(date: LocalDate) = date >= range.first && date <= range.second
        val relevant = charges.filter { contains(it.date) }
        fun due(c: FinancialCharge) = c.status == "REALIZADO" || (c.status == "FALTOU" && c.chargeNoShow)
        fun balance(c: FinancialCharge) = (c.feeCents.coerceAtLeast(0L) - c.paidCents.coerceAtLeast(0L)).coerceAtLeast(0L)
        return FinancialSummary(
            receipts.filter { contains(it.date) }.sumMoney { it.cents },
            relevant.filter { due(it) || it.status in setOf("AGENDADO", "CONFIRMADO", "PENDENTE") }.sumMoney { balance(it) },
            relevant.filter { due(it) }.sumMoney { balance(it) }
        )
    }
}
