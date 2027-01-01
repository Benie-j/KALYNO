package ci.kalyno.app.ui.explorer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un tableau dans un cours ne doit plus jamais faire fermer l'application. */
class LessonTableSafetyTest {

    @Test
    fun unTableauNEstJamaisDansUneCarte() {
        val html = "<div>Exemple</div><div>x</div><table><tr><td>a</td></tr></table><p>suite</p>"
        val segments = splitCallouts(html)
        assertEquals(1, segments.count { "<table" in it.html })
        assertTrue(segments.filter { "<table" in it.html }.all { it.kind == null })
        assertTrue(segments.any { it.kind == CalloutKind.EXEMPLE })
    }

    /** RichTable utilise BoxWithConstraints : aucun parent ne doit demander de taille intrinsèque. */
    @Test
    fun pasDeMesureIntrinsequeDansLeLecteur() {
        val dir = "src/main/java/ci/kalyno/app/ui/explorer"
        for (name in listOf("LessonBlocks.kt", "RichText.kt", "LessonScreen.kt", "tables/RichTable.kt")) {
            assertFalse(name, File("$dir/$name").readText().contains("IntrinsicSize"))
        }
    }
}
