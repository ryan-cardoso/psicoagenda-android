package br.com.psicoagenda.notify

import java.time.ZoneId

/** Regras puras de lembretes: ordem cronológica, limite e codigos sem colisão. */
data class ReminderSlot(val id: String, val date: String, val time: String, val status: String)
data class PlannedReminder(val code: Int, val at: Long, val slot: String, val lead: Int)

object ReminderPlan {
    private val ACTIVE = setOf("AGENDADO", "CONFIRMADO", "PENDENTE")
    private const val HORIZON_MS = 60L * 24 * 60 * 60 * 1000

    fun plan(slots: List<ReminderSlot>, lead: Int, now: Long, zone: ZoneId,
             maxEntries: Int = 80): List<PlannedReminder> {
        require(lead in 5..180) { "Antecedência inválida." }
        require(maxEntries in 1..300) { "Limite de alarmes inválido." }
        val ordered = slots.asSequence().filter { it.status in ACTIVE && it.id.isNotBlank() }
            .mapNotNull { ap ->
                val at = runCatching { ReminderTime.alarmEpochMillis("${ap.date}T${ap.time}", lead, zone) }
                    .getOrNull() ?: return@mapNotNull null
                if (at > now && at < now + HORIZON_MS) Triple(ap.id, at, "${ap.date}T${ap.time}")
                else null
            }.sortedWith(compareBy<Triple<String, Long, String>> { it.second }.thenBy { it.first })
            .take(maxEntries).toList()
        val usedCodes = HashSet<Int>()
        return ordered.map { (id, at, slot) ->
            var code = id.hashCode()
            // Um hashCode de String pode colidir; PendingIntent não pode sobrescrever outro.
            while (!usedCodes.add(code)) code++
            PlannedReminder(code, at, slot, lead)
        }
    }
}
