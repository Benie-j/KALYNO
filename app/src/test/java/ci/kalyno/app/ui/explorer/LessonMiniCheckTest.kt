package ci.kalyno.app.ui.explorer

import ci.kalyno.app.data.LearningCapsule
import ci.kalyno.app.data.LearningCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonMiniCheckTest {

    private fun card(
        id: String,
        kind: String = "qcm",
        choices: List<String> = listOf("a", "b", "c"),
        correct: Int? = 1
    ) = LearningCard(
        id = id, capsuleId = "cap", kind = kind, front = "Question $id", back = null,
        choices = choices, correctIndex = correct, explanation = null
    )

    private fun capsule(vararg cards: LearningCard, kind: String = "text") =
        LearningCapsule(id = "cap", title = "Bloc", body = "<p>Texte</p>", minutes = 1, cards = cards.toList(), kind = kind)

    @Test fun garde_les_qcm_exploitables() {
        val result = capsule(card("1"), card("2")).miniCheckCards()
        assertEquals(listOf("1", "2"), result.map { it.id })
    }

    @Test fun limite_a_deux_questions() {
        val result = capsule(card("1"), card("2"), card("3")).miniCheckCards()
        assertEquals(listOf("1", "2"), result.map { it.id })
    }

    @Test fun ignore_les_cartes_qui_ne_sont_pas_des_qcm() {
        val result = capsule(card("1", kind = "cloze"), card("2", kind = "flashcard"), card("3")).miniCheckCards()
        assertEquals(listOf("3"), result.map { it.id })
    }

    @Test fun ignore_les_qcm_sans_bonne_reponse_valide() {
        val result = capsule(
            card("1", correct = null),
            card("2", correct = 5),
            card("3", choices = listOf("seul")),
            card("4")
        ).miniCheckCards()
        assertEquals(listOf("4"), result.map { it.id })
    }

    @Test fun type_qcm_reconnu_quelle_que_soit_la_casse() {
        assertEquals(1, capsule(card("1", kind = " QCM ")).miniCheckCards().size)
    }

    @Test fun bloc_sans_carte_n_a_pas_de_verification() {
        assertTrue(capsule().miniCheckCards().isEmpty())
        assertTrue(capsule().toLessonBlock().checkCards.isEmpty())
    }

    @Test fun le_bloc_porte_ses_questions() {
        assertEquals(2, capsule(card("1"), card("2"), card("3")).toLessonBlock().checkCards.size)
    }

    @Test fun l_introduction_n_affiche_pas_de_teste_toi_au_debut() {
        val intro = capsule(card("1"), card("2"), kind = "intro").toLessonBlock()
        assertTrue(intro.checkCards.isEmpty())
        assertEquals(listOf("1", "2"), intro.reviewCards.map { it.id })
    }

    @Test fun un_bloc_de_cours_n_a_pas_de_questions_de_revision() {
        val bloc = capsule(card("1"), card("2")).toLessonBlock()
        assertEquals(2, bloc.checkCards.size)
        assertTrue(bloc.reviewCards.isEmpty())
    }

    @Test fun la_revision_est_repartie_sur_toute_la_liste() {
        val cards = (1..12).map { card(it.toString()) }.toTypedArray()
        val result = capsule(*cards, kind = "intro").reviewCards()
        assertEquals(listOf("1", "6", "12"), result.map { it.id })
    }

    @Test fun la_revision_garde_tout_quand_il_y_a_peu_de_questions() {
        assertEquals(listOf("1", "2"), capsule(card("1"), card("2"), kind = "intro").reviewCards().map { it.id })
        assertTrue(capsule(kind = "intro").reviewCards().isEmpty())
    }

    @Test fun l_ordre_des_choix_est_une_permutation() {
        val order = quizChoiceOrder("carte-42", 4)
        assertEquals(listOf(0, 1, 2, 3), order.sorted())
    }

    @Test fun l_ordre_des_choix_est_stable_pour_une_meme_carte() {
        assertEquals(quizChoiceOrder("carte-42", 4), quizChoiceOrder("carte-42", 4))
    }

    @Test fun la_bonne_reponse_ne_reste_pas_toujours_a_la_meme_place() {
        val positions = (1..100).map { quizChoiceOrder("carte-$it", 4).indexOf(0) }.toSet()
        assertEquals(setOf(0, 1, 2, 3), positions)
    }

    @Test fun deux_choix_restent_deux_choix() {
        assertEquals(listOf(0, 1), quizChoiceOrder("carte-7", 2).sorted())
    }

    @Test fun message_selon_le_score() {
        assertEquals("Parfait ! Tu maîtrises ce passage.", quizMessage(2, 2))
        assertEquals("Bien joué. Relis les points manqués pour consolider.", quizMessage(1, 2))
        assertEquals("Pas encore. Reprends le cours, puis réessaie.", quizMessage(0, 3))
        assertEquals("Pas encore. Reprends le cours, puis réessaie.", quizMessage(0, 0))
    }
}
