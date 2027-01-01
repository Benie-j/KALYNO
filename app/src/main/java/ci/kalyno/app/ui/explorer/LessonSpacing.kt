package ci.kalyno.app.ui.explorer

/** Nature d'un bloc du cours, pour choisir l'espace vertical qui le précède. */
internal enum class SpacedBlock { PARAGRAPH, HEADING, LIST_ITEM, FORMULA, BOX }

/** Espaces verticaux du lecteur de cours, en dp. */
internal object LessonGaps {
    const val PARAGRAPH = 14
    const val SECTION = 20
    const val LIST_ITEM = 8
    const val FORMULA = 16
    const val BOX_ITEM = 10
    const val BOX_PADDING = 14
    /** Complément quand un morceau rendu à part commence par un sous-titre (14 + 6 = 20). */
    const val SECTION_EXTRA = SECTION - PARAGRAPH

    /** Un seul espace entre deux blocs : jamais d'addition de marges. */
    fun between(previous: SpacedBlock, next: SpacedBlock, insideBox: Boolean = false): Int = when {
        next == SpacedBlock.HEADING && !insideBox -> SECTION
        previous == SpacedBlock.FORMULA || next == SpacedBlock.FORMULA -> FORMULA
        previous == SpacedBlock.LIST_ITEM && next == SpacedBlock.LIST_ITEM -> LIST_ITEM
        insideBox -> BOX_ITEM
        else -> PARAGRAPH
    }

    private val HEADING_START = Regex("^\\s*<h[1-3][\\s>]", RegexOption.IGNORE_CASE)

    fun startsWithHeading(html: String): Boolean = HEADING_START.containsMatchIn(html)
}
