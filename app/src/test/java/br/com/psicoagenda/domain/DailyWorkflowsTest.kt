package br.com.psicoagenda.domain

import br.com.psicoagenda.backup.AutoBackupCadence
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import org.junit.Assert.*
import org.junit.Test

class DailyWorkflowsTest {
    @Test fun copiesWholeBrazilianCurrencyFromInvoice() {
        assertEquals(120_000L, MoneyRules.parseCents("R$ 1.200"))
        assertEquals(12_345_600L, MoneyRules.parseCents(" R$ 123.456 "))
        assertEquals(123_456_700L, MoneyRules.parseCents("R$1.234.567"))
    }

    @Test fun keepsDecimalAndRejectsAmbiguousOrBrokenGrouping() {
        assertEquals(120L, MoneyRules.parseCents("R$ 1.20"))
        for (input in listOf("1.200", "R$ 12.34.567", "R$ 1,200", "R$ 1234.567")) {
            assertThrows(IllegalArgumentException::class.java) { MoneyRules.parseCents(input) }
        }
    }

    private val now = 1_800_000_000_000L
    private val older = File("auto_1799999998000_older.psa_local")
    private val newer = File("auto_1799999999000_newer.psa_local")
    private val files = listOf(older, newer)

    @Test fun recentButUnreadableNewestBackupRequiresFreshCopy() {
        val checked = mutableListOf<File>()
        assertFalse(AutoBackupCadence.canSkip(now, now - 1000, files) {
            checked.add(it)
            throw IOException("cópia fictícia ilegível")
        })
        assertEquals(listOf(newer), checked)
    }

    @Test fun recentVerifiedBackupStillAvoidsDuplicateCopy() {
        val checked = mutableListOf<File>()
        assertTrue(AutoBackupCadence.canSkip(now, now - 1000, files) { checked.add(it) })
        assertEquals(listOf(newer), checked)
    }

    @Test fun noVerificationWhenCopyAlreadyDueOrMissing() {
        assertFalse(AutoBackupCadence.canSkip(now, now - 86_400_000L, files) { fail("cópia vencida") })
        assertFalse(AutoBackupCadence.canSkip(now, now - 1000, emptyList()) { fail("sem cópia") })
    }

    @Test fun cancellationIsNotTreatedAsDamage() {
        assertThrows(CancellationException::class.java) {
            AutoBackupCadence.canSkip(now, now - 1000, files) { throw CancellationException("teste") }
        }
    }
}
