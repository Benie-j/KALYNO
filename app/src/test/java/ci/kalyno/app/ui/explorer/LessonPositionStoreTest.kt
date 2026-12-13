package ci.kalyno.app.ui.explorer

import ci.kalyno.app.data.LearningCapsule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LessonPositionStoreTest {

    private fun capsule(id: String) =
        LearningCapsule(id = id, title = "Bloc $id", body = "<p>Texte $id</p>", minutes = 1, cards = emptyList())

    private val chapter = ExplorerChapter(
        id = "lecon",
        subjectId = "fr",
        subjectName = "Français",
        subjectEmoji = "",
        title = "Leçon",
        minutes = 5,
        discovered = 0,
        capsules = listOf(capsule("a"), capsule("b"), capsule("c")),
        items = emptyList()
    )

    @Test fun reprendre_au_troisieme_bloc() {
        assertEquals("Reprendre · bloc 3/3", LessonPositionStore.resumeLabelFor(chapter, null, "c"))
    }

    @Test fun reprendre_au_deuxieme_bloc() {
        assertEquals("Reprendre · bloc 2/3", LessonPositionStore.resumeLabelFor(chapter, null, "b"))
    }

    @Test fun rien_si_l_eleve_est_reste_au_premier_bloc() {
        assertNull(LessonPositionStore.resumeLabelFor(chapter, null, "a"))
    }

    @Test fun rien_sans_position_enregistree() {
        assertNull(LessonPositionStore.resumeLabelFor(chapter, null, null))
    }

    @Test fun rien_si_le_bloc_enregistre_n_existe_plus() {
        assertNull(LessonPositionStore.resumeLabelFor(chapter, null, "supprime"))
    }

    @Test fun cles_distinctes_pour_une_lecon_et_ses_seances() {
        assertEquals("lecon", LessonPositionStore.keyFor("lecon", null))
        assertEquals("lecon|s1", LessonPositionStore.keyFor("lecon", "s1"))
    }
}
