package ci.kalyno.app.data.dashboard

import ci.kalyno.app.data.srs.SubjectCardRow

/** Avancement d'une matière : cartes du programme, déjà étudiées et maîtrisées. */
data class SubjectProgress(val name: String, val total: Int, val studied: Int, val mastered: Int)

/** Calcul pur, testable sans Android. */
object SubjectProgressCalculator {
    /** [published] null (hors ligne) : on garde toutes les cartes connues sur le téléphone. */
    fun compute(
        rows: List<SubjectCardRow>,
        published: Set<String>?,
        studied: Set<String>,
        mastered: Set<String>
    ): List<SubjectProgress> =
        rows.filter { published == null || it.cardId in published }
            .groupBy { it.subjectName }
            .map { (name, cards) ->
                SubjectProgress(
                    name = name,
                    total = cards.size,
                    studied = cards.count { it.cardId in studied },
                    mastered = cards.count { it.cardId in mastered }
                )
            }
            .sortedBy { it.name.lowercase() }
}
