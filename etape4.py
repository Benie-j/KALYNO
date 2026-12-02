from pathlib import Path

CHEMIN = Path("app/src/main/java/ci/kalyno/app/data/SupabaseLearningRepository.kt")
s = CHEMIN.read_text(encoding="utf-8")

if "loadImageFigures" in s:
    raise SystemExit("Étape 4 déjà appliquée : rien à faire.")
if "parseVectorFigureRows" not in s:
    raise SystemExit("STOP : l'étape 1 n'est pas appliquée. Rien n'a été modifié.")

def remplacer(texte, ancien, nouveau, nom):
    if texte.count(ancien) != 1:
        raise SystemExit(f"STOP ({nom}) : code attendu introuvable ou en double. Rien n'a été modifié.")
    return texte.replace(ancien, nouveau)

# 1) loadFigures = images + figures vectorielles (deux requêtes indépendantes)
s = remplacer(s,
"""    /**
     * Figures des blocs d'une leçon, en une seule requête. Facultatif : toute erreur donne « aucune figure »,
     * la leçon s'affiche quand même (le texte ne dépend jamais des figures).
     */
    private fun loadFigures(capsuleIds: List<String>): Map<String, List<LearningFigure>> {""",
"""    /**
     * Toutes les figures des blocs d'une leçon : images, puis figures vectorielles, par capsule.
     * Les deux lectures sont indépendantes : si l'une échoue, l'autre s'affiche quand même.
     */
    private fun loadFigures(capsuleIds: List<String>): Map<String, List<LearningFigure>> {
        val images = loadImageFigures(capsuleIds)
        val vectors = loadVectorFigures(capsuleIds)
        if (vectors.isEmpty()) return images
        if (images.isEmpty()) return vectors
        return (images.keys + vectors.keys).associateWith { id -> images[id].orEmpty() + vectors[id].orEmpty() }
    }

    /**
     * Images des blocs d'une leçon, en une seule requête. Facultatif : toute erreur donne « aucune figure »,
     * la leçon s'affiche quand même (le texte ne dépend jamais des figures).
     */
    private fun loadImageFigures(capsuleIds: List<String>): Map<String, List<LearningFigure>> {""", "loadFigures")

# 2) La requête vectorielle est désormais utilisée
s = remplacer(s,
"""     * Pas encore appelée : elle est branchée dans loadFigures à l'étape 4 du correctif.
     */
    @Suppress("unused")
""",
"""     */
""", "loadVectorFigures (doc)")

CHEMIN.write_text(s, encoding="utf-8")
print("Étape 4 appliquée : les figures vectorielles sont chargées avec les leçons.")
