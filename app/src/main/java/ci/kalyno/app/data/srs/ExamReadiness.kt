package ci.kalyno.app.data.srs

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Une carte du programme, avec ce que le moteur sait de la mémoire de l'élève (stabilité FSRS). */
data class ReadinessCard(
    val subjectId: String,
    val subjectName: String,
    /** Coefficient officiel de la matière à l'examen. */
    val coefficient: Float,
    val chapter: String,
    val stability: Double,
    val lastReviewedAt: Long?,
    val repetitions: Int,
    val intervalDays: Int
)

/**
 * Une matière du bilan : sa probabilité de réussite le jour J, sa couverture, son coefficient, la répartition de ses
 * cartes (solides, à consolider, jamais vues) et TOUS ses chapitres, du plus fragile au plus solide.
 */
data class SubjectReadiness(
    val subjectId: String,
    val name: String,
    val percent: Int,
    val coveragePercent: Int,
    val cards: Int,
    val coefficient: Float = 1f,
    val solid: Int = 0,
    val fragile: Int = 0,
    val unseen: Int = 0,
    val chapters: List<ChapterReadiness> = emptyList()
)

data class ChapterReadiness(
    val subjectName: String,
    val chapter: String,
    val percent: Int,
    val cards: Int,
    /** Cartes du chapitre déjà étudiées au moins une fois. */
    val seen: Int = 0
)

/**
 * Bilan de préparation à l'examen.
 *
 * @property percent probabilité moyenne de se souvenir **le jour de l'examen**, pondérée par les coefficients
 * @property coveragePercent part du programme déjà étudiée au moins une fois
 * @property cardsPerDay rythme conseillé (cartes à travailler par jour) pour atteindre [ExamReadiness.TARGET_PERCENT] %
 */
data class ExamReadinessReport(
    val percent: Int,
    val coveragePercent: Int,
    val subjects: List<SubjectReadiness>,
    val weakChapters: List<ChapterReadiness>,
    val cardsPerDay: Int,
    val daysLeft: Int,
    /** Cartes à plus de [ExamReadiness.TARGET_PERCENT] % le jour J. */
    val solidCards: Int = 0,
    /** Cartes étudiées mais sous l'objectif : à consolider. */
    val fragileCards: Int = 0,
    val unseenCards: Int = 0,
    val totalCards: Int = 0
)

/**
 * Score de préparation à l'examen, calculé avec la même courbe d'oubli FSRS que le reste de l'appli.
 *
 * Pour chaque carte, on prédit la probabilité de s'en souvenir à la date de l'examen : une carte jamais étudiée
 * vaut 0, une carte bien ancrée proche de 1. Les matières sont ensuite pondérées par leurs coefficients.
 * Pur Kotlin : testable sur JVM.
 */
object ExamReadiness {

    const val TARGET_PERCENT = 85
    private const val DAY_MS = 86_400_000L
    /** Les derniers jours servent à consolider : le rythme conseillé les exclut. */
    private const val BUFFER_DAYS = 2
    private const val MAX_WEAK_CHAPTERS = 3

    /** Probabilité de se souvenir de la carte à la date de l'examen (0 si elle n'a jamais été étudiée). */
    fun retrievabilityAtExam(card: ReadinessCard, now: Long, daysLeft: Int): Double {
        val last = card.lastReviewedAt ?: return 0.0
        val stability = when {
            card.stability > 0.0 -> card.stability
            // Carte créée avant FSRS : on reprend depuis son intervalle
            card.repetitions > 0 -> max(card.intervalDays, 1).toDouble()
            else -> return 0.0
        }
        val elapsedAtExam = max(0L, now - last) / DAY_MS.toDouble() + max(daysLeft, 0)
        return SrsEngine.retrievability(elapsedAtExam, stability)
    }

    fun report(cards: List<ReadinessCard>, now: Long, daysLeft: Int): ExamReadinessReport? {
        if (cards.isEmpty() || daysLeft < 0) return null
        val scored = cards.map { it to retrievabilityAtExam(it, now, daysLeft) }

        val subjects = scored.groupBy { it.first.subjectId }.map { (id, list) ->
            val first = list.first().first
            val chapters = list.groupBy { it.first.chapter }
                .map { (chapter, chapterCards) ->
                    ChapterReadiness(
                        subjectName = first.subjectName,
                        chapter = chapter,
                        percent = (chapterCards.map { it.second }.average() * 100).roundToInt(),
                        cards = chapterCards.size,
                        seen = chapterCards.count { it.first.lastReviewedAt != null }
                    )
                }
                .filter { it.chapter.isNotBlank() }
                .sortedWith(compareBy({ it.percent }, { -it.cards }, { it.chapter }))
            SubjectReadiness(
                subjectId = id,
                name = first.subjectName,
                percent = (list.map { it.second }.average() * 100).roundToInt(),
                coveragePercent = (list.count { it.first.lastReviewedAt != null } * 100.0 / list.size).roundToInt(),
                cards = list.size,
                coefficient = first.coefficient,
                solid = list.count { it.second * 100 >= TARGET_PERCENT },
                fragile = list.count { it.first.lastReviewedAt != null && it.second * 100 < TARGET_PERCENT },
                unseen = list.count { it.first.lastReviewedAt == null },
                chapters = chapters
            ) to first.coefficient
        }
        val totalCoefficient = subjects.sumOf { it.second.toDouble() }
        val overall = if (totalCoefficient > 0.0) {
            subjects.sumOf { it.first.percent * it.second.toDouble() } / totalCoefficient
        } else {
            subjects.map { it.first.percent }.average()
        }

        val chapters = scored.groupBy { it.first.subjectName to it.first.chapter }.map { (key, list) ->
            ChapterReadiness(
                subjectName = key.first,
                chapter = key.second,
                percent = (list.map { it.second }.average() * 100).roundToInt(),
                cards = list.size,
                seen = list.count { it.first.lastReviewedAt != null }
            )
        }.filter { it.chapter.isNotBlank() }
        // Un chapitre d'une seule carte dit peu de chose : on le garde seulement s'il n'y a pas mieux
        val reliable = chapters.filter { it.cards >= 2 }.ifEmpty { chapters }
        val weak = reliable
            .filter { it.percent < TARGET_PERCENT }
            .sortedWith(compareBy<ChapterReadiness>({ it.percent }, { -it.cards }, { it.chapter }))
            .take(MAX_WEAK_CHAPTERS)

        val toWork = scored.count { it.second * 100 < TARGET_PERCENT }
        val perDay = if (toWork == 0) 0 else ceil(toWork / max(daysLeft - BUFFER_DAYS, 1).toDouble()).toInt()

        return ExamReadinessReport(
            percent = overall.roundToInt().coerceIn(0, 100),
            coveragePercent = (scored.count { it.first.lastReviewedAt != null } * 100.0 / scored.size).roundToInt(),
            subjects = subjects.map { it.first }.sortedWith(compareBy({ it.percent }, { it.name })),
            weakChapters = weak,
            cardsPerDay = perDay,
            daysLeft = daysLeft,
            solidCards = scored.count { it.second * 100 >= TARGET_PERCENT },
            fragileCards = scored.count { it.first.lastReviewedAt != null && it.second * 100 < TARGET_PERCENT },
            unseenCards = scored.count { it.first.lastReviewedAt == null },
            totalCards = scored.size
        )
    }
}
