package ci.kalyno.app.data.srs

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La rétention visée doit rapprocher les révisions, et davantage encore pour un élève qui oublie vite. */
class RetentionTunerTest {

    private fun log(rating: ReviewRating, predicted: Double) = ReviewLogEntity(
        studentId = "eleve",
        flashcardId = "carte",
        rating = rating,
        intervalBefore = 3,
        intervalAfter = 6,
        reviewedAt = 0L,
        retrievabilityBefore = predicted
    )

    /** [total] révisions espacées prédites à [predicted], dont [oublis] ratées. */
    private fun history(total: Int, oublis: Int, predicted: Double = 0.9): List<ReviewLogEntity> =
        List(total) { i -> log(if (i < oublis) ReviewRating.OUBLIE else ReviewRating.SU, predicted) }

    @Test fun peuDeRevisions_cibleDeBase() {
        assertEquals(RetentionTuner.BASE, RetentionTuner.retentionFor(history(RetentionTuner.MIN_REVIEWS - 1, 10)), 1e-9)
        assertEquals(RetentionTuner.BASE, RetentionTuner.retentionFor(emptyList()), 1e-9)
    }

    @Test fun eleveQuiRetientCommePrevu_resteALaBase() {
        // 90 % prévus, 18 réussites sur 20 = 90 % réels
        assertEquals(RetentionTuner.BASE, RetentionTuner.retentionFor(history(20, 2)), 1e-9)
    }

    @Test fun eleveQuiRetientMieuxQuePrevu_neDescendJamaisSousLaBase() {
        assertEquals(RetentionTuner.BASE, RetentionTuner.retentionFor(history(40, 0)), 1e-9)
    }

    @Test fun eleveQuiOublieUnPeuPlus_cibleRelevee() {
        // 90 % prévus, 34 réussites sur 40 = 85 % réels : écart 0,05, moitié ajoutée
        assertEquals(0.975, RetentionTuner.retentionFor(history(40, 6)), 1e-9)
    }

    @Test fun eleveQuiOublieBeaucoup_cibleLimiteeAuPlafond() {
        assertEquals(RetentionTuner.MAX, RetentionTuner.retentionFor(history(30, 15)), 1e-9)
    }

    @Test fun premiersPassagesEtRepetitionsDuJourNeCompentPas() {
        // Premiers passages (prédit 0) et répétitions du jour (prédit 1) : tous ratés, mais sans signification
        val bruit = history(30, 30, predicted = 0.0) + history(30, 30, predicted = 1.0)
        assertEquals(RetentionTuner.BASE, RetentionTuner.retentionFor(bruit), 1e-9)
    }

    @Test fun cibleToujoursAccepteeParLeMoteur() {
        for (oublis in 0..30) {
            val retention = RetentionTuner.retentionFor(history(30, oublis))
            assertTrue(retention in RetentionTuner.BASE..RetentionTuner.MAX)
            FsrsParams(desiredRetention = retention) // ne doit pas lever d'exception
        }
    }

    // ----- Effet sur les intervalles -----

    private val utc = ZoneId.of("UTC")
    private val now = 1_800_000_000_000L

    @Test fun retentionPlusHaute_rapprocheLesRevisionsDUneCarteNeuve() {
        val card = CardProgressEntity(studentId = "eleve", flashcardId = "carte", dueDate = now)
        val standard = SrsEngine.previewIntervals(card, now, utc)
        val kalyno = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.BASE))
        for (i in standard.indices) assertTrue("note ${i + 1}", kalyno[i] <= standard[i])
        assertTrue("Trop facile : ${kalyno[3]} j contre ${standard[3]} j", kalyno[3] < standard[3])
        assertTrue("Su : ${kalyno[2]} j contre ${standard[2]} j", kalyno[2] < standard[2])
    }

    @Test fun retentionAuPlafond_rapprocheEncorePlus() {
        val card = CardProgressEntity(studentId = "eleve", flashcardId = "carte", dueDate = now)
        val base = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.BASE))
        val max = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.MAX))
        for (i in base.indices) assertTrue("note ${i + 1}", max[i] <= base[i])
        assertTrue(max[3] < base[3])
    }

    @Test fun lesIntervallesRestentOrdonnes() {
        val card = CardProgressEntity(studentId = "eleve", flashcardId = "carte", dueDate = now)
        val iv = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.MAX))
        assertEquals(1, iv[0])
        assertTrue(iv[1] < iv[2] && iv[2] < iv[3])
    }

    // ----- Dernier mois avant l'examen -----

    @Test fun cibleDeDepartMonteDansLeDernierMoisAvantLExamen() {
        assertEquals(RetentionTuner.EXAM_BASE, RetentionTuner.baseFor(30), 1e-9)
        assertEquals(RetentionTuner.EXAM_BASE, RetentionTuner.baseFor(0), 1e-9)
        assertEquals(RetentionTuner.BASE, RetentionTuner.baseFor(31), 1e-9)
        assertEquals(RetentionTuner.BASE, RetentionTuner.baseFor(-1), 1e-9)
        assertEquals(RetentionTuner.BASE, RetentionTuner.baseFor(null), 1e-9)
    }

    @Test fun examenProche_cibleExamSansHistorique() {
        assertEquals(RetentionTuner.EXAM_BASE, RetentionTuner.retentionFor(emptyList(), daysToExam = 10), 1e-9)
    }

    @Test fun examenProche_laCibleMonteEncoreSiLEleveOublie() {
        // 90 % prévus, 34 réussites sur 40 = 85 % réels : 97 % + 2,5 points dépasse le plafond, qui s'applique
        assertEquals(RetentionTuner.MAX, RetentionTuner.retentionFor(history(40, 6), daysToExam = 10), 1e-9)
        assertEquals(RetentionTuner.MAX, RetentionTuner.retentionFor(history(30, 15), daysToExam = 10), 1e-9)
    }

    @Test fun examenProche_pasDeTrouSousLaCibleExam() {
        assertEquals(RetentionTuner.EXAM_BASE, RetentionTuner.retentionFor(history(40, 0), daysToExam = 10), 1e-9)
    }

    @Test fun examenProche_rapprocheEncorePlusLesRevisions() {
        val card = CardProgressEntity(studentId = "eleve", flashcardId = "carte", dueDate = now)
        val base = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.BASE))
        val exam = SrsEngine.previewIntervals(card, now, utc, params = FsrsParams(desiredRetention = RetentionTuner.EXAM_BASE))
        for (i in base.indices) assertTrue("note ${i + 1}", exam[i] <= base[i])
        assertTrue(exam[3] < base[3])
    }
}
