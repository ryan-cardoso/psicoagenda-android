package br.com.psicoagenda

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.psicoagenda.notify.ReminderScheduler
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Inspeciona o objeto real da notificacao Android, sem precisar exibir dados de pacientes. */
@RunWith(AndroidJUnit4::class)
class NotificationPrivacyTest {
    @Test fun notificationContainsNoPatientIdentifiersAndIsSecretOnLockscreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notification = ReminderScheduler.buildPrivateNotification(context)
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertEquals("PsicoAgenda", title)
        assertEquals("Você tem um compromisso agendado em breve.", body)
        assertEquals("Notificacao nao pode aparecer na tela bloqueada",
            Notification.VISIBILITY_SECRET, notification.visibility)
        for (forbidden in listOf("PACIENTE_FICTICIO_PRIVADO_7Z", "prontuário", "R$",
                "2026-11-18", "telefone", "paciente teste")) {
            assertFalse("Aviso nao deve conter dados clinicos",
                (title + " " + body).contains(forbidden, ignoreCase = true))
        }
    }
}
