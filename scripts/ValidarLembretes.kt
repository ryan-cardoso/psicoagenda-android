import br.com.psicoagenda.notify.ReminderTime
import java.time.ZoneId
import java.time.Instant

fun main() {
    var count = 0
    fun checkCase(name: String, body: () -> Boolean) {
        check(body()) { "Falhou: $name" }; count++; println("OK lembrete $count: $name")
    }
    val bahia = ZoneId.of("America/Bahia")
    val utc = ZoneId.of("UTC")
    val slot = "2026-11-18T10:00"
    checkCase("30 min antes") {
        ReminderTime.alarmEpochMillis(slot, 30, bahia) ==
            Instant.parse("2026-11-18T12:30:00Z").toEpochMilli()
    }
    checkCase("sem antecedencia") {
        ReminderTime.alarmEpochMillis(slot, 0, utc) ==
            Instant.parse("2026-11-18T10:00:00Z").toEpochMilli()
    }
    checkCase("fuso altera instante") {
        ReminderTime.alarmEpochMillis(slot, 30, bahia) !=
            ReminderTime.alarmEpochMillis(slot, 30, utc)
    }
    checkCase("uma mudanca de fuso preserva a hora local 10h") {
        val altered = ReminderTime.alarmEpochMillis(slot, 30, utc)
        altered == Instant.parse("2026-11-18T09:30:00Z").toEpochMilli()
    }
    checkCase("minutos invalidos rejeitados") {
        runCatching { ReminderTime.alarmEpochMillis(slot, -1, bahia) }.isFailure &&
            runCatching { ReminderTime.alarmEpochMillis(slot, 1441, bahia) }.isFailure
    }
    checkCase("timestamp malformado rejeitado") {
        runCatching { ReminderTime.alarmEpochMillis("foo", 30, bahia) }.isFailure
    }
    println("PASSOU: $count cenários locais de horário de lembretes")
}
