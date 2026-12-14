package ci.kalyno.app.data.dojo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StruggleHelpTest {

    @Test fun carteFacileJamaisSignalee() {
        assertFalse(StruggleHelp.shouldOffer(lapsesBefore = 0, wrongNow = true))
        assertFalse(StruggleHelp.shouldOffer(lapsesBefore = 1, wrongNow = true))
    }

    @Test fun troisiemeEchecDeclencheLAide() =
        assertTrue(StruggleHelp.shouldOffer(lapsesBefore = 2, wrongNow = true))

    @Test fun carteDejaResistanteLAideResteProposeeMemeSiOnReussit() =
        assertTrue(StruggleHelp.shouldOffer(lapsesBefore = 3, wrongNow = false))

    @Test fun deuxOublisEtUneBonneReponsePasDAide() =
        assertFalse(StruggleHelp.shouldOffer(lapsesBefore = 2, wrongNow = false))
}
