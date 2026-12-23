package br.com.psicoagenda.notify

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Espelho do NotificationPrivacyTest para o lembrete wa.me: a mensagem deve
 * conter somente data, horário e pedido de confirmação; o telefone precisa
 * de validação segura e a API nunca pode receber entidades clínicas.
 */
class WhatsAppReminderTest {
    private val date = LocalDate.of(2026, 11, 18)
    private val time = LocalTime.of(14, 30)

    @Test fun `mensagem contem apenas data horario e confirmacao`() {
        val message = WhatsAppReminder.message(date, time)
        assertTrue(message.contains("18/11/2026"))
        assertTrue(message.contains("14:30"))
        assertTrue(message.contains("confirmar", ignoreCase = true))
    }

    @Test fun `mensagem nunca traz nomes termos clinicos ou valores`() {
        val message = WhatsAppReminder.message(date, time)
        for (forbidden in listOf("PACIENTE_FICTICIO_PRIVADO_7Z", "prontuário", "diagnóstico", "CID",
                "evolução", "psicoterapia", "paciente", "sessão", "clín", "R$", "anamnese")) {
            assertFalse("Lembrete não pode conter '$forbidden'",
                message.contains(forbidden, ignoreCase = true))
        }
    }

    @Test fun `link usa wa-me com apenas digitos e texto codificado`() {
        val url = WhatsAppReminder.link(date, time, "(11) 98765-4321")
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://wa.me/5511987654321?text="))
        assertTrue(url.contains("18%2F11%2F2026"))
        assertTrue(url.contains("14%3A30"))
        assertFalse("URL não pode conter espaços", url.contains(" "))
        assertFalse("URL não pode conter quebras de linha", url.contains("\n") || url.contains("\r"))
    }

    @Test fun `telefone invalido nao gera link`() {
        listOf("", "   ", "abc", "123456789", "01198765432", "(011) 98765-4321", "550", "55")
            .forEach { invalid ->
                assertNull("Telefone inválido deveria ser recusado: '$invalid'",
                    WhatsAppReminder.link(date, time, invalid))
            }
    }

    @Test fun `normalizacao aceita formatos brasileiros comuns`() {
        assertEquals("5511987654321", WhatsAppReminder.normalize("11987654321"))
        assertEquals("5511987654321", WhatsAppReminder.normalize("(11) 98765-4321"))
        assertEquals("5511987654321", WhatsAppReminder.normalize("+55 (11) 98765-4321"))
        assertEquals("5511987654321", WhatsAppReminder.normalize("5511987654321"))
        assertEquals("5511987654321", WhatsAppReminder.normalize("0055 11 98765-4321"))
        assertEquals("551187654321", WhatsAppReminder.normalize("11 8765-4321"))
        assertEquals("11987654321", WhatsAppReminder.digits(" (11) 98765-4321 "))
    }

    @Test fun `api aceita somente campos administrativos`() {
        val allowed = setOf(String::class.java, LocalDate::class.java, LocalTime::class.java)
        WhatsAppReminder::class.java.declaredMethods.forEach { method ->
            method.parameterTypes.forEach { type ->
                assertTrue("Parâmetro inesperado no lembrete: ${type.name}", type in allowed)
            }
        }
    }
}