package br.com.psicoagenda.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class SeriesOccurrence(
    val id: String, val date: LocalDate, val series: String?, val status: String
)

/** Regras compartilhadas entre a edição e as ações do detalhe da sessão. */
internal object AppointmentPolicy {
    private val activeSeries = setOf("AGENDADO", "CONFIRMADO", "PENDENTE")

    fun canChangeStatus(status: String): Boolean =
        status != "REMARCADO" && status != "AGUARDANDO_REMARCACAO"

    fun canRegisterPayment(status: String): Boolean =
        status != "CANCELADO" && status != "REMARCADO"

    fun editDates(
        anchor: SeriesOccurrence, candidates: List<SeriesOccurrence>,
        newDate: LocalDate, futureSeries: Boolean
    ): Map<String, LocalDate> {
        if (!futureSeries || anchor.series == null) return mapOf(anchor.id to newDate)
        val upcoming = candidates.filter { it.id != anchor.id && it.series == anchor.series &&
            it.date >= anchor.date && it.status in activeSeries }
        return (listOf(anchor) + upcoming).associate { occurrence ->
            occurrence.id to newDate.plusDays(ChronoUnit.DAYS.between(anchor.date, occurrence.date))
        }
    }
    /** A pendência liberou o horário antigo; pode retomá-lo após nova checagem. */
    fun canRescheduleTo(status: String, original: Slot, target: Slot): Boolean =
        original.date != target.date || original.time != target.time ||
            status == "AGUARDANDO_REMARCACAO"
}
