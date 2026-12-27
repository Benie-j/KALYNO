package ci.kalyno.app.ui.main

import kotlinx.coroutines.flow.MutableStateFlow

/** Signal « recharge les données » (retour dans l'appli, minuterie ou balayage vers le bas). */
object AppRefresh {
    val tick = MutableStateFlow(0)
    fun request() { tick.value++ }
}
