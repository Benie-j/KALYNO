package ci.kalyno.app.data.widget

/** Les deux lignes affichées par le widget de l'écran d'accueil. */
data class WidgetContent(val title: String, val subtitle: String)

/**
 * Texte du widget, sans aucune dépendance Android (testable sur la JVM).
 * Il change avec l'heure : après 18 h, une série non validée passe de « Série de N jours » à « Il se fait tard ».
 */
object WidgetText {

    const val LATE_HOUR = 18

    fun compute(streak: Int, doneToday: Boolean, urgent: Int, hour: Int): WidgetContent {
        val jours = if (streak == 1) "1 jour" else "$streak jours"
        val cartes = when {
            urgent <= 0 -> null
            urgent == 1 -> "1 carte à revoir"
            else -> "$urgent cartes à revoir"
        }
        return when {
            doneToday -> WidgetContent(
                title = "Série de $jours",
                subtitle = cartes?.let { "$it, si tu veux continuer" } ?: "Journée validée. À demain !"
            )
            streak > 0 && hour >= LATE_HOUR -> WidgetContent(
                title = "Il se fait tard",
                subtitle = "Sauve ta série de $jours" + (cartes?.let { " · $it" } ?: "")
            )
            streak > 0 -> WidgetContent(
                title = "Série de $jours",
                subtitle = cartes ?: "Une leçon ou une session et c'est validé"
            )
            else -> WidgetContent(
                title = "Lève ton soleil",
                subtitle = cartes ?: "Commence une leçon aujourd'hui"
            )
        }
    }
}
