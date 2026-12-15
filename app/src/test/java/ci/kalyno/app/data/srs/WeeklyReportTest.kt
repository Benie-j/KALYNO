package ci.kalyno.app.data.srs

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeeklyReportTest {

    private val utc = ZoneId.of("UTC")
    private val day = 86_400_000L
    // 2023-11-14 22:13 UTC (un mardi)
    private val now = 1_700_000_000_000L

    private fun row(daysAgo: Int, rating: ReviewRating = ReviewRating.SU, subject: String = "Maths") =
        WeeklyReviewRow(now - daysAgo * day, rating, subject)

    @Test fun semaineVide() {
        val r = WeeklyReports.compute(emptyList(), now, utc)
        assertEquals(0, r.daysStudied)
        assertEquals(0, r.reviews)
        assertEquals(0, r.successPercent)
        assertNull(r.topSubject)
        assertEquals(7, r.days.size)
    }

    @Test fun compteLesJoursDistinctsEtLesRevisions() {
        val r = WeeklyReports.compute(listOf(row(0), row(0), row(2), row(5)), now, utc)
        assertEquals(3, r.daysStudied)
        assertEquals(4, r.reviews)
        // du plus ancien (J-6) à aujourd'hui : J-5 et J-2 et aujourd'hui sont actifs
        assertEquals(listOf(false, true, false, false, true, false, true), r.days)
    }

    @Test fun ignoreCeQuiDepasseLesSeptJours() {
        val r = WeeklyReports.compute(listOf(row(0), row(7), row(30)), now, utc)
        assertEquals(1, r.reviews)
    }

    @Test fun tauxDeReussiteEtMatierePrincipale() {
        val rows = listOf(
            row(0, ReviewRating.SU, "Maths"), row(0, ReviewRating.OUBLIE, "Maths"),
            row(1, ReviewRating.HESITE, "Français"), row(1, ReviewRating.TROP_FACILE, "Maths")
        )
        val r = WeeklyReports.compute(rows, now, utc)
        assertEquals(75, r.successPercent)
        assertEquals("Maths", r.topSubject)
    }

    @Test fun initialesDansLOrdreDesJours() {
        // mardi aujourd'hui : mercredi, jeudi, vendredi, samedi, dimanche, lundi, mardi
        assertEquals(listOf("M", "J", "V", "S", "D", "L", "M"), WeeklyReports.compute(emptyList(), now, utc).dayInitials)
    }

    @Test fun detailJourParJour() {
        val rows = listOf(
            row(0, ReviewRating.SU), row(0, ReviewRating.OUBLIE), row(0, ReviewRating.SU), row(0, ReviewRating.SU),
            row(2, ReviewRating.HESITE), row(2, ReviewRating.SU)
        )
        val r = WeeklyReports.compute(rows, now, utc)
        assertEquals(listOf(0, 0, 0, 0, 2, 0, 4), r.dayReviews)
        assertEquals(listOf(null, null, null, null, 100, null, 75), r.daySuccessPercent)
        assertEquals(6, r.bestDayIndex)
        assertEquals(7, r.dates.size)
    }

    @Test fun repartitionParNoteEtParMatiere() {
        val rows = listOf(
            row(0, ReviewRating.OUBLIE, "Maths"), row(0, ReviewRating.TROP_FACILE, "Maths"),
            row(1, ReviewRating.SU, "Français"), row(1, ReviewRating.HESITE, "Maths")
        )
        val r = WeeklyReports.compute(rows, now, utc)
        assertEquals(listOf(1, 1, 1, 1), r.ratingCounts)
        assertEquals(listOf("Maths", "Français"), r.subjects.map { it.name })
        assertEquals(3, r.subjects.first().reviews)
        assertEquals(67, r.subjects.first().successPercent)
        assertEquals(100, r.subjects.last().successPercent)
    }

    @Test fun comparaisonAvecLaSemainePrecedente() {
        val rows = listOf(row(0), row(1), row(8), row(9), row(9), row(12, ReviewRating.OUBLIE), row(20))
        val r = WeeklyReports.compute(rows, now, utc)
        assertEquals(2, r.reviews)
        assertEquals(4, r.previousReviews)
        assertEquals(3, r.previousDaysStudied)
        assertEquals(75, r.previousSuccessPercent)
    }

    @Test fun tempsEstimeSurCinquanteSecondesParCarte() {
        val rows = List(12) { row(0) }
        assertEquals(10, WeeklyReports.compute(rows, now, utc).estimatedMinutes)
    }
}
