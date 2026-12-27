package ci.kalyno.app.data.ai

import kotlinx.coroutines.flow.MutableStateFlow

/** Demandes d'ouverture de la fiche des formules. */
object PaywallEvents {
    val title = MutableStateFlow<String?>(null)

    const val WELCOME = "Bienvenue sur KALYNO"

    fun welcome() { title.value = WELCOME }

    /** Vrai pour le gratuit comme pour un abonnement. */
    const val EXHAUSTED = "Ton crédit IA est terminé. La date de renouvellement est sur la fiche des formules."

    fun report(code: String) {
        when (code) {
            "budget_exhausted" -> title.value = "Ton crédit IA est terminé"
            "voice_limit" -> title.value = "Plus de séance vocale pour l'instant"
        }
    }
}
