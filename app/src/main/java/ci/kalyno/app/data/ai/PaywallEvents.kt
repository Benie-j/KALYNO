package ci.kalyno.app.data.ai

import kotlinx.coroutines.flow.MutableStateFlow

/** Le serveur a refusé un appel IA faute de crédit ou de séance vocale. */
object PaywallEvents {
    val title = MutableStateFlow<String?>(null)

    fun report(code: String) {
        when (code) {
            "budget_exhausted" -> title.value = "Ton crédit IA du mois est terminé"
            "voice_limit" -> title.value = "Plus de séance vocale ce mois-ci"
        }
    }
}
