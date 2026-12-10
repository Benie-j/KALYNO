package ci.kalyno.app.data.notifications

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyHabitTest {

    private val fixed = listOf(LocalTime.of(12, 30), LocalTime.of(17, 30), LocalTime.of(19, 30))

    @Test fun pasAssezDeDonneesPasDHeure() {
        assertEquals(null, StudyHabit.preferredHour(listOf(15, 15, 15, 15)))
        assertEquals(15, StudyHabit.preferredHour(listOf(15, 15, 15, 15, 15)))
    }

    @Test fun heureLaPlusFrequente() {
        assertEquals(15, StudyHabit.preferredHour(listOf(15, 15, 16, 15, 14, 20, 15)))
    }

    @Test fun heuresVoisinesComptentEnsemble() {
        // 3 x 15 h, mais 2 x 16 h + 2 x 17 h : la zone 16 h (15-16-17) pèse plus que 15 h seul
        assertEquals(16, StudyHabit.preferredHour(listOf(15, 15, 15, 16, 16, 17, 17)))
    }

    @Test fun egaliteDonneLHeureLaPlusTot() {
        assertEquals(8, StudyHabit.preferredHour(listOf(8, 8, 8, 20, 20, 20)))
        assertEquals(8, StudyHabit.preferredHour(listOf(20, 20, 20, 8, 8, 8)))
    }

    @Test fun historiqueBorneAuxTrenteDernieres() {
        var h = emptyList<Int>()
        repeat(40) { h = StudyHabit.addSample(h, it % 24) }
        assertEquals(StudyHabit.MAX_SAMPLES, h.size)
        assertEquals(10, h.first()) // les 10 premiers jours sont oubliés
    }

    @Test fun lectureRobusteDeLHistorique() {
        assertEquals(listOf(7, 15), StudyHabit.decode("7, 15"))
        assertEquals(emptyList<Int>(), StudyHabit.decode(null))
        assertEquals(emptyList<Int>(), StudyHabit.decode("abc,,x"))
        assertEquals(listOf(5), StudyHabit.decode("5,99,-3"))
        assertEquals(listOf(1, 2, 3), StudyHabit.decode(StudyHabit.encode(listOf(1, 2, 3))))
    }

    @Test fun heureNormaleDonneUnRappel() {
        assertEquals(LocalTime.of(15, 0), StudyHabit.reminderTime(List(6) { 15 }, fixed))
    }

    @Test fun pasDeRappelProcheDUnRappelFixe() {
        assertEquals(null, StudyHabit.reminderTime(List(6) { 12 }, fixed)) // 12 h : 30 min de 12 h 30
        assertEquals(null, StudyHabit.reminderTime(List(6) { 13 }, fixed)) // 13 h : 30 min de 12 h 30
        assertEquals(null, StudyHabit.reminderTime(List(6) { 18 }, fixed)) // 18 h : 30 min de 17 h 30 et 19 h 30
        assertEquals(LocalTime.of(14, 0), StudyHabit.reminderTime(List(6) { 14 }, fixed)) // 1 h 30 de 12 h 30
        assertEquals(LocalTime.of(16, 0), StudyHabit.reminderTime(List(6) { 16 }, fixed)) // 1 h 30 de 17 h 30
    }

    @Test fun pasDeRappelPendantLesHeuresDeSilence() {
        assertEquals(null, StudyHabit.reminderTime(List(6) { 22 }, fixed))
        assertEquals(null, StudyHabit.reminderTime(List(6) { 5 }, fixed))
        assertEquals(LocalTime.of(7, 0), StudyHabit.reminderTime(List(6) { 7 }, fixed))
        assertEquals(LocalTime.of(20, 0), StudyHabit.reminderTime(List(6) { 20 }, listOf(LocalTime.of(12, 30))))
    }

    @Test fun messageVarieEtMentionneLaSerieSiElleExiste() {
        val texts = (0L..2L).map { StudyHabit.message(6, 100 + it) }
        assertEquals(3, texts.toSet().size)
        assertTrue(StudyHabit.message(6, 1).contains("6 jours"))
        assertFalse(StudyHabit.message(0, 1).contains("0 jour"))
        assertTrue(StudyHabit.message(1, 1).contains("1 jour"))
        assertFalse(StudyHabit.message(1, 1).contains("1 jours"))
    }

    @Test fun aucunEmojiDansLesTextes() {
        (0L..2L).forEach { d ->
            val t = StudyHabit.title() + StudyHabit.message(12, d)
            assertTrue(t.none { it.code > 0x2FFF && !it.isLetter() })
        }
    }
}
