package br.com.psicoagenda

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.notify.BootReceiver
import br.com.psicoagenda.notify.ReminderScheduler
import br.com.psicoagenda.security.SecureVault
import java.time.LocalDateTime
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifica, no Android real do emulador, que a agenda de alarmes nao expoe
 * nomes e que o sistema consegue reprogramar alarmes com o SQLCipher bloqueado.
 * Usa apenas consulta ficticia em +2 dias; nao testa entrega exata de notificacao.
 */
@RunWith(AndroidJUnit4::class)
class ReminderBootPrivacyTest {
    @Test fun encryptedRemindersRearmWithVaultLocked() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("psicoagenda_reminder_schedule", Context.MODE_PRIVATE)
        assertTrue("Falha ao limpar plano ficticio", prefs.edit().clear().commit())
        val start = LocalDateTime.now().plusDays(2).withHour(12).withMinute(0).withSecond(0)
        val id = UUID.randomUUID().toString()
        val privateName = "PACIENTE_FICTICIO_PRIVADO_7Z"
        val appointment = AppointmentEntity(
            id = id, patientId = privateName,
            date = start.toLocalDate().toString(),
            time = start.toLocalTime().toString(),
            status = "AGENDADO"
        )
        try {
            ReminderScheduler.schedule(context, listOf(appointment))
            val encoded = prefs.getString("entries_sealed_v1", null)
            assertNotNull("Plano cifrado nao foi criado", encoded)
            assertFalse("Nao pode gravar plano em texto claro", prefs.contains("entries"))
            assertFalse("ID em texto claro", encoded!!.contains(id))
            assertFalse("Nome de paciente em texto claro", encoded.contains(privateName))
            assertFalse("Data em texto claro", encoded.contains(appointment.date))

            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val decoded = SecureVault.openBootReminderPlan(packed)
            try {
                val text = decoded.toString(Charsets.UTF_8)
                assertTrue("Plano nao contem agendamento", text.contains(appointment.date))
                assertFalse("Plano nao deve ter nomes", text.contains(privateName))
            } finally { decoded.fill(0) }

            // A sessao clinica fica bloqueada: o plano deve continuar acessivel ao BootReceiver.
            AppDatabase.lockAndClose()
            assertFalse(SecureVault.isOpen())
            assertEquals("Alarme nao rearmado pelo Android apos bloqueio",
                1, ReminderScheduler.rescheduleAfterBoot(context))
            // Exercita os dois caminhos do Receiver; um reinicio fisico ainda
            // sera verificado futuramente nos aparelhos reais.
            BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
            BootReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
            assertFalse("BootReceiver abriu cofre clinico", SecureVault.isOpen())

            // Um plano adulterado nao pode ser interpretado nem abrir o banco.
            packed[packed.lastIndex] = (packed.last().toInt() xor 1).toByte()
            assertTrue(prefs.edit().putString("entries_sealed_v1",
                Base64.encodeToString(packed, Base64.NO_WRAP)).commit())
            assertEquals("Plano adulterado nao foi recusado", 0,
                ReminderScheduler.rescheduleAfterBoot(context))
            assertFalse(SecureVault.isOpen())
        } finally {
            prefs.edit().clear().commit()
        }
    }
}
