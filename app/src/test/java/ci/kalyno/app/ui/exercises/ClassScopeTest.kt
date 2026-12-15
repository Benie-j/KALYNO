package ci.kalyno.app.ui.exercises

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Étanchéité entre classes : un exercice d'une autre classe n'est jamais affiché. */
class ClassScopeTest {

    private val subjects3e = setOf("maths_3e", "svt_3e")
    private val chapters3e = setOf("ch_pythagore", "ch_cellule")

    private fun belongs(
        level: String? = null,
        subject: String? = null,
        chapter: String? = null,
        activeLevel: String = "3E"
    ) = ClassScope.belongs(level, subject, chapter, activeLevel, subjects3e, chapters3e)

    @Test
    fun la_classe_portee_par_l_exercice_fait_foi() {
        assertTrue(belongs(level = "3E"))
        assertFalse(belongs(level = "TLE_A"))
        // Même si la discipline ressemble à une de la classe active, la classe déclarée décide
        assertFalse(belongs(level = "TLE_A", subject = "maths_3e", chapter = "ch_pythagore"))
    }

    @Test
    fun sans_classe_declaree_la_lecon_ou_la_discipline_de_la_classe_active_suffit() {
        assertTrue(belongs(chapter = "ch_pythagore"))
        assertTrue(belongs(subject = "svt_3e"))
        assertTrue(belongs(subject = "inconnue", chapter = "ch_cellule"))
    }

    @Test
    fun un_exercice_dont_la_classe_ne_peut_pas_etre_prouvee_reste_cache() {
        assertFalse(belongs())
        assertFalse(belongs(subject = "maths_tle_a", chapter = "ch_limites"))
        assertFalse(belongs(subject = " ", chapter = ""))
    }

    @Test
    fun contenu_de_la_classe_encore_inconnu_rien_ne_s_affiche() {
        val shown = ClassScope.belongs(null, "maths_3e", "ch_pythagore", "3E", emptySet(), emptySet())
        assertFalse(shown)
    }

    @Test
    fun lecture_depuis_le_json_du_serveur() {
        val own = JSONObject().put("id", "1").put("subject_id", "maths_3e").put("chapter_id", "ch_pythagore")
        val other = JSONObject().put("id", "2").put("subject_id", "maths_tle_a").put("chapter_id", "ch_limites")
        val declaredOther = JSONObject().put("id", "3").put("level_id", "TLE_A").put("subject_id", "maths_3e")
        val nullLevel = JSONObject().put("id", "4").put("level_id", JSONObject.NULL).put("subject_id", "svt_3e")

        assertTrue(ClassScope.belongs(own, "3E", subjects3e, chapters3e))
        assertFalse(ClassScope.belongs(other, "3E", subjects3e, chapters3e))
        assertFalse(ClassScope.belongs(declaredOther, "3E", subjects3e, chapters3e))
        assertTrue(ClassScope.belongs(nullLevel, "3E", subjects3e, chapters3e))
    }

    @Test
    fun le_cache_est_separe_par_compte_et_par_classe() {
        val a3e = ClassScope.cacheKey("user-a", "3E")
        assertNotEquals(a3e, ClassScope.cacheKey("user-a", "TLE_A"))
        assertNotEquals(a3e, ClassScope.cacheKey("user-b", "3E"))
        assertEquals(a3e, ClassScope.cacheKey("user-a", "3E"))
        assertNotEquals(ClassScope.LEGACY_CACHE_KEY, a3e)
    }

    @Test
    fun la_cle_de_cache_est_sure_et_gere_l_absence_de_compte() {
        val key = ClassScope.cacheKey("a/b c", "3 E")
        assertTrue(key.matches(Regex("[A-Za-z0-9_-]+")))
        assertTrue(ClassScope.cacheKey(null, "3E").contains("anonyme"))
    }
}
