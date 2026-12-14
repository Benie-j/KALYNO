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
}
