package ci.kalyno.app.ui.psy

internal class AptitudeScore(val score: Double, val max: Double, val correct: Int, val total: Int) {
    val percent: Int get() = if (max > 0) (score * 100 / max).toInt() else 0
}

internal class DimensionResult(val name: String, val ratio: Float, val items: Int)

/** Bilan descriptif : une intensité par dimension, jamais une note de réussite. */
internal class PersonalityProfile(val dimensions: List<DimensionResult>)

internal object PsyScoring {
    /** Barème fourni par les données : chaque question rapporte ses points si la réponse est la bonne. */
    fun aptitude(answers: List<Int>, correctIndexes: List<Int>, points: List<Double>): AptitudeScore {
        val total = correctIndexes.size
        val right = (0 until total).filter { answers.getOrElse(it) { -1 } == correctIndexes[it] }
        return AptitudeScore(
            score = right.sumOf { points[it] },
            max = points.take(total).sum(),
            correct = right.size,
            total = total
        )
    }

    fun stars(percent: Int): Int = if (percent >= 80) 3 else if (percent >= 50) 2 else if (percent >= 20) 1 else 0

    /**
     * Intensité moyenne par dimension, de 0 à 1. Null (donc aucun bilan) si une question n'a pas de dimension,
     * si une réponse manque ou si une échelle est dégénérée : on n'invente pas un profil.
     */
    fun profile(questions: List<PersonalityQuestion>, answers: List<Int>): PersonalityProfile? {
        if (questions.isEmpty() || answers.size != questions.size) return null
        if (questions.any { it.dimension == null }) return null
        val byDimension = LinkedHashMap<String, MutableList<Float>>()
        questions.forEachIndexed { i, q ->
            val picked = q.scale.getOrNull(answers[i]) ?: return null
            val low = q.scale.minOf { it.value }
            val high = q.scale.maxOf { it.value }
            if (high == low) return null
            val value = if (q.reversed) low + high - picked.value else picked.value
            byDimension.getOrPut(q.dimension!!) { mutableListOf() } += (value - low).toFloat() / (high - low)
        }
        return PersonalityProfile(byDimension.map { (name, ratios) -> DimensionResult(name, ratios.average().toFloat(), ratios.size) })
    }

    fun intensityLabel(ratio: Float): String = when {
        ratio < 1f / 3f -> "Peu marquée"
        ratio < 2f / 3f -> "Intermédiaire"
        else -> "Très marquée"
    }

    /** Réponses gardées sur le téléphone : indices séparés par des virgules, -1 = sans réponse. */
    fun encodeAnswers(answers: List<Int>): String = answers.joinToString(",")

    fun restoreAnswers(raw: String?, questions: List<PersonalityQuestion>): List<Int> {
        val empty = List(questions.size) { -1 }
        val parts = raw?.split(",")?.map { it.trim().toIntOrNull() } ?: return empty
        if (parts.size != questions.size || parts.any { it == null }) return empty
        return parts.mapIndexed { i, v -> if (v!! in questions[i].scale.indices) v else -1 }
    }
}
