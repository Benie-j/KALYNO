package ci.kalyno.app.ui.explorer

/**
 * Titres saisis tout en majuscules (« PROPRIETES DE THALES DANS LE TRIANGLE ») : passés en minuscules avec une
 * majuscule initiale, bien plus lisibles dans une carte. Un titre qui contient déjà des minuscules, ou trop court
 * pour être un vrai titre (« TP 3 »), reste tel quel.
 */
internal fun prettyTitle(raw: String): String {
    val letters = raw.filter { it.isLetter() }
    if (letters.length < 4 || letters.any { it.isLowerCase() }) return raw
    return raw.lowercase().replaceFirstChar { it.uppercase() }
}
