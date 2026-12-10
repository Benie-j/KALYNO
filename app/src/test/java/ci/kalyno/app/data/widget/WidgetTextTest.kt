package ci.kalyno.app.data.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTextTest {

    @Test fun journeeValideeAvecCartes() {
        val c = WidgetText.compute(streak = 5, doneToday = true, urgent = 3, hour = 10)
        assertEquals("Série de 5 jours", c.title)
        assertEquals("3 cartes à revoir, si tu veux continuer", c.subtitle)
    }

    @Test fun journeeValideeSansCartes() {
        val c = WidgetText.compute(streak = 1, doneToday = true, urgent = 0, hour = 21)
        assertEquals("Série de 1 jour", c.title)
        assertEquals("Journée validée. À demain !", c.subtitle)
    }

    @Test fun matinSerieEnCoursNonValidee() {
        val c = WidgetText.compute(streak = 4, doneToday = false, urgent = 1, hour = 9)
        assertEquals("Série de 4 jours", c.title)
        assertEquals("1 carte à revoir", c.subtitle)
    }

    @Test fun matinSansCarteProposeUneLeconOuUneSession() {
        val c = WidgetText.compute(streak = 4, doneToday = false, urgent = 0, hour = 9)
        assertTrue(c.subtitle.contains("leçon"))
    }

    @Test fun apresDixHuitHeuresIlSeFaitTard() {
        assertEquals("Série de 4 jours", WidgetText.compute(4, false, 0, 17).title)
        val c = WidgetText.compute(streak = 4, doneToday = false, urgent = 2, hour = 18)
        assertEquals("Il se fait tard", c.title)
        assertEquals("Sauve ta série de 4 jours · 2 cartes à revoir", c.subtitle)
    }

    @Test fun ilSeFaitTardNeJoueQueSiLaSerieEstEnDanger() {
        assertEquals("Aucune série en cours", WidgetText.compute(0, false, 0, 20).title)
        assertEquals("Série de 4 jours", WidgetText.compute(4, true, 0, 20).title)
    }

    @Test fun sansSerieOnInviteACommencer() {
        val c = WidgetText.compute(streak = 0, doneToday = false, urgent = 5, hour = 8)
        assertEquals("Aucune série en cours", c.title)
        assertEquals("5 cartes à revoir", c.subtitle)
        assertEquals("Une leçon aujourd'hui et ta série démarre", WidgetText.compute(0, false, 0, 8).subtitle)
    }

    @Test fun pastilleMontreLaSerie() {
        assertEquals("0", WidgetText.compute(0, false, 0, 8).badge)
        assertEquals("7", WidgetText.compute(7, true, 0, 8).badge)
        assertEquals("99", WidgetText.compute(99, false, 0, 8).badge)
        assertEquals("99+", WidgetText.compute(100, false, 0, 8).badge)
        assertEquals("0", WidgetText.compute(-3, false, 0, 8).badge)
    }

    @Test fun aucunEmojiNiTexteVide() {
        for (streak in listOf(0, 1, 9)) for (done in listOf(false, true)) for (urgent in listOf(0, 1, 7)) for (hour in listOf(8, 19)) {
            val c = WidgetText.compute(streak, done, urgent, hour)
            assertFalse(c.title.isBlank() || c.subtitle.isBlank())
            assertTrue((c.title + c.subtitle).none { it.code > 0x2FFF && !it.isLetter() })
        }
    }
}
