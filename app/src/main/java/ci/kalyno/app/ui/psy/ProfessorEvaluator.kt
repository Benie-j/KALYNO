package ci.kalyno.app.ui.psy

internal class ExamStatement(val id: String, val text: String)

/** Lien logique déclaré entre deux affirmations. Le professeur ne juge que ces liens : aucune déduction hasardeuse. */
internal enum class RelationType {
    /** a est la négation de b : elles ne peuvent être ni toutes deux vraies, ni toutes deux fausses. */
    NEGATION,
    /** a et b s'excluent : elles ne peuvent pas être toutes deux vraies. */
    EXCLUSIVE,
    /** a implique b : a vraie et b fausse est impossible. */
    IMPLICATION
}

internal data class Relation(val type: RelationType, val a: String, val b: String)

internal class Contradiction(val relation: Relation, val statementIds: List<String>, val explanation: String)

internal class Evaluation(val contradictions: List<Contradiction>, val checkedRelations: Int) {
    val violatedRelations: Int get() = contradictions.size
}

/**
 * Professeur évaluateur. Règle anti faux positif : une relation n'est examinée que si les DEUX affirmations
 * ont une réponse, et une contradiction n'est signalée que si les réponses violent logiquement la relation.
 */
internal object ProfessorEvaluator {
    fun evaluate(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>): Evaluation {
        require(answers.size == statements.size) { "Une réponse (ou null) est attendue pour chaque affirmation." }
        val index = statements.withIndex().associate { it.value.id to it.index }
        require(index.size == statements.size) { "Identifiants d'affirmations en double." }

        var checked = 0
        val found = ArrayList<Contradiction>()
        for (r in relations.distinct()) {
            val ia = index[r.a] ?: throw IllegalArgumentException("Affirmation inconnue : ${r.a}")
            val ib = index[r.b] ?: throw IllegalArgumentException("Affirmation inconnue : ${r.b}")
            require(ia != ib) { "Une relation doit lier deux affirmations différentes." }
            val va = answers[ia] ?: continue
            val vb = answers[ib] ?: continue
            checked++
            if (violates(r.type, va, vb)) {
                found += Contradiction(r, listOf(r.a, r.b), explain(r.type, statements[ia], va, statements[ib], vb))
            }
        }
        return Evaluation(found, checked)
    }

    private fun violates(type: RelationType, a: Boolean, b: Boolean) = when (type) {
        RelationType.NEGATION -> a == b
        RelationType.EXCLUSIVE -> a && b
        RelationType.IMPLICATION -> a && !b
    }

    private fun word(v: Boolean) = if (v) "Vrai" else "Faux"

    private fun explain(type: RelationType, sa: ExamStatement, va: Boolean, sb: ExamStatement, vb: Boolean): String {
        val given = "Tu as répondu ${word(va)} à « ${sa.text} » et ${word(vb)} à « ${sb.text} »"
        return when (type) {
            RelationType.NEGATION -> "$given, or ces deux affirmations sont opposées : l'une est vraie exactement quand l'autre est fausse."
            RelationType.EXCLUSIVE -> "$given, or ces deux affirmations s'excluent : elles ne peuvent pas être vraies en même temps."
            RelationType.IMPLICATION -> "$given, or la première entraîne la seconde : si elle est vraie, la seconde l'est aussi."
        }
    }
}
