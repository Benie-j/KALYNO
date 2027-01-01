package ci.kalyno.app.ui.explorer

/*
 * Encadrés écrits DANS le texte d'une capsule « Explication » : une ligne « Propriété », « Définition »,
 * « Théorème »… ouvre une carte, comme les capsules Formule / Règle.
 *
 * - Mot-clé seul sur sa ligne (ou en titre) : la carte contient la suite, jusqu'à une ligne vide,
 *   un titre, un séparateur <hr> ou un autre mot-clé.
 * - « Remarque : texte » : la carte contient cette ligne (et la liste qui la suit directement).
 */

internal enum class CalloutKind(val label: String) {
    DEFINITION("DÉFINITION"),
    PROPRIETE("PROPRIÉTÉ"),
    THEOREME("THÉORÈME"),
    REMARQUE("REMARQUE"),
    EXEMPLE("EXEMPLE"),
    FORMULE("FORMULE · RÈGLE D'OR"),
    ASTUCE("ASTUCE"),
    PIEGE("PIÈGE À ÉVITER")
}

/** [kind] null = texte ordinaire. */
internal data class CalloutSegment(val kind: CalloutKind?, val title: String?, val html: String)

private val MARKER = Regex(
    "^(d[ée]finitions?|propri[ée]t[ée]s?|th[ée]or[èe]mes?|remarques?|exemples?|formules?|" +
        "r[èe]gle d['’]or|r[èe]gle|astuce|pi[èe]ge(?: [àa] [ée]viter)?)" +
        "(\\s*(?:n°\\s*)?\\d+)?\\s*(?:(?:[:—–]\\s*(.*))|\\.)?$",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)

private val ANY_TAG = Regex("<(/?)([A-Za-z][A-Za-z0-9]*)[^>]*?(/?)>")
private val CONTAINERS = setOf("p", "div", "h1", "h2", "h3", "h4", "ul", "ol", "blockquote", "table")

private class Piece(val tag: String, val html: String) {
    val text: String = html.replace(Regex("<br\\s*/?>"), " ").replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ").replace('\u00A0', ' ').replace("\u200B", "").trim()
    val isHeading = tag.length == 2 && tag[0] == 'h' && tag[1].isDigit()
    val isBlank = text.isEmpty() && !html.contains("<img") && !html.contains("<table") && tag != "hr"
}

/** Découpe en éléments de premier niveau (un <div> ou un tableau reste entier). */
private fun topLevel(html: String): List<Piece> {
    val out = ArrayList<Piece>()
    var depth = 0
    var start = 0
    var open = ""
    fun cut(end: Int, tag: String) {
        if (end > start) {
            val raw = html.substring(start, end)
            if (raw.isNotBlank()) out.add(Piece(tag, raw))
        }
        start = end
    }
    for (m in ANY_TAG.findAll(html)) {
        val closing = m.groupValues[1] == "/"
        val name = m.groupValues[2].lowercase()
        val end = m.range.last + 1
        if (depth == 0 && (name == "br" || name == "hr")) {
            cut(m.range.first, "")
            cut(end, name)
        } else if (name in CONTAINERS && m.groupValues[3].isEmpty()) {
            if (!closing) {
                if (depth == 0) {
                    cut(m.range.first, "")
                    open = name
                }
                depth++
            } else if (depth > 0) {
                depth--
                if (depth == 0) cut(end, open)
            }
        }
    }
    cut(html.length, if (depth > 0) open else "")
    return out
}

private fun kindOf(word: String): CalloutKind {
    val w = word.lowercase()
    return when {
        w.startsWith("d") -> CalloutKind.DEFINITION
        w.startsWith("prop") -> CalloutKind.PROPRIETE
        w.startsWith("th") -> CalloutKind.THEOREME
        w.startsWith("rem") -> CalloutKind.REMARQUE
        w.startsWith("ex") -> CalloutKind.EXEMPLE
        w.startsWith("a") -> CalloutKind.ASTUCE
        w.startsWith("pi") -> CalloutKind.PIEGE
        else -> CalloutKind.FORMULE
    }
}

/** Retire « Mot-clé : » au début d'un élément en gardant sa mise en forme. */
private fun dropPrefix(html: String): String {
    val sep = Regex("[:—–]").findAll(html).firstOrNull { m ->
        // Ignore les « : » situés à l'intérieur d'une balise (style="color:…").
        html.lastIndexOf('<', m.range.first) <= html.lastIndexOf('>', m.range.first)
    } ?: return html
    val before = html.substring(0, sep.range.first)
    val tags = Regex("<[^>]*>").findAll(before).joinToString("") { it.value }
    return tags + html.substring(sep.range.last + 1).removePrefix("&nbsp;").trimStart()
}

internal fun splitCallouts(body: String): List<CalloutSegment> {
    val isHtml = body.contains('<')
    val pieces = if (isHtml) topLevel(body) else body.split('\n').map { Piece("", it) }
    val joiner = if (isHtml) "" else "\n"

    val out = ArrayList<CalloutSegment>()
    val buffer = ArrayList<String>()
    var kind: CalloutKind? = null
    var title: String? = null
    var inline = false

    fun flush() {
        val html = buffer.joinToString(joiner).trim()
        if (html.isNotEmpty()) out.add(CalloutSegment(kind, title, html))
        else if (kind != null) out.add(CalloutSegment(null, null, kind!!.label.lowercase().replaceFirstChar { it.uppercase() }))
        buffer.clear()
        kind = null
        title = null
        inline = false
    }

    for (piece in pieces) {
        val marker = if (piece.tag in setOf("", "p", "div") || piece.isHeading) {
            if (piece.html.contains("border") || piece.text.contains('\n') && piece.tag == "div") null
            else MARKER.find(piece.text)
        } else null

        if (marker != null) {
            flush()
            kind = kindOf(marker.groupValues[1])
            val number = marker.groupValues[2].trim()
            val rest = marker.groupValues[3].trim()
            title = number.takeIf { it.isNotEmpty() }?.let { "${marker.groupValues[1]} $it" }
            if (rest.isNotEmpty()) {
                inline = true
                buffer.add(dropPrefix(piece.html))
            }
            continue
        }

        // Un tableau ne va jamais dans une carte : il ferme l'encadré et garde toute la largeur.
        if (piece.html.contains("<table", ignoreCase = true)) {
            flush()
            buffer.add(piece.html)
            flush()
            continue
        }

        if (kind != null) {
            val list = piece.tag == "ul" || piece.tag == "ol"
            when {
                piece.tag == "hr" -> { flush(); continue }
                piece.isHeading -> flush()
                piece.tag == "br" -> {
                    // Deux retours à la ligne d'affilée = ligne vide : la carte se ferme.
                    if (buffer.lastOrNull()?.startsWith("<br") == true) {
                        buffer.removeAt(buffer.lastIndex)
                        flush()
                    } else if (buffer.isNotEmpty()) {
                        buffer.add(piece.html)
                    }
                    continue
                }
                // Ligne vide : ferme la carte seulement si elle a déjà un contenu.
                piece.isBlank -> {
                    if (buffer.isNotEmpty()) flush()
                    continue
                }
                inline && !list -> flush()
            }
        }
        buffer.add(piece.html)
    }
    flush()
    return out
}
