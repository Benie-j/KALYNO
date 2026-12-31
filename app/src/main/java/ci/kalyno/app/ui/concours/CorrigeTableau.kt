package ci.kalyno.app.ui.concours

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.roundToInt

typealias Grille = List<List<String>>

/** Résultat : cases du candidat justes / fausses (ligne, colonne) et part des cases attendues trouvées. */
data class CorrectionTableau(val justes: Set<Pair<Int, Int>>, val fausses: Set<Pair<Int, Int>>, val part: Double) {
    /** Points arrondis au quart. */
    fun points(max: Double) = (part * max * 4).roundToInt() / 4.0
}

private fun cle(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"), "")
    .replace(Regex("\\(.*?\\)"), "")
    .split(Regex("[^a-z0-9]+"))
    .joinToString("") { it.removeSuffix("s") }

private fun nombre(s: String): Double? {
    val t = s.replace(" ", "").replace(',', '.').removeSuffix("%")
    val v = if ('/' in t) {
        val haut = t.substringBefore('/').toDoubleOrNull()
        val bas = t.substringAfter('/').toDoubleOrNull()
        if (haut == null || bas == null || bas == 0.0) null else haut / bas
    } else t.toDoubleOrNull()
    return if (v != null && s.trim().endsWith("%")) v / 100 else v
}

private fun egal(attendu: String, saisi: String, frequence: Boolean): Boolean {
    val a = nombre(attendu) ?: return cle(attendu) == cle(saisi)
    val b = nombre(saisi) ?: return false
    // Une fréquence peut être écrite en pourcentage sans le signe %.
    return abs(a - b) < 0.0006 || (frequence && a <= 1 && abs(a - b / 100) < 0.0006)
}

private fun transposer(g: Grille): Grille {
    val n = g.maxOfOrNull { it.size } ?: 0
    return List(n) { c -> g.map { it.getOrElse(c) { "" } } }
}

/**
 * [attendu] : première ligne = en-têtes (« Note|Notes », 5, 7…), puis une ligne par grandeur.
 * La première case d'une ligne liste les libellés acceptés, séparés par |.
 */
private fun corriger(attendu: Grille, saisi: Grille): CorrectionTableau {
    val justes = mutableSetOf<Pair<Int, Int>>()
    val fausses = mutableSetOf<Pair<Int, Int>>()
    var total = 0
    fun ligne(noms: String): Int {
        val acceptes = noms.split("|").map(::cle)
        return saisi.indexOfFirst { l -> l.firstOrNull()?.let { cle(it) in acceptes } == true }
    }
    val entete = attendu.first()
    val h = ligne(entete[0])
    attendu.drop(1).forEach { att ->
        val r = ligne(att[0])
        val frequence = att[0].split("|").any { cle(it).startsWith("frequence") }
        for (j in 1 until entete.size) {
            total++
            if (h < 0 || r < 0) continue
            val c = (1 until saisi[h].size).firstOrNull { egal(entete[j], saisi[h][it], false) } ?: continue
            val valeur = saisi[r].getOrElse(c) { "" }
            if (egal(att.getOrElse(j) { "" }, valeur, frequence)) {
                justes += r to c
            } else if (valeur.isNotBlank()) fausses += r to c
        }
    }
    return CorrectionTableau(justes, fausses, if (total == 0) 0.0 else justes.size.toDouble() / total)
}

/** Accepte le tableau présenté en lignes ou en colonnes. */
fun corrigerTableau(attendu: Grille, saisi: Grille): CorrectionTableau {
    if (attendu.size < 2 || saisi.isEmpty()) return CorrectionTableau(emptySet(), emptySet(), 0.0)
    val direct = corriger(attendu, saisi)
    val tourne = corriger(attendu, transposer(saisi))
    if (direct.part >= tourne.part) return direct
    fun Set<Pair<Int, Int>>.retourner() = map { it.second to it.first }.toSet()
    return CorrectionTableau(tourne.justes.retourner(), tourne.fausses.retourner(), tourne.part)
}
