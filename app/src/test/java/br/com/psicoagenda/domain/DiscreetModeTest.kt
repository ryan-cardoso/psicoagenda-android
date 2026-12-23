package br.com.psicoagenda.domain

import org.junit.Assert.*
import org.junit.Test

/**
 * Helper puro do Modo Discreto: determinismo, estabilidade do apelido,
 * zero vazamento do nome completo/sobrenome, casos extremos e modo desligado.
 */
class DiscreetModeTest {

    @Test
    fun sameIdAlwaysProducesSameCode() {
        val first = DiscreetMode.code("paciente-01")
        repeat(100) { assertEquals(first, DiscreetMode.code("paciente-01")) }
    }

    @Test
    fun codeHasTwoUppercaseLetters() {
        val code = DiscreetMode.code("qualquer-id")
        assertEquals(2, code.length)
        assertTrue(code.all { it in 'A'..'Z' })
    }

    @Test
    fun labelFollowsPacientePattern() {
        assertEquals("Paciente ${DiscreetMode.code("id-x")}", DiscreetMode.label("id-x"))
    }

    @Test
    fun hashIsDeterministicAndKnown() {
        // Vetores do algoritmo FNV-1a de 32 bits (mesma sequência em qualquer JVM).
        // 0xE40C292C (= -468965076 com sinal) é o vetor público do FNV-1a para "a".
        assertEquals(-468965076, DiscreetMode.hash("a"))
        assertEquals(0xE40C292C.toInt(), DiscreetMode.hash("a"))
        assertEquals(-722600103, DiscreetMode.hash("psicoagenda"))
        assertNotEquals(DiscreetMode.hash("a"), DiscreetMode.hash("b"))
    }

    @Test
    fun aliasIsStableWhenNameChanges() {
        val before = DiscreetMode.displayName("id-1", "Ana Beatriz Souza", enabled = true)
        val after = DiscreetMode.displayName("id-1", "Nome Diferente Quinto", enabled = true)
        assertEquals(before, after)
        assertEquals("Paciente ${DiscreetMode.code("id-1")}", after)
    }

    @Test
    fun codeNeverLeaksFullNameOrSurname() {
        val names = listOf(
            "Ana Beatriz Souza", "Carlos Eduardo Lima", "João da Silva",
            "Mônica Gonçalves", "José Élio Cabral"
        )
        val ids = listOf("id-a", "id-b", "id-c", "id-d", "id-e")
        for ((index, name) in names.withIndex()) {
            val label = DiscreetMode.displayName(ids[index], name, enabled = true)
            assertFalse("Rótulo contém o nome completo: $label", label.contains(name, ignoreCase = true))
            val code = label.removePrefix("Paciente").trim().lowercase()
            assertEquals(2, code.length)
            for (token in name.lowercase().split(Regex("\\s+"))) {
                if (token.length >= 3) {
                    assertFalse("Código $code contém parte do nome $name", code.contains(token))
                }
            }
        }
    }

    @Test
    fun emptyNameWithModeOnStillGetsAlias() {
        assertEquals("Paciente ${DiscreetMode.code("id-vazio")}",
            DiscreetMode.displayName("id-vazio", "", enabled = true))
        assertEquals("Paciente ${DiscreetMode.code("id-vazio")}",
            DiscreetMode.displayName("id-vazio", null, enabled = true))
    }

    @Test
    fun blankNameWithModeOffFallsBack() {
        assertEquals("Paciente", DiscreetMode.displayName("id-vazio", "   ", enabled = false))
        assertEquals("Paciente", DiscreetMode.displayName("id-vazio", "", enabled = false))
        assertEquals("Paciente", DiscreetMode.displayName("id-vazio", null, enabled = false))
    }

    @Test
    fun accentedNamesDoNotAffectAlias() {
        val withAccents = DiscreetMode.displayName("id-acento", "João Ângelo Çação", enabled = true)
        val plain = DiscreetMode.displayName("id-acento", "Joao Angelo Cacao", enabled = true)
        assertEquals(plain, withAccents)
    }

    @Test
    fun modeOffReturnsRealName() {
        assertEquals("Ana Beatriz Souza",
            DiscreetMode.displayName("id-1", "Ana Beatriz Souza", enabled = false))
        assertEquals("Ana", DiscreetMode.displayName("id-1", "  Ana  ", enabled = false))
    }

    @Test
    fun blankIdWithModeOnFallsBackWithoutCrash() {
        assertEquals("Paciente", DiscreetMode.displayName("", "Ana", enabled = true))
        assertEquals("Paciente", DiscreetMode.displayName("   ", "Ana", enabled = true))
        assertEquals("Paciente", DiscreetMode.label(""))
        assertEquals("Paciente", DiscreetMode.label("   "))
    }

    @Test
    fun codeRejectsBlankId() {
        assertThrows(IllegalArgumentException::class.java) { DiscreetMode.code("") }
        assertThrows(IllegalArgumentException::class.java) { DiscreetMode.code("  ") }
    }

    @Test
    fun smallSampleHasMostlyDistinctCodes() {
        // O código é um hash curto por design (sem garantia de unicidade global),
        // mas em uma amostra pequena as colisões devem ser raras.
        val codes = (1..50).map { DiscreetMode.code("paciente-$it") }.toSet()
        assertTrue("Colisões demais na amostra: ${codes.size} distintos de 50", codes.size >= 40)
    }
}