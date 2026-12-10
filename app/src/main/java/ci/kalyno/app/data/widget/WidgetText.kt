package ci.kalyno.app.data.widget

/** Les deux lignes affichées par le widget de l'écran d'accueil. */
/** [badge] : le chiffre de la pastille ronde (série en cours, « 99+ » au-delà). */
data class WidgetContent(val badge: String, val title: String, val subtitle: String)

/**
 * Texte du widget, sans aucune dépendance Android (testable sur la JVM).
 * Il change avec l'heure : après 18 h, une série non validée passe de « Série de N jours » à « Il se fait tard ».
 */
object WidgetText {

    const val LATE_HOUR = 18

    fun compute(streak: Int, doneToday: Boolean, urgent: Int, hour: Int): WidgetContent {
        val jours = if (streak == 1) "1 jour" else "$streak jours"
        val badge = if (streak > 99) "99+" else streak.coerceAtLeast(0).toString()
        val cartes = when {
            urgent <= 0 -> null
            urgent == 1 -> "1 carte à revoir"
            else -> "$urgent cartes à revoir"
        }
        return when {
            doneToday -> WidgetContent(
                badge = badge,
                title = "Série de $jours",
                subtitle = cartes?.let { "$it, si tu veux continuer" } ?: "Journée validée. À demain !"
            )
            streak > 0 && hour >= LATE_HOUR -> WidgetContent(
                badge = badge,
                title = "Il se fait tard",
                subtitle = "Sauve ta série de $jours" + (cartes?.let { " · $it" } ?: "")
            )
            streak > 0 -> WidgetContent(
                badge = badge,
                title = "Série de $jours",
                subtitle = cartes ?: "Une leçon ou une session et c'est validé"
            )
            else -> WidgetContent(
                badge = badge,
                title = "Aucune série en cours",
                subtitle = cartes ?: "Une leçon aujourd'hui et ta série démarre"
            )
        }
    }
}
