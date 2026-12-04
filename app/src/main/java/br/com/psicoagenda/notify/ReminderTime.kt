package br.com.psicoagenda.notify

import java.time.LocalDateTime
import java.time.ZoneId

/** Calcula o instante do aviso a partir da hora LOCAL do compromisso.
 * Necessário recalcular depois de mudança de fuso horário. */
object ReminderTime {
    fun alarmEpochMillis(localDateTime: String, leadMinutes: Int, zone: ZoneId): Long {
        require(leadMinutes in 0..1440) { "Antecedência de lembrete inválida." }
        val instant = LocalDateTime.parse(localDateTime).atZone(zone).toInstant()
        return instant.toEpochMilli() - leadMinutes * 60_000L
    }
    internal fun futureBootAlarm(slot: String?, lead: Int, storedEpochMillis: Long,
                                 now: Long, zone: ZoneId): Long? {
        val at = if (slot == null) storedEpochMillis else try {
            alarmEpochMillis(slot, lead, zone)
        } catch (_: java.time.DateTimeException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return at.takeIf { it > now }
    }
}
