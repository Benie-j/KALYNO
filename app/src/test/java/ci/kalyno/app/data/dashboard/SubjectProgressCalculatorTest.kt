package ci.kalyno.app.data.dashboard

import ci.kalyno.app.data.srs.SubjectCardRow
import org.junit.Assert.assertEquals
import org.junit.Test

class SubjectProgressCalculatorTest {

    private val rows = listOf(SubjectCardRow("a", "Maths"), SubjectCardRow("b", "Maths"), SubjectCardRow("retiree", "Maths"))

    @Test
    fun lesCartesRetireesNeComptentPas() {
        val result = SubjectProgressCalculator.compute(rows, setOf("a", "b"), setOf("a", "retiree"), setOf("a"))
        assertEquals(listOf(SubjectProgress("Maths", total = 2, studied = 1, mastered = 1)), result)
    }

    @Test
    fun horsLigneOnGardeLesCartesDuTelephone() {
        assertEquals(3, SubjectProgressCalculator.compute(rows, null, emptySet(), emptySet()).single().total)
    }
}
