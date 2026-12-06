package ci.kalyno.app.ui.explorer

/**
 * Markdown « en ligne » -> HTML simple lu par [RichText] : **gras**, *italique*, ***gras italique***,
 * __gras__, _italique_ et ++souligné++. Les balises HTML (<b>, <i>...) continuaient de marcher ; ici on couvre les textes
 * écrits ou générés avec des astérisques (Gemini, exercices, explications) qui s'affichaient tels quels.
 *
 * Garde-fous :
 * - les formules ($...$ et $$...$$) et les balises HTML ne sont jamais touchées (placeholders) ;
 * - un marqueur n'ouvre que collé au mot (« 3 * 4 * 5 » et « a*b*c » restent des multiplications) ;
 * - « _ » ne s'applique qu'en bordure de mot (snake_case intact) ;
 * - un marqueur ne traverse jamais un retour à la ligne ;
 * - « \* » et « \_ » affichent le caractère tel quel.
 * - « C++ », « i++ » et « a ++ b » restent intacts : « ++ » ne souligne qu'un mot entier collé aux marqueurs ;
 *   « \\+ » affiche un « + » tel quel.
 */
private const val HOLD_OPEN = '\uE002'
private const val HOLD_CLOSE = '\uE003'

private val PROTECTED_RE = Regex("""\$\$.+?\$\$|\$[^$]+?\$|<[^>]*>|\\[*_+]""", RegexOption.DOT_MATCHES_ALL)
private val RESTORE_RE = Regex("\uE002(\\d+)\uE003")

private val BOLD_ITALIC_STAR =
    Regex("""(?<![\p{L}\p{N}*])\*\*\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*\*\*(?![\p{L}\p{N}*])""")
private val BOLD_STAR =
    Regex("""(?<![\p{L}\p{N}*])\*\*(?=\S)([^\n]+?)(?<=\S)\*\*(?![\p{L}\p{N}*])""")
private val ITALIC_STAR =
    Regex("""(?<![\p{L}\p{N}*])\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*(?![\p{L}\p{N}*])""")
private val BOLD_UNDER =
    Regex("""(?<![\p{L}\p{N}_])__(?=\S)([^\n]+?)(?<=\S)__(?![\p{L}\p{N}_])""")
private val ITALIC_UNDER =
    Regex("""(?<![\p{L}\p{N}_])_(?=[^\s_])([^\n_]+?)(?<=[^\s_])_(?![\p{L}\p{N}_])""")
private val UNDERLINE_PLUS =
    Regex("""(?<![\p{L}\p{N}+])\+\+(?=[^\s+])([^\n+]+?)(?<=[^\s+])\+\+(?![\p{L}\p{N}+])""")

/** Convertit le gras/italique/souligné Markdown en <strong>/<em>/<u>. Renvoie [text] inchangé s'il n'y en a pas. */
internal fun markdownToHtml(text: String): String {
    if (text.indexOf('*') < 0 && text.indexOf('_') < 0 && text.indexOf('+') < 0) return text
    if (text.indexOf(HOLD_OPEN) >= 0) return text

    val held = ArrayList<String>()
    val shielded = PROTECTED_RE.replace(text) { m ->
        val v = m.value
        held.add(if (v.length == 2 && v[0] == '\\') v.substring(1) else v)
        "$HOLD_OPEN${held.size - 1}$HOLD_CLOSE"
    }

    var work = shielded
    work = BOLD_ITALIC_STAR.replace(work, "<strong><em>\$1</em></strong>")
    work = BOLD_STAR.replace(work, "<strong>\$1</strong>")
    work = ITALIC_STAR.replace(work, "<em>\$1</em>")
    work = BOLD_UNDER.replace(work, "<strong>\$1</strong>")
    work = ITALIC_UNDER.replace(work, "<em>\$1</em>")
    work = UNDERLINE_PLUS.replace(work, "<u>\$1</u>")
    if (work == shielded) return text

    return RESTORE_RE.replace(work) { held[it.groupValues[1].toInt()] }
}

/** Vrai si [text] contient du gras, de l'italique ou du souligné Markdown à convertir. */
internal fun hasInlineMarkdown(text: String): Boolean = markdownToHtml(text) != text

/**
 * Prépare un contenu pour [RichText] : Markdown converti en HTML. Un texte sans balise (texte brut) garde
 * ses retours à la ligne, que le moteur HTML aplatirait : on les transforme en <br>.
 */
internal fun withMarkdown(text: String): String {
    val converted = markdownToHtml(text)
    if (converted == text) return text
    return if (text.contains('<')) converted else converted.replace("\n", "<br>")
}
