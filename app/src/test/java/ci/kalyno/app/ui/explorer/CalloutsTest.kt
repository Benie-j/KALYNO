package ci.kalyno.app.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Test

class CalloutsTest {
    private fun kinds(body: String) = splitCallouts(body).map { it.kind }

    @Test
    fun motCleSeulOuvreUneCarteJusquAuTitre() = assertEquals(
        listOf(null, CalloutKind.PROPRIETE, null),
        kinds("<p>Intro</p><p>Propriété&nbsp;</p><p>k(a+b) = ka + kb</p><h3>Suite</h3>")
    )

    @Test
    fun remarqueEnLigneNAbsorbePasLaSuite() = assertEquals(
        listOf(CalloutKind.REMARQUE, null),
        kinds("<p><strong>Remarque :</strong> a &lt; b</p><p>Suite</p>")
    )

    @Test
    fun texteBrutEtDoubleRetourFermentLaCarte() {
        assertEquals(listOf(null, CalloutKind.DEFINITION, null), kinds("Texte\n\nDéfinition\nUn nombre\n\nSuite"))
        assertEquals(listOf(CalloutKind.PROPRIETE, null), kinds("Propriété<br>a+b<br><br>fin"))
    }

    @Test
    fun unTitreLongResteUnTitre() = assertEquals(
        listOf<CalloutKind?>(null),
        kinds("<h3>Définition de la pronominalisation</h3><p>Texte</p>")
    )
}
