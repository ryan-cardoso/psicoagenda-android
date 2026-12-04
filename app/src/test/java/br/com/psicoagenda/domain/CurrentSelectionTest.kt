package br.com.psicoagenda.domain
import org.junit.Assert.*
import org.junit.Test

class CurrentSelectionTest {
    private data class TestAppointment(val id: String, val chargeNoShow: Boolean)
    private val previous = TestAppointment("consulta-fictícia", false)

    @Test fun liveDetailShowsTheUpdatedChargeWithoutReopening() {
        val fresh = listOf(previous.copy(chargeNoShow = true))
        assertTrue(currentSelection(previous.id, fresh) { it.id }!!.chargeNoShow)
    }

    @Test fun removedRecordDoesNotRemainVisibleAfterRestore() {
        assertNull(currentSelection(previous.id, emptyList<TestAppointment>()) { it.id })
    }

    @Test fun missingSelectionDoesNotOpenTheFirstRecord() {
        assertNull(currentSelection(null, listOf(previous)) { it.id })
    }
}
