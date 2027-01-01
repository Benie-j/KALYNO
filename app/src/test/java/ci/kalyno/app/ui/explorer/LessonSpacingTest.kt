package ci.kalyno.app.ui.explorer

import ci.kalyno.app.ui.explorer.SpacedBlock.BOX
import ci.kalyno.app.ui.explorer.SpacedBlock.FORMULA
import ci.kalyno.app.ui.explorer.SpacedBlock.HEADING
import ci.kalyno.app.ui.explorer.SpacedBlock.LIST_ITEM
import ci.kalyno.app.ui.explorer.SpacedBlock.PARAGRAPH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonSpacingTest {
    @Test
    fun espaceSelonLesBlocs() {
        assertEquals(14, LessonGaps.between(PARAGRAPH, PARAGRAPH))
        assertEquals(14, LessonGaps.between(HEADING, PARAGRAPH))
        assertEquals(20, LessonGaps.between(PARAGRAPH, HEADING))
        assertEquals(20, LessonGaps.between(FORMULA, HEADING))
        assertEquals(8, LessonGaps.between(LIST_ITEM, LIST_ITEM))
        assertEquals(14, LessonGaps.between(LIST_ITEM, PARAGRAPH))
        assertEquals(16, LessonGaps.between(FORMULA, PARAGRAPH))
        assertEquals(16, LessonGaps.between(PARAGRAPH, FORMULA))
        assertEquals(14, LessonGaps.between(BOX, PARAGRAPH))
        assertEquals(10, LessonGaps.between(PARAGRAPH, PARAGRAPH, insideBox = true))
        assertEquals(8, LessonGaps.between(LIST_ITEM, LIST_ITEM, insideBox = true))
    }

    @Test
    fun detecteUnSousTitreEnTete() {
        assertTrue(LessonGaps.startsWithHeading("  <h2>Titre</h2>"))
        assertFalse(LessonGaps.startsWithHeading("<p>Texte</p><h2>Titre</h2>"))
    }
}
