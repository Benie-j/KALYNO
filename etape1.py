from pathlib import Path

CHEMIN = Path("app/src/main/java/ci/kalyno/app/data/SupabaseLearningRepository.kt")
s = CHEMIN.read_text(encoding="utf-8")

if "parseVectorFigureRows" in s:
    raise SystemExit("Étape 1 déjà appliquée : rien à faire.")

def remplacer(texte, ancien, nouveau, nom):
    if texte.count(ancien) != 1:
        raise SystemExit(f"STOP ({nom}) : code attendu introuvable ou en double. Rien n'a été modifié.")
    return texte.replace(ancien, nouveau)

# 1) Modèle : image (bucket + chemin) OU tracé vectoriel (vectorSpec)
s = remplacer(s,
"""data class LearningFigure(
    val id: String,
    val bucket: String,
    val storagePath: String,
""",
"""data class LearningFigure(
    val id: String,
    val bucket: String = "",
    val storagePath: String = "",
""", "modèle (constructeur)")

s = remplacer(s,
"""    val placementIds: Set<String> = emptySet()
)
""",
"""    val placementIds: Set<String> = emptySet(),
    /**
     * Figure vectorielle (schéma tracé dans le PDF) : JSON `{v:1, w, h, shapes:[...]}` de `capsule_vector_figures_v`.
     * Si renseigné, la figure se dessine (Canvas) ; [bucket] et [storagePath] restent alors vides.
     */
    val vectorSpec: String? = null
) {
    val isVector: Boolean get() = vectorSpec != null
}
""", "modèle (champ vectorSpec)")

# 2) Lecture des lignes de la vue capsule_vector_figures_v
s = remplacer(s,
"""/**
 * Ajoute à chaque figure l'identifiant de ses placements""",
"""/**
 * Lit les lignes de la vue `capsule_vector_figures_v` (figures vectorielles du cours) et les range par capsule,
 * dans l'ordre d'affichage. Les lignes sans identifiant, sans capsule ou sans tracé sont ignorées.
 * Le `spec` reste du JSON brut : il n'est interprété qu'à l'affichage.
 */
internal fun parseVectorFigureRows(rows: JSONArray): Map<String, List<LearningFigure>> {
    fun JSONObject.text(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    val result = LinkedHashMap<String, MutableList<LearningFigure>>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val capsuleId = row.text("capsule_id") ?: continue
        val figureId = row.text("figure_id") ?: continue
        val spec = row.optJSONObject("spec") ?: continue
        if ((spec.optJSONArray("shapes")?.length() ?: 0) == 0) continue
        val ratio = row.optDouble("aspect_ratio", Double.NaN)
        result.getOrPut(capsuleId) { mutableListOf() }.add(
            LearningFigure(
                id = figureId,
                aspectRatio = if (ratio.isNaN() || ratio <= 0.0) null else ratio.toFloat(),
                description = row.text("label"),
                order = row.optInt("display_order", i),
                vectorSpec = spec.toString()
            )
        )
    }
    return result.mapValues { (_, list) -> list.sortedBy { it.order } }
}

/**
 * Ajoute à chaque figure l'identifiant de ses placements""", "parseVectorFigureRows")

# 3) Requête vers la vue (pas encore appelée : branchée à l'étape 4)
s = remplacer(s,
"""    /** Faux dès qu'on sait que la vue `capsule_figure_placements_v` n'existe pas (404) ou n'est pas migrée (400). */""",
"""    /** Faux dès qu'on sait que la vue `capsule_vector_figures_v` n'existe pas (404) ou n'est pas migrée (400). */
    @Volatile
    private var vectorFiguresSupported = true

    /**
     * Figures vectorielles des blocs d'une leçon, en une seule requête. Facultatif : toute erreur donne « aucune figure ».
     * Pas encore appelée : elle est branchée dans loadFigures à l'étape 4 du correctif.
     */
    @Suppress("unused")
    private fun loadVectorFigures(capsuleIds: List<String>): Map<String, List<LearningFigure>> {
        if (!vectorFiguresSupported || capsuleIds.isEmpty()) return emptyMap()
        return try {
            parseVectorFigureRows(
                getArray(
                    "capsule_vector_figures_v?select=capsule_id,figure_id,label,spec,aspect_ratio,display_order" +
                        "&capsule_id=in.(${capsuleIds.joinToString(",")})&order=capsule_id.asc,display_order.asc"
                )
            )
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (e is IOException && (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400"))) {
                vectorFiguresSupported = false
            }
            emptyMap()
        }
    }

    /** Faux dès qu'on sait que la vue `capsule_figure_placements_v` n'existe pas (404) ou n'est pas migrée (400). */""", "loadVectorFigures")

CHEMIN.write_text(s, encoding="utf-8")
print("Étape 1 appliquée : modèle + lecture des figures vectorielles.")
