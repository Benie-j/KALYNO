package ci.kalyno.app.ui.explorer

import ci.kalyno.app.data.LearningFigure

/**
 * Repères de figures dans le texte d'un bloc : `[[figure:<id>]]`.
 *
 * Le repère dit OÙ afficher la figure, l'identifiant dit LAQUELLE : identifiant du placement (écrit par
 * kalyno-figures) ou de la figure. L'app ne fait confiance à aucun repère : un identifiant inconnu est ignoré (jamais affiché tel quel), un doublon ne s'affiche
 * qu'une fois, et toute figure du bloc sans repère reste affichée sous le texte, comme avant.
 */
internal val FIGURE_MARKER = Regex("""\[\[\s*figure\s*:\s*([^\]\s]+?)\s*]]""", RegexOption.IGNORE_CASE)

/** Repère seul dans un paragraphe HTML (`<p>[[figure:x]]</p>`) : on retire l'enveloppe pour couper proprement. */
private val LONE_MARKER_IN_TAG = Regex("""<(p|div)[^>]*>\s*(\[\[[^\]]*]])\s*</\1>""", RegexOption.IGNORE_CASE)
private val HTML_TAG = Regex("<[^>]*>")

sealed interface BodyPiece {
    data class Paragraph(val text: String) : BodyPiece
    data class Figure(val figure: LearningFigure) : BodyPiece
}

/** [pieces] : texte et figures dans l'ordre voulu ; [trailingFigures] : figures sans repère, à afficher à la fin. */
data class BodyLayout(val pieces: List<BodyPiece>, val trailingFigures: List<LearningFigure>)

internal fun layoutBodyWithFigures(paragraphs: List<String>, figures: List<LearningFigure>): BodyLayout {
    // Clé du repère -> figure : l'identifiant de la figure, ou l'un de ses placements
    val byKey = HashMap<String, LearningFigure>()
    figures.forEach { figure ->
        byKey[figure.id.lowercase()] = figure
        figure.placementIds.forEach { id -> if (id.lowercase() !in byKey) byKey[id.lowercase()] = figure }
    }
    val placed = HashSet<String>() // identifiants de FIGURES déjà posées (une figure ne s'affiche qu'une fois)
    val pieces = ArrayList<BodyPiece>()

    fun addText(text: String) {
        val clean = text.trim()
        // Ignore les restes vides laissés par la coupe (« </p> », « <p> », espaces)
        if (clean.isNotEmpty() && HTML_TAG.replace(clean, "").isNotBlank()) {
            pieces += BodyPiece.Paragraph(clean)
        }
    }

    for (raw in paragraphs) {
        val paragraph = LONE_MARKER_IN_TAG.replace(raw) { it.groupValues[2] }
        var cursor = 0
        for (match in FIGURE_MARKER.findAll(paragraph)) {
            addText(paragraph.substring(cursor, match.range.first))
            val figure = byKey[match.groupValues[1].lowercase()]
            if (figure != null && placed.add(figure.id.lowercase())) pieces += BodyPiece.Figure(figure)
            cursor = match.range.last + 1
        }
        addText(paragraph.substring(cursor))
    }

    return BodyLayout(pieces, figures.filter { it.id.lowercase() !in placed })
}
