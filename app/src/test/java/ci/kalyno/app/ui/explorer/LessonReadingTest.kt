package ci.kalyno.app.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LessonReadingTest {

    @Test fun chaque_apprenant_a_ses_propres_reglages() {
        assertEquals("user:abc", readingLearnerKey("abc", "tel"))
        assertEquals("local:tel", readingLearnerKey(null, "tel"))
        assertEquals("local:tel", readingLearnerKey("  ", "tel"))
        assertNotEquals(readingLearnerKey("abc", "tel"), readingLearnerKey("def", "tel"))
    }

    @Test fun une_grande_figure_garde_sa_taille_de_manuel() {
        assertEquals(500f, figureWidth(natural = 500f, screenWidth = 360f), 0.001f)
    }

    @Test fun une_petite_figure_reste_lisible() {
        assertEquals(198f, figureWidth(natural = 60f, screenWidth = 360f), 0.001f)
    }

    @Test fun l_interligne_normal_ne_change_rien() {
        assertEquals(1.0f, LessonLineSpacing.NORMAL.factor, 0.0f)
    }
}
