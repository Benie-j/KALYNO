package ci.kalyno.app.data.srs

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Une révision des 7 derniers jours, avec la matière de la carte. */
data class WeeklyReviewRow(
    val reviewedAt: Long,
    val rating: ReviewRating,
    val subjectName: String
)

/**
 * Bilan des 7 derniers jours (aujourd'hui inclus), à montrer à l'élève et à partager.
 *
 * @property days sept jours, du plus ancien à aujourd'hui : vrai si l'élève a révisé ce jour-là
 * @property dayInitials initiale française de chaque jour (L, M, M, J, V, S, D), dans le même ordre
 */
data class WeeklyReport(
    val days: List<Boolean>,
    val dayInitials: List<String>,
    val daysStudied: Int,
    val reviews: Int,
    val successPercent: Int,
    val topSubject: String?
)

object WeeklyReports {

    private val INITIALS = listOf("L", "M", "M", "J", "V", "S", "D")

    fun compute(rows: List<WeeklyReviewRow>, now: Long, zone: ZoneId = ZoneId.systemDefault()): WeeklyReport {
        val today = SrsEngine.dateOf(now, zone)
        val dates: List<LocalDate> = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val inWeek = rows.filter { SrsEngine.dateOf(it.reviewedAt, zone) in dates }
        val studied = inWeek.map { SrsEngine.dateOf(it.reviewedAt, zone) }.toSet()
        val success = inWeek.count { it.rating != ReviewRating.OUBLIE }
        return WeeklyReport(
            days = dates.map { it in studied },
            dayInitials = dates.map { INITIALS[it.dayOfWeek.value - 1] },
            daysStudied = dates.count { it in studied },
            reviews = inWeek.size,
            successPercent = if (inWeek.isEmpty()) 0 else (success * 100.0 / inWeek.size).roundToInt(),
            topSubject = inWeek.groupingBy { it.subjectName }.eachCount()
                .maxWithOrNull(compareBy({ it.value }, { it.key }))?.key
        )
    }
}
