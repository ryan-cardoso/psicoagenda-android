package br.com.psicoagenda.export

import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.data.ClinicalNoteEntity
import br.com.psicoagenda.data.ClinicalRevisionEntity
import br.com.psicoagenda.data.DocumentEntity
import br.com.psicoagenda.data.PatientEntity
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/**
 * Espelho do NotificationPrivacyTest para o recibo: o documento administrativo
 * precisa trazer número, data, valor, forma e as partes, mas NUNCA pode tocar
 * em prontuário, diagnóstico, CID ou qualquer entidade clínica.
 */
class ReceiptPrivacyTest {
    private val data = ReceiptGenerator.ReceiptData(
        number = "REC-20261118-1A2B3C",
        date = LocalDate.of(2026, 11, 18),
        amountCents = 15_000,
        method = "Pix",
        professional = "Meu consultório",
        payer = "Ana Exemplo"
    )

    @Test fun `recibo traz numero data valor forma de pagamento e as partes`() {
        val text = ReceiptGenerator.text(data)
        assertTrue(text.contains("REC-20261118-1A2B3C"))
        assertTrue(text.contains("18/11/2026"))
        assertTrue("Valor em reais deve aparecer", text.contains("150,00"))
        assertTrue("Moeda deve aparecer", text.contains("R$"))
        assertTrue(text.contains("Pix"))
        assertTrue(text.contains("Ana Exemplo"))
        assertTrue(text.contains("Meu consultório"))
    }

    @Test fun `recibo nao contem termos clinicos nem identificadores de teste`() {
        val text = ReceiptGenerator.text(data).replace(Regex("[\\u00A0\\u202F\\u2007]"), " ")
        for (forbidden in listOf("PACIENTE_FICTICIO_PRIVADO_7Z", "diagnóstico", "CID", "prontuário",
                "evolução", "psicoterapia", "anamnese", "paciente", "clinical")) {
            assertFalse("Recibo não pode conter '$forbidden'",
                text.contains(forbidden, ignoreCase = true))
        }
    }

    @Test fun `api do recibo aceita somente campos administrativos`() {
        val allowed = setOf(
            String::class.java, LocalDate::class.java,
            Long::class.java, Int::class.java,
            ReceiptGenerator.ReceiptData::class.java
        )
        val forbiddenTypes = setOf(
            ClinicalNoteEntity::class.java, AppointmentEntity::class.java,
            PatientEntity::class.java, ClinicalRevisionEntity::class.java, DocumentEntity::class.java
        )
        val publicApi = ReceiptGenerator::class.java.declaredMethods +
            ReceiptRules::class.java.declaredMethods
        publicApi.forEach { method ->
            method.parameterTypes.forEach { type ->
                // A proteção de privacidade vale para todo método declarado, inclusive os
                // gerados pelo compilador: nenhuma entidade clínica pode entrar em assinatura.
                assertFalse("Entidade clínica não pode participar da API: ${type.name}",
                    type in forbiddenTypes)
                // Lambdas elevados pelo Kotlin (ex.: number$lambda$1(byte), do hex do
                // SHA-256), bridges e membros sintéticos não são parte da API do recibo —
                // seus parâmetros são artefatos do compilador. A allowlist de campos
                // administrativos se aplica apenas aos métodos reais da API.
                val geradoPeloKotlin =
                    method.isSynthetic || method.isBridge || method.name.contains('$')
                if (!geradoPeloKotlin) {
                    assertTrue("Parâmetro inesperado na API do recibo: ${type.name}", type in allowed)
                }
            }
        }
        ReceiptGenerator.ReceiptData::class.java.constructors.forEach { constructor ->
            constructor.parameterTypes.forEach { type ->
                assertTrue("Campo do recibo inesperado: ${type.name}",
                    type == String::class.java || type == LocalDate::class.java || type == Long::class.java)
            }
        }
    }

    @Test fun `numero do recibo e estavel e depende da sessao e da data`() {
        val first = ReceiptRules.number("sessao-abc", LocalDate.of(2026, 11, 18))
        val second = ReceiptRules.number("sessao-abc", LocalDate.of(2026, 11, 18))
        assertEquals(first, second)
        assertTrue(first.matches(Regex("REC-\\d{8}-[0-9A-F]{6}")))
        assertNotEquals(first, ReceiptRules.number("outra-sessao", LocalDate.of(2026, 11, 18)))
        assertNotEquals(first, ReceiptRules.number("sessao-abc", LocalDate.of(2026, 11, 19)))
    }

    @Test fun `numeros invalidos de sessao sao recusados`() {
        assertThrows(IllegalArgumentException::class.java) {
            ReceiptRules.number("", LocalDate.of(2026, 11, 18))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReceiptRules.number("x".repeat(181), LocalDate.of(2026, 11, 18))
        }
    }
}