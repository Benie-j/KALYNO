package ci.kalyno.app.ui.main

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lien entre le lecteur de leçon et la barre inférieure. Chaque lecteur affiché s'enregistre avec son propre
 * jeton : pendant une transition, deux lecteurs coexistent sans s'écraser.
 */
@Stable
class ReaderChrome {
    private val readers = mutableStateMapOf<Any, Boolean>()

    val readerOpen: Boolean get() = readers.isNotEmpty()
    val hidesBottomBar: Boolean get() = readers.values.any { it }

    fun update(reader: Any, hideBottomBar: Boolean) {
        if (readers[reader] != hideBottomBar) readers[reader] = hideBottomBar
    }

    fun release(reader: Any) {
        readers.remove(reader)
    }
}

val LocalReaderChrome = staticCompositionLocalOf { ReaderChrome() }
