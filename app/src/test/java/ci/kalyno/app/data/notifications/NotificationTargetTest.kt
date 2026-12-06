package ci.kalyno.app.data.notifications

import ci.kalyno.app.data.notifications.NotificationTarget.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Une notification doit toujours ouvrir la bonne partie de l'app, et jamais rien d'invalide. */
class NotificationTargetTest {

    @Test fun dojoEtExplorerSontLus() {
        assertEquals(NotificationTarget.dojo(), NotificationTarget.parse("DOJO", null))
        assertEquals(NotificationTarget.explorer(), NotificationTarget.parse("EXPLORER", null))
    }

    @Test fun leconPorteSonIdentifiant() {
        val target = NotificationTarget.parse("LESSON", "lecon-42")
        assertEquals(Kind.LESSON, target?.kind)
        assertEquals("lecon-42", target?.lessonId)
    }

    @Test fun leconSansIdentifiantOuvreLExplorer() {
        assertEquals(NotificationTarget.explorer(), NotificationTarget.lesson(null))
        assertEquals(NotificationTarget.explorer(), NotificationTarget.lesson(""))
        assertEquals(NotificationTarget.explorer(), NotificationTarget.lesson("  "))
        assertEquals(NotificationTarget.explorer(), NotificationTarget.parse("LESSON", ""))
    }

    @Test fun valeurInconnueOuAbsenteNeDonneRien() {
        assertNull(NotificationTarget.parse(null, null))
        assertNull(NotificationTarget.parse("N_IMPORTE_QUOI", "x"))
    }
}
