package ci.kalyno.app.data.srs

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Une révision des 14 derniers jours, avec la matière de la carte. */
data class WeeklyReviewRow(
    val reviewedAt: Long,
    val rating: ReviewRating,
    val subjectName: String
)

/** Activité de la semaine pour une matière. */
data class WeeklySubject(val name: String, val reviews: Int, val successPercent: Int)

/**
 * Bilan des 7 derniers jours (aujourd'hui inclus), avec tout le détail : jour par jour, par matière, par note,
 * et la comparaison avec les 7 jours précédents.
 *
 * @property days sept jours, du plus ancien à aujourd'hui : vrai si l'élève a révisé ce jour-là
 * @property dayInitials initiale française de chaque jour (L, M, M, J, V, S, D), dans le même ordre
 * @property dates la date de chacun des sept jours
 * @property dayReviews nombre de révisions de chaque jour
 * @property daySuccessPercent réussite de chaque jour ; null si rien n'a été révisé ce jour-là
 * @property bestDayIndex jour le plus actif (le plus récent en cas d'égalité) ; null sans révision
 * @property ratingCounts révisions par note : oubli, hésitation, su, trop facile
 * @property estimatedMinutes temps estimé (environ 50 secondes par carte), jamais mesuré
 */
data class WeeklyReport(
    val days: List<Boolean>,
    val dayInitials: List<String>,
    val daysStudied: Int,
    val reviews: Int,
    val successPercent: Int,
    val topSubject: String?,
    val dates: List<LocalDate> = emptyList(),
    val dayReviews: List<Int> = emptyList(),
    val daySuccessPercent: List<Int?> = emptyList(),
    val bestDayIndex: Int? = null,
    val subjects: List<WeeklySubject> = emptyList(),
    val ratingCounts: List<Int> = listOf(0, 0, 0, 0),
    val estimatedMinutes: Int = 0,
    val previousReviews: Int = 0,
    val previousDaysStudied: Int = 0,
    val previousSuccessPercent: Int = 0
)

object WeeklyReports {

    private val INITIALS = listOf("L", "M", "M", "J", "V", "S", "D")
    private const val SECONDS_PER_CARD = 50

    private fun percent(success: Int, total: Int) = if (total == 0) 0 else (success * 100.0 / total).roundToInt()

    fun compute(rows: List<WeeklyReviewRow>, now: Long, zone: ZoneId = ZoneId.systemDefault()): WeeklyReport {
        val today = SrsEngine.dateOf(now, zone)
        val dates: List<LocalDate> = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val previousDates: Set<LocalDate> = (13 downTo 7).map { today.minusDays(it.toLong()) }.toSet()

        val inWeek = rows.filter { SrsEngine.dateOf(it.reviewedAt, zone) in dates }
        val previous = rows.filter { SrsEngine.dateOf(it.reviewedAt, zone) in previousDates }
        val byDate = inWeek.groupBy { SrsEngine.dateOf(it.reviewedAt, zone) }

        val dayReviews = dates.map { byDate[it]?.size ?: 0 }
        val daySuccess = dates.map { d ->
            byDate[d]?.let { list -> percent(list.count { it.rating != ReviewRating.OUBLIE }, list.size) }
        }
        val best = dayReviews.withIndex().filter { it.value > 0 }
            .maxWithOrNull(compareBy({ it.value }, { it.index }))?.index

        return WeeklyReport(
            days = dates.map { (byDate[it]?.size ?: 0) > 0 },
            dayInitials = dates.map { INITIALS[it.dayOfWeek.value - 1] },
            daysStudied = dayReviews.count { it > 0 },
            reviews = inWeek.size,
            successPercent = percent(inWeek.count { it.rating != ReviewRating.OUBLIE }, inWeek.size),
            topSubject = inWeek.groupingBy { it.subjectName }.eachCount()
                .maxWithOrNull(compareBy({ it.value }, { it.key }))?.key,
            dates = dates,
            dayReviews = dayReviews,
            daySuccessPercent = daySuccess,
            bestDayIndex = best,
            subjects = inWeek.groupBy { it.subjectName }.map { (name, list) ->
                WeeklySubject(name, list.size, percent(list.count { it.rating != ReviewRating.OUBLIE }, list.size))
            }.sortedWith(compareBy({ -it.reviews }, { it.name })),
            ratingCounts = listOf(
                inWeek.count { it.rating == ReviewRating.OUBLIE },
                inWeek.count { it.rating == ReviewRating.HESITE },
                inWeek.count { it.rating == ReviewRating.SU },
                inWeek.count { it.rating == ReviewRating.TROP_FACILE }
            ),
            estimatedMinutes = (inWeek.size * SECONDS_PER_CARD / 60.0).roundToInt(),
            previousReviews = previous.size,
            previousDaysStudied = previous.map { SrsEngine.dateOf(it.reviewedAt, zone) }.toSet().size,
            previousSuccessPercent = percent(previous.count { it.rating != ReviewRating.OUBLIE }, previous.size)
        )
    }
}
