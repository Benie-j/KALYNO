package ci.kalyno.app.ui.psy

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Le test tel que la base le décrit : titre, consigne, durée, seuil, affirmations (psy_questions) et liens logiques
 * (psy_coherence_relations). Rien de tout cela n'est écrit dans l'application.
 */
internal class ExamDefinition(
    val testId: String,
    val title: String,
    val instructions: String,
    val durationMs: Long,
    val passPercent: Int,
    val statements: List<ExamStatement>,
    val relations: List<Relation>
) {
    init {
        require(testId.isNotBlank()) { "Identifiant de test manquant." }
        require(durationMs > 0) { "Durée invalide." }
        require(passPercent in 1..100) { "Seuil de validation invalide." }
        require(statements.isNotEmpty()) { "Le test n'a aucune affirmation." }
        require(relations.isNotEmpty()) { "Le test n'a aucun lien logique : la cohérence ne pourrait pas être évaluée." }
        // Vérifie que chaque lien désigne deux affirmations connues et distinctes (lève une exception sinon).
        ProfessorEvaluator.evaluate(statements, relations, List(statements.size) { null })
    }

    val durationMinutes: Int get() = (durationMs / 60_000L).toInt()
}

internal object ExamDefinitions {
    private val types = mapOf(
        "negation" to RelationType.NEGATION,
        "exclusive" to RelationType.EXCLUSIVE,
        "implication" to RelationType.IMPLICATION
    )

    private fun text(row: Map<String, Any?>, key: String): String? = (row[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    private fun number(row: Map<String, Any?>, key: String): Long? = (row[key] as? Number)?.toLong()

    /**
     * Construit la définition à partir des lignes renvoyées par Supabase.
     * Toute anomalie lève IllegalArgumentException : mieux vaut ne pas proposer le test qu'en juger un mal décrit.
     */
    fun fromRows(test: Map<String, Any?>, questions: List<Map<String, Any?>>, relations: List<Map<String, Any?>>): ExamDefinition {
        val seconds = number(test, "time_limit_seconds") ?: throw IllegalArgumentException("Durée manquante.")
        val ordered = questions.sortedWith(compareBy({ number(it, "position") ?: 0L }, { text(it, "id") ?: "" }))
        return ExamDefinition(
            testId = text(test, "id") ?: throw IllegalArgumentException("Identifiant de test manquant."),
            title = text(test, "title") ?: "Test de cohérence",
            instructions = text(test, "instructions").orEmpty(),
            durationMs = seconds * 1000L,
            passPercent = number(test, "pass_percent")?.toInt() ?: ExamRules.DEFAULT_PASS_PERCENT,
            statements = ordered.map {
                ExamStatement(
                    text(it, "id") ?: throw IllegalArgumentException("Question sans identifiant."),
                    text(it, "prompt") ?: throw IllegalArgumentException("Question sans énoncé.")
                )
            },
            relations = relations.map {
                Relation(
                    types[text(it, "relation_type")] ?: throw IllegalArgumentException("Type de lien inconnu : ${it["relation_type"]}"),
                    text(it, "a_question_id") ?: throw IllegalArgumentException("Lien sans première affirmation."),
                    text(it, "b_question_id") ?: throw IllegalArgumentException("Lien sans seconde affirmation.")
                )
            }
        )
    }
}

/** Copie locale de la définition (hors connexion, et figée pour un test en cours). Format texte, une ligne par élément. */
internal object ExamDefinitionCodec {
    private const val VERSION = "v1"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    fun encode(d: ExamDefinition): String {
        val head = listOf(VERSION, enc(d.testId), enc(d.title), enc(d.instructions), d.durationMs, d.passPercent).joinToString("|")
        val statements = d.statements.map { "S|${enc(it.id)}|${enc(it.text)}" }
        val relations = d.relations.map { "R|${it.type.name}|${enc(it.a)}|${enc(it.b)}" }
        return (listOf(head) + statements + relations).joinToString("\n")
    }

    /** Null si le texte est absent, abîmé ou ne décrit pas un test valide. */
    fun decode(raw: String?): ExamDefinition? {
        if (raw.isNullOrBlank()) return null
        return try {
            val lines = raw.split("\n")
            val head = lines.first().split("|")
            if (head.size != 6 || head[0] != VERSION) return null
            val statements = ArrayList<ExamStatement>()
            val relations = ArrayList<Relation>()
            for (line in lines.drop(1)) {
                val p = line.split("|")
                when (p.firstOrNull()) {
                    "S" -> statements += ExamStatement(dec(p[1]), dec(p[2]))
                    "R" -> relations += Relation(RelationType.valueOf(p[1]), dec(p[2]), dec(p[3]))
                    else -> return null
                }
            }
            ExamDefinition(dec(head[1]), dec(head[2]), dec(head[3]), head[4].toLong(), head[5].toInt(), statements, relations)
        } catch (e: RuntimeException) {
            null
        }
    }
}
