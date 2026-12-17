package ci.kalyno.app.ui.psy

internal enum class ExamStatus(val label: String) { VALIDATED("VALIDÉ"), NOT_VALIDATED("NON VALIDÉ") }

internal class ExamResult(
    /** Taux de cohérence, arrondi à l'entier inférieur : 89,9 % n'est jamais affiché 90 %. */
    val ratePercent: Int,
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
     * VALIDÉ seulement si le test est complet ET que le taux atteint le seuil ; un test incomplet n'est jamais validé.
     */
    fun grade(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>): ExamResult {
        val evaluation = ProfessorEvaluator.evaluate(statements, relations, answers)
        val respected = evaluation.checkedRelations - evaluation.violatedRelations
        val rate = if (evaluation.checkedRelations == 0) 100 else respected * 100 / evaluation.checkedRelations
        val answered = answers.count { it != null }
        val complete = statements.isNotEmpty() && answered == statements.size
        val status = if (complete && rate >= ExamRules.PASS_PERCENT) ExamStatus.VALIDATED else ExamStatus.NOT_VALIDATED
        return ExamResult(rate, status, complete, answered, statements.size, evaluation)
    }
}
