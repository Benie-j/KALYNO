package ci.kalyno.app.ui.psy

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.Normalizer

/** Les deux formats de la préparation CAFOP-IA CIV. UNSUPPORTED : valeur de format que cette version ne sait pas jouer. */
internal enum class PsyFormat { APTITUDE, PERSONALITY, UNSUPPORTED }

/** Lit une valeur texte facultative : null si la clé est absente, JSON null ou vide. */
internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }

internal object PsyFormats {
    private val personality = setOf("personality", "personnalite", "questionnaire", "questionnaire_personnalite")
    private val aptitude = setOf("aptitude", "psychotechnique", "qcm")

    private fun normalize(raw: String?): String =
        Normalizer.normalize(raw.orEmpty().trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[\\s-]+"), "_")

    /** null quand aucun format n'est renseigné. */
    fun parse(raw: String?): PsyFormat? {
        val key = normalize(raw)
        return when {
            key.isEmpty() || key == "null" -> null
            key in personality -> PsyFormat.PERSONALITY
            key in aptitude -> PsyFormat.APTITUDE
            else -> PsyFormat.UNSUPPORTED
        }
    }

    /**
     * Test d'abord, catégorie ensuite. Sans aucun format renseigné, c'est un test d'aptitude :
     * c'est le seul format que le contrat API actuel (correct_index obligatoire) permet.
     */
    fun resolve(testFormat: String?, categoryFormat: String?): PsyFormat =
        parse(testFormat) ?: parse(categoryFormat) ?: PsyFormat.APTITUDE
}

internal class ScaleOption(val value: Int, val label: String)

internal class PersonalityQuestion(
    val id: String,
    val prompt: String,
    /** Dimension mesurée (persévérance, stress…), si la donnée la fournit. */
    val dimension: String?,
    /** Énoncé formulé à l'envers : l'échelle est inversée dans le bilan. */
    val reversed: Boolean,
    val scale: List<ScaleOption>
)

internal object PsyQuestions {
    /**
     * Échelle lue dans « scale » (liste de {value,label} ou de textes), sinon dans « choices »
     * (colonne déjà présente : l'ordre des propositions devient l'échelle). correct_index est ignoré.
     * Renvoie null si la question n'a pas d'échelle exploitable.
     */
    fun personality(q: JSONObject): PersonalityQuestion? {
        val id = q.text("id") ?: return null
        val scale = parseScale(q.optJSONArray("scale")) ?: parseScale(q.optJSONArray("choices")) ?: return null
        return PersonalityQuestion(
            id = id,
            prompt = q.optString("prompt").trim(),
            dimension = q.text("dimension"),
            reversed = q.optBoolean("reverse", false),
            scale = scale
        )
    }

    private fun parseScale(array: JSONArray?): List<ScaleOption>? {
        if (array == null || array.length() < 2) return null
        val options = ArrayList<ScaleOption>()
        for (i in 0 until array.length()) {
            val item = array.opt(i)
            val option = when (item) {
                is JSONObject -> {
                    val label = item.text("label") ?: item.text("text") ?: return null
                    val value = if (item.isNull("value")) i + 1 else item.optInt("value", i + 1)
                    ScaleOption(value, label)
                }
                is String -> ScaleOption(i + 1, item.trim().takeIf { it.isNotEmpty() } ?: return null)
                else -> return null
            }
            options += option
        }
        return options.takeIf { list -> list.map { it.value }.distinct().size == list.size }
    }
}

internal class PsySignedOutException(message: String) : IOException(message)

internal enum class PsyFailure { SIGNED_OUT, OFFLINE, OTHER }

internal fun classifyFailure(error: Throwable?): PsyFailure {
    var current = error
    var depth = 0
    while (current != null && depth < 5) {
        when (current) {
            is PsySignedOutException -> return PsyFailure.SIGNED_OUT
            is UnknownHostException, is ConnectException, is SocketTimeoutException -> return PsyFailure.OFFLINE
        }
        current = current.cause
        depth++
    }
    return PsyFailure.OTHER
}

internal fun failureMessage(failure: PsyFailure): String = when (failure) {
    PsyFailure.SIGNED_OUT -> "Connecte-toi pour accéder à la préparation CAFOP-IA CIV."
    PsyFailure.OFFLINE -> "Pas de connexion internet. Vérifie ton réseau puis réessaie."
    PsyFailure.OTHER -> "Chargement impossible pour le moment. Réessaie dans un instant."
}
