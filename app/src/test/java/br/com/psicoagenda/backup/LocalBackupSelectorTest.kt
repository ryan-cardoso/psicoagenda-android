package br.com.psicoagenda.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Testes de selecao sem Android; a descriptografia real tem testes separados. */
class LocalBackupSelectorTest {
    @get:Rule val folder = TemporaryFolder()

    private fun copy(name: String, text: String): File =
        folder.newFile(name).apply { writeText(text) }

    @Test fun olderValidCopyUsedWhenNewerCopyIsCorrupted() {
        val older = copy("auto_100.psa_local", "ok-100")
        val newest = copy("auto_300.psa_local", "invalid")
        val middle = copy("auto_200.psa_local", "ok-200")
        val selection = LocalBackupSelector.latestValid(listOf(older, newest, middle)) {
            val text = it.readText()
            require(text.startsWith("ok-"))
            text
        }
        assertEquals(middle, selection.first)
        assertEquals("ok-200", selection.second)
        assertEquals("invalid", newest.readText())
    }

    @Test fun newestValidCopyWins() {
        val older = copy("auto_100.psa_local", "ok-100")
        val newest = copy("auto_300.psa_local", "ok-300")
        assertEquals(newest, LocalBackupSelector.latestValid(listOf(older, newest)) { it.readText() }.first)
    }

    @Test fun allInvalidCopiesCauseErrorWithoutDeletion() {
        val first = copy("auto_100.psa_local", "invalid")
        val second = copy("auto_200.psa_local", "invalid")
        try {
            LocalBackupSelector.latestValid(listOf(first, second)) { _: File ->
                throw IllegalArgumentException("invalid file")
            }
            fail("Should reject all invalid copies")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Nenhuma cópia"))
        }
        assertTrue(first.exists() && second.exists())
    }
}
