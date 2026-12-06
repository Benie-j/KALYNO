package ci.kalyno.app.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleFormatTest {

    @Test fun titreToutEnMajusculesDevientLisible() {
        assertEquals(
            "Proprietes de thales dans le triangle",
            prettyTitle("PROPRIETES DE THALES DANS LE TRIANGLE")
        )
    }

    @Test fun titreDejaBienEcritNeBougePas() {
        assertEquals("Propriétés de Thalès", prettyTitle("Propriétés de Thalès"))
        assertEquals("Le théorème de PYTHAGORE", prettyTitle("Le théorème de PYTHAGORE"))
    }

    @Test fun titreTropCourtNeBougePas() {
        assertEquals("TP 3", prettyTitle("TP 3"))
        assertEquals("", prettyTitle(""))
    }

    @Test fun accentsMajusculesSontConserves() {
        assertEquals("Équations et inéquations", prettyTitle("ÉQUATIONS ET INÉQUATIONS"))
    }

    @Test fun leconEtSeanceRetrouventLeurAccent() {
        assertEquals("Leçon 2 : le groupe nominal", prettyTitle("LECON 2 : LE GROUPE NOMINAL"))
        assertEquals("Séance 3 et leçons", prettyTitle("SEANCE 3 ET LECONS"))
    }
}
