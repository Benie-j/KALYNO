package ci.kalyno.app.ui.explorer

/**
 * Titres saisis tout en majuscules (« PROPRIETES DE THALES DANS LE TRIANGLE ») : passés en minuscules avec une
 * majuscule initiale, bien plus lisibles dans une carte. Un titre qui contient déjà des minuscules, ou trop court
 * pour être un vrai titre (« TP 3 »), reste tel quel. « LECON » et « SEANCE » retrouvent leur accent.
 */
internal fun prettyTitle(raw: String): String {
    val letters = raw.filter { it.isLetter() }
    if (letters.length < 4 || letters.any { it.isLowerCase() }) return raw
    return raw.lowercase()
        .replace(COURSE_WORDS) { m -> if (m.groupValues[1] == "lecon") "leçon${m.groupValues[2]}" else "séance${m.groupValues[2]}" }
        .replaceFirstChar { it.uppercase() }
}

/** Mots de tous les intitulés de cours, souvent saisis sans accent : « LECON 2 », « SEANCE 3 ». */
private val COURSE_WORDS = Regex("""\b(lecon|seance)(s?)\b""")
