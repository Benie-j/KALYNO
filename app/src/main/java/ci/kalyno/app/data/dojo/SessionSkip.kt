package ci.kalyno.app.data.dojo

import kotlin.math.min

/**
 * « Passer » : la question est repoussée de [GAP] cartes (ou en fin de séance), sans note : la mémoire FSRS
 * ne change pas. Deux fois au plus par carte, ensuite il faut répondre.
 */
object SessionSkip {
    const val GAP = 5
    const val MAX_SKIPS = 2

    fun canSkip(index: Int, size: Int, skipsDone: Int): Boolean =
        index in 0 until size - 1 && skipsDone < MAX_SKIPS

    /** La carte en [index] repart après [GAP] autres cartes. */
    fun <T> postpone(items: List<T>, index: Int): List<T> = items.toMutableList().also {
        val card = it.removeAt(index)
        it.add(min(index + GAP, it.size), card)
    }
}
