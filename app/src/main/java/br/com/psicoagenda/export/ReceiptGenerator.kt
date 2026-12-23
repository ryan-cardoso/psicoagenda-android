package br.com.psicoagenda.export

import br.com.psicoagenda.domain.MoneyRules
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Numeração estável de recibos: a mesma sessão na mesma data sempre gera o mesmo número.
 * Baseada apenas no identificador administrativo da sessão; nenhum dado clínico participa.
 */
object ReceiptRules {
    fun number(appointmentId: String, date: LocalDate): String {
        require(appointmentId.isNotBlank() && appointmentId.length <= 180) { "Identificador de sessão inválido." }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(appointmentId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "REC-${date.toString().replace("-", "")}-${digest.take(6).uppercase()}"
    }
}

/**
 * Recibo administrativo simples (sem conteúdo clínico).
 * A API aceita SOMENTE campos administrativos: nenhum tipo de prontuário,
 * diagnóstico, evolução ou agenda clínica pode chegar até esta geração.
 */
object ReceiptGenerator {
    private const val MAX_NAME = 60
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))

    data class ReceiptData(
        val number: String,
        val date: LocalDate,
        val amountCents: Long,
        val method: String,
        val professional: String,
        val payer: String
    )

    /** Remove quebras de linha e espaços repetidos; limita o tamanho para caber no recibo. */
    private fun cleanField(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim().take(MAX_NAME).ifBlank { "Não informado" }

    fun text(data: ReceiptData): String {
        val payer = cleanField(data.payer)
        val professional = cleanField(data.professional)
        val method = cleanField(data.method)
        val value = MoneyRules.formatCents(data.amountCents)
        return buildString {
            appendLine("RECIBO DE PAGAMENTO")
            appendLine("PsicoAgenda - documento administrativo")
            appendLine()
            appendLine("Recibo nº: ${data.number}")
            appendLine("Data: ${data.date.format(DATE_FORMAT)}")
            appendLine("Pagador: $payer")
            appendLine("Profissional: $professional")
            appendLine("Valor: $value")
            appendLine("Forma de pagamento: $method")
            appendLine()
            appendLine("Recebemos de $payer a importância de $value, " +
                "referente a atendimentos profissionais já realizados.")
            appendLine()
            appendLine("Este documento é administrativo e não contém dados clínicos.")
        }
    }
}