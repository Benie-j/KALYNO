package ci.kalyno.app.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Test

class LessonTextSizeTest {

    @Test fun enchaine_les_quatre_tailles_puis_revient_a_la_premiere() {
        var scale = 0.9f
        val seen = mutableListOf(scale)
        repeat(4) {
            scale = LessonTextSize.next(scale)
            seen += scale
        }
        assertEquals(listOf(0.9f, 1.0f, 1.15f, 1.3f, 0.9f), seen)
    }

    @Test fun une_valeur_inconnue_redevient_normale() {
        assertEquals(1.0f, LessonTextSize.next(2.5f), 0.0001f)
        assertEquals(1.0f, LessonTextSize.sanitize(0.1f), 0.0001f)
    }

    @Test fun une_valeur_connue_est_conservee() {
        assertEquals(1.15f, LessonTextSize.sanitize(1.15f), 0.0001f)
    }

    @Test fun noms_des_tailles() {
        assertEquals("Petit", LessonTextSize.label(0.9f))
        assertEquals("Normal", LessonTextSize.label(1.0f))
        assertEquals("Grand", LessonTextSize.label(1.15f))
        assertEquals("Très grand", LessonTextSize.label(1.3f))
        assertEquals("Normal", LessonTextSize.label(7f))
    }
}
