package ci.kalyno.app.data.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamReadinessTest {

    private val day = 86_400_000L
    private val now = 1_700_000_000_000L

    private fun card(
        subject: String = "maths", coef: Float = 1f, chapter: String = "Fractions",
        stability: Double = 0.0, reviewedDaysAgo: Int? = null, repetitions: Int = 0, interval: Int = 0
    ) = ReadinessCard(
        subjectId = subject, subjectName = subject.replaceFirstChar { it.uppercase() }, coefficient = coef,
        chapter = chapter, stability = stability, lastReviewedAt = reviewedDaysAgo?.let { now - it * day },
        repetitions = repetitions, intervalDays = interval
    )

    @Test fun sansCarteIlNYAPasDeBilan() = assertNull(ExamReadiness.report(emptyList(), now, 30))

    @Test fun carteJamaisEtudieeVautZero() =
        assertEquals(0.0, ExamReadiness.retrievabilityAtExam(card(), now, 30), 1e-9)

    @Test fun carteBienAncreeAUneForteProbabiliteLeJourJ() {
        val r = ExamReadiness.retrievabilityAtExam(card(stability = 200.0, reviewedDaysAgo = 1, repetitions = 4), now, 30)
        assertTrue("r=$r", r > 0.9)
    }

    @Test fun plusLExamenEstLoinMoinsOnSeraPret() {
        val c = card(stability = 20.0, reviewedDaysAgo = 1, repetitions = 3)
        assertTrue(ExamReadiness.retrievabilityAtExam(c, now, 10) > ExamReadiness.retrievabilityAtExam(c, now, 90))
    }

    @Test fun carteAvantFsrsRepartDeSonIntervalle() {
        val r = ExamReadiness.retrievabilityAtExam(card(stability = 0.0, reviewedDaysAgo = 2, repetitions = 3, interval = 10), now, 20)
        assertTrue("r=$r", r > 0.0 && r < 1.0)
    }

    @Test fun lesCoefficientsPesentSurLeScoreGlobal() {
        val strong = List(4) { card(subject = "maths", coef = 4f, stability = 500.0, reviewedDaysAgo = 1, repetitions = 5) }
        val weak = List(4) { card(subject = "francais", coef = 1f) }
        val report = ExamReadiness.report(strong + weak, now, 20)!!
        // maths ~100 % pesant 4, français 0 % pesant 1 : ~80 %, bien au-dessus de la moyenne simple (~50 %)
        assertTrue("global=${report.percent}", report.percent in 75..85)
        assertEquals(listOf("Francais", "Maths"), report.subjects.map { it.name })
    }

    @Test fun couvertureEtChapitresFragiles() {
        val cards = listOf(
            card(chapter = "Thalès", stability = 400.0, reviewedDaysAgo = 1, repetitions = 5),
            card(chapter = "Thalès", stability = 400.0, reviewedDaysAgo = 1, repetitions = 5),
            card(chapter = "Racines"), card(chapter = "Racines")
        )
        val report = ExamReadiness.report(cards, now, 20)!!
        assertEquals(50, report.coveragePercent)
        assertEquals("Racines", report.weakChapters.first().chapter)
        assertTrue(report.weakChapters.none { it.chapter == "Thalès" })
    }

    @Test fun rythmeConseilleSurLesJoursRestantsMoinsLeTampon() {
        val cards = List(30) { card() } // 30 cartes à découvrir
        val report = ExamReadiness.report(cards, now, daysLeft = 12)!!
        assertEquals(3, report.cardsPerDay) // 30 / (12 - 2)
    }

    @Test fun toutEstPretAucunRythmeRequis() {
        val cards = List(5) { card(stability = 900.0, reviewedDaysAgo = 1, repetitions = 6) }
        assertEquals(0, ExamReadiness.report(cards, now, 10)!!.cardsPerDay)
    }

    @Test fun jourJLeRythmeResteDefini() {
        val report = ExamReadiness.report(List(4) { card() }, now, daysLeft = 0)!!
        assertEquals(4, report.cardsPerDay)
    }

    @Test fun detailParMatiereAvecTousLesChapitres() {
        val cards = listOf(
            card(subject = "maths", coef = 4f, chapter = "Thalès", stability = 400.0, reviewedDaysAgo = 1, repetitions = 5),
            card(subject = "maths", coef = 4f, chapter = "Thalès", stability = 400.0, reviewedDaysAgo = 1, repetitions = 5),
            card(subject = "maths", coef = 4f, chapter = "Racines"),
            card(subject = "maths", coef = 4f, chapter = "Racines", stability = 1.0, reviewedDaysAgo = 3, repetitions = 1)
        )
        val maths = ExamReadiness.report(cards, now, 30)!!.subjects.single()
        assertEquals(4f, maths.coefficient, 0f)
        assertEquals(listOf("Racines", "Thalès"), maths.chapters.map { it.chapter }) // tous, du plus fragile au plus solide
        assertEquals(2, maths.solid)
        assertEquals(1, maths.fragile)
        assertEquals(1, maths.unseen)
        assertEquals(3, maths.chapters.sumOf { it.seen })
    }

    @Test fun repartitionGlobaleDesCartes() {
        val cards = listOf(
            card(stability = 900.0, reviewedDaysAgo = 1, repetitions = 6),
            card(stability = 1.0, reviewedDaysAgo = 5, repetitions = 1),
            card(), card()
        )
        val r = ExamReadiness.report(cards, now, 20)!!
        assertEquals(1, r.solidCards)
        assertEquals(1, r.fragileCards)
        assertEquals(2, r.unseenCards)
        assertEquals(4, r.totalCards)
    }
}
