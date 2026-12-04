package br.com.psicoagenda.backup

import java.io.File
import java.io.IOException
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StressBackupSelectionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun fallbackSelectsFirstValidAndLeavesThirtyFixtureFilesIntact() {
        val fixtures = (0 until 30).map { index ->
            folder.newFile("auto_${1000 + index}.psa_local").apply {
                writeText(if (index % 20 == 0) "válida-$index" else "fictícia-$index")
            }
        }
        val before = fixtures.associate { it.name to it.readText() }
        val visited = mutableListOf<File>()
        val choice = LocalBackupSelector.latestValid(fixtures.shuffled(Random(28))) {
            visited += it
            val text = it.readText()
            if (!text.startsWith("válida-")) throw IOException("Não validou")
            text
        }
        assertEquals("válida-20", choice.second)
        assertEquals(fixtures[20], choice.first)
        assertEquals(fixtures.subList(20, 30).reversed(), visited)
        assertEquals(before, fixtures.associate { it.name to it.readText() })
    }

    @Test fun noBackupFilesFailsBeforeCallingVerifier() {
        val problem = runCatching {
            LocalBackupSelector.latestValid(emptyList<File>()) { error("verificador chamado") }
        }.exceptionOrNull()
        assertTrue(problem is IllegalArgumentException)
        assertTrue(problem!!.message!!.contains("Não há cópias"))
    }
}
