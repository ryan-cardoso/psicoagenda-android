package br.com.psicoagenda.notify

import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lembrete discreto via link `wa.me` — o aplicativo NUNCA acessa a rede:
 * apenas abre o link no WhatsApp da paciente por Intent; a conversa acontece
 * no aplicativo deles, sem permissão INTERNET aqui.
 *
 * O template contém SOMENTE data, horário e pedido simples de confirmação.
 * Jamais inclui nome, identificadores, valores ou qualquer termo clínico.
 */
object WhatsAppReminder {
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))

    /** Mantém apenas os dígitos do telefone informado. */
    fun digits(phone: String): String = phone.filter { it.isDigit() }

    /**
     * Normaliza um telefone brasileiro para o formato `55<DDD><numero>` usado pelo wa.me.
     * Aceita local (10 ou 11 dígitos) ou com indicativo 55/0055. Devolve null quando
     * o número não tem formato plausível — melhor recusar do que enviar para outro contato.
     */
    fun normalize(phone: String): String? {
        var clean = digits(phone)
        if (clean.startsWith("0055")) clean = clean.removePrefix("0055")
        else if (clean.startsWith("55") && clean.length > 11) clean = clean.removePrefix("55")
        if (clean.length !in 10..11) return null
        if (clean.startsWith('0')) return null
        val ddd = clean.substring(0, 2).toInt()
        if (ddd !in 11..99) return null
        return "55$clean"
    }

    /** Mensagem mínima: data, horário e pedido de confirmação. Sem nomes nem termos clínicos. */
    fun message(date: LocalDate, time: LocalTime): String =
        "Olá! Passando para lembrar do nosso compromisso no dia ${date.format(DATE_FORMAT)} " +
            "às ${time}. Você pode confirmar, por favor? Obrigado!"

    /** Link completo `https://wa.me/55<apenas_digitos>?text=<texto codificado>`; null se o telefone for inválido. */
    fun link(date: LocalDate, time: LocalTime, phone: String): String? {
        val number = normalize(phone) ?: return null
        val text = URLEncoder.encode(message(date, time), "UTF-8")
        return "https://wa.me/$number?text=$text"
    }
}