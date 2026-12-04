package br.com.psicoagenda.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import br.com.psicoagenda.R
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.security.SecureVault
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId

/** Avisos discretos: sem nomes nas notificações E sem horários em texto claro nas preferências. */
object ReminderScheduler {
    private const val PREFS = "psicoagenda_reminder_schedule"
    private const val CHANNEL = "consultas_discretas"
    private const val FIELD_ENCRYPTED = "entries_sealed_v1"
    private const val MAX_ENTRIES = 80
    internal const val EXTRA_APPOINTMENT_START = "appointment_start_epoch"

    private fun planned(context: Context, appointments: List<AppointmentEntity>): List<PlannedReminder> {
        val minutes = context.getSharedPreferences("psicoagenda_local_preferences", Context.MODE_PRIVATE)
            .getInt("reminder_minutes", 30).coerceIn(5, 180)
        return ReminderPlan.plan(appointments.map {
            ReminderSlot(it.id, it.date, it.time, it.status)
        }, minutes, System.currentTimeMillis(), ZoneId.systemDefault(), MAX_ENTRIES)
    }

    private fun persistForBoot(context: Context, items: List<PlannedReminder>) {
        val entries = JSONArray()
        items.forEach { e ->
            entries.put(JSONObject().put("at", e.at).put("code", e.code)
                .put("slot", e.slot).put("lead", e.lead))
        }
        // Plano sem nomes, cifrado pelo Keystore: o Android pode rearmar alarmes após reinício.
        val plain = entries.toString().toByteArray(Charsets.UTF_8)
        val sealed = try { SecureVault.sealBootReminderPlan(plain) } finally { plain.fill(0) }
        val stored = Base64.encodeToString(sealed, Base64.NO_WRAP)
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(FIELD_ENCRYPTED, stored)
            .remove("entries") // remove plano antigo em texto claro, se existir
            .commit()) { "Falha ao gravar lembretes cifrados." }
    }

    private fun readForBoot(context: Context): JSONArray {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encrypted = preferences.getString(FIELD_ENCRYPTED, null)
        if (encrypted != null) {
            val packed = Base64.decode(encrypted, Base64.NO_WRAP)
            val unpacked = SecureVault.openBootReminderPlan(packed)
            return try { JSONArray(String(unpacked, Charsets.UTF_8)) }
            finally { unpacked.fill(0) }
        }
        // Migração de instalações anteriores; recriptografa na primeira leitura possível.
        val legacy = preferences.getString("entries", null) ?: return JSONArray()
        val array = JSONArray(legacy)
        require(array.length() <= MAX_ENTRIES) { "Agenda antiga de avisos inválida." }
        val items = (0 until array.length()).mapNotNull { i ->
            val e = array.optJSONObject(i) ?: return@mapNotNull null
            val slot = e.optString("slot")
            if (slot.isBlank()) return@mapNotNull null
            PlannedReminder(e.optInt("code"), e.optLong("at"), slot, e.optInt("lead", 30))
        }
        persistForBoot(context, items)
        val migrated = JSONArray()
        items.forEach { e -> migrated.put(JSONObject().put("code", e.code).put("at", e.at)
            .put("slot", e.slot).put("lead", e.lead)) }
        return migrated
    }

    fun schedule(context: Context, appointments: List<AppointmentEntity>) {
        val items = planned(context, appointments)
        // Só altera alarmes existentes depois que o novo plano estiver salvo em segurança.
        persistForBoot(context, items)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = JSONArray(preferences.getString("scheduled", "[]") ?: "[]")
        for (i in 0 until previous.length()) manager.cancel(pending(context, previous.optInt(i)))
        val saved = JSONArray()
        for (e in items) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.at,
                pending(context, e.code, ReminderTime.appointmentStart(e.at, e.lead)))
            saved.put(e.code)
        }
        preferences.edit().putString("scheduled", saved.toString()).apply()
    }

    /**
     * Reativa alarmes do plano CIFRADO, sem abrir o banco clínico.
     * O retorno informa quantos alarmes futuros foram realmente enviados ao AlarmManager.
     * Se o Keystore não puder abrir o plano, retorna zero sem liberar o cofre.
     */
    fun rescheduleAfterBoot(context: Context): Int {
        return try {
            val entries = readForBoot(context)
            val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = System.currentTimeMillis()
            val used = HashSet<Int>()
            var scheduledCount = 0
            for (i in 0 until minOf(entries.length(), MAX_ENTRIES)) {
                val e = entries.optJSONObject(i) ?: continue
                val code = e.optInt("code")
                if (!used.add(code)) continue
                manager.cancel(pending(context, code))
                val lead = e.optInt("lead", 30)
                val at = ReminderTime.futureBootAlarm(
                    e.optString("slot").takeIf { e.has("slot") }, lead,
                    e.optLong("at"), now, ZoneId.systemDefault()
                ) ?: continue
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at,
                    pending(context, code, ReminderTime.appointmentStart(at, lead)))
                scheduledCount++
            }
            scheduledCount
        } catch (_: Exception) {
            // Falha fechada: nunca expor dados ou abrir o SQLCipher no boot.
            // O plano será recalculado ao abrir o aplicativo e desbloquear o cofre.
            0
        }
    }

    /** Mantida para compatibilidade com chamadores anteriores; schedule já persiste o plano. */
    fun saveScheduleForBoot(context: Context, appointments: List<AppointmentEntity>) {
        persistForBoot(context, planned(context, appointments))
    }

    private fun pending(context: Context, code: Int, appointmentStart: Long? = null): PendingIntent =
        PendingIntent.getBroadcast(context, code, Intent(context, ReminderReceiver::class.java).apply {
            putExtra("id", code)
            if (appointmentStart != null) putExtra(EXTRA_APPOINTMENT_START, appointmentStart)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun sendNotification(context: Context, id: Int) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Lembretes de compromissos",
            NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Lembretes discretos sem identificação de pacientes"
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
        NotificationManagerCompat.from(context).notify(id, buildPrivateNotification(context))
    }

    /** Sem nomes, IDs, datas, valores ou informações clínicas no aviso do Android. */
    internal fun buildPrivateNotification(context: Context): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("PsicoAgenda")
            .setContentText("Você tem um compromisso agendado em breve.")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .build()
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = ReminderScheduler.EXTRA_APPOINTMENT_START
        val start = if (intent.hasExtra(key)) intent.getLongExtra(key, 0L) else null
        if (ReminderTime.shouldDeliver(System.currentTimeMillis(), start)) {
            ReminderScheduler.sendNotification(context, intent.getIntExtra("id", 0))
        }
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_TIME_CHANGED) ReminderScheduler.rescheduleAfterBoot(context)
    }
}
