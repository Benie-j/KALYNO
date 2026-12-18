package ci.kalyno.app.ui.psy

internal enum class ExamStatus(val label: String) { VALIDATED("VALIDÉ"), NOT_VALIDATED("NON VALIDÉ") }

internal class ExamResult(
    /** Taux de cohérence, arrondi à l'entier inférieur : 89,9 % n'est jamais affiché 90 %. */
    val ratePercent: Int,
    /** Seuil appliqué (celui du test en base). */
    val passPercent: Int,
    val status: ExamStatus,
    val complete: Boolean,
    val answered: Int,
    val total: Int,
    val evaluation: Evaluation
)

internal object ExamGrader {
    /**
     * Taux de cohérence = relations respectées / relations examinées (celles dont les deux réponses existent).
     * Sans relation examinable, aucune contradiction n'existe : 100 %.
     * VALIDÉ seulement si le test est complet ET que le taux atteint le seuil du test (psy_tests.pass_percent) ; un test incomplet n'est jamais validé.
     */
    fun grade(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>, passPercent: Int): ExamResult {
        val evaluation = ProfessorEvaluator.evaluate(statements, relations, answers)
        val respected = evaluation.checkedRelations - evaluation.violatedRelations
        val rate = if (evaluation.checkedRelations == 0) 100 else respected * 100 / evaluation.checkedRelations
        val answered = answers.count { it != null }
        val complete = statements.isNotEmpty() && answered == statements.size
        val status = if (complete && rate >= passPercent) ExamStatus.VALIDATED else ExamStatus.NOT_VALIDATED
        return ExamResult(rate, passPercent, status, complete, answered, statements.size, evaluation)
    }
}

/** Note les réponses avec le seuil que la base fixe pour ce test. */
internal fun ExamDefinition.grade(answers: List<Boolean?>): ExamResult =
    ExamGrader.grade(statements, relations, answers, passPercent)
