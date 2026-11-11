package br.com.psicoagenda.notify

import java.time.LocalDateTime
import java.time.ZoneId

fun main() {
    var total = 0
    fun checkCase(name: String, yes: Boolean) { check(yes) { name }; total++ }
    val zone = ZoneId.of("America/Bahia")
    val now = LocalDateTime.parse("2026-11-11T08:00").atZone(zone).toInstant().toEpochMilli()
    fun entry(id: String, date: String, time: String, status: String = "AGENDADO") = ReminderSlot(id, date, time, status)
    val plan = ReminderPlan.plan(listOf(
        entry("B", "2026-11-12", "13:00"),
        entry("A", "2026-11-11", "15:00"),
        entry("C", "2026-11-12", "12:00", "CANCELADO")
    ), 30, now, zone)
    checkCase("ordem cronológica", plan.map { it.slot } == listOf("2026-11-11T15:00", "2026-11-12T13:00"))
    checkCase("cancelados excluídos", plan.size == 2)
    checkCase("deslocamento de 30 minutos", plan[0].at == LocalDateTime.parse("2026-11-11T14:30").atZone(zone).toInstant().toEpochMilli())
    checkCase("IDs geram códigos distintos", plan.map { it.code }.distinct().size == 2)
    val collision = ReminderPlan.plan(listOf(entry("Aa", "2026-11-12", "11:00"), entry("BB", "2026-11-12", "12:00")),30, now, zone)
    checkCase("colisão real String.hashCode", "Aa".hashCode() == "BB".hashCode())
    checkCase("colisões não sobrescrevem alarmes", collision.map { it.code }.distinct().size == 2)
    val past = ReminderPlan.plan(listOf(entry("P", "2026-11-11", "07:00"), entry("F", "2027-05-10", "10:00")),30,now,zone)
    checkCase("exclui passado e além do horizonte", past.isEmpty())
    val many = (0..95).map { entry("id-$it", "2026-11-12", "%02d:00".format(it % 24)) }
    checkCase("limita 80 alarmes", ReminderPlan.plan(many,30,now,zone).size == 80)
    checkCase("antecedência mínima rejeitada", runCatching { ReminderPlan.plan(emptyList(), 0, now, zone) }.isFailure)
    checkCase("limite excessivo rejeitado", runCatching { ReminderPlan.plan(emptyList(), 30, now, zone, 301) }.isFailure)
    checkCase("planos reproduzíveis", collision == ReminderPlan.plan(listOf(entry("Aa", "2026-11-12", "11:00"), entry("BB", "2026-11-12", "12:00")),30,now,zone))
    checkCase("status pendente elegível", ReminderPlan.plan(listOf(entry("P", "2026-11-12", "09:00", "PENDENTE")),30,now,zone).size == 1)
    println("OK: $total verificações do plano de lembretes")
}
