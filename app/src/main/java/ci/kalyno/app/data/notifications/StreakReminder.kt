package ci.kalyno.app.data.notifications

/**
 * Rappel du soir « ta série est en danger » : décision et texte, sans aucune dépendance Android
 * (testables en tests unitaires JVM). L'envoi lui-même est fait par [StudyReminderWorker].
 */
object StreakReminder {

    /** Fenêtre d'envoi (heure du téléphone) : après l'école, avant les heures de silence (21 h). */
    const val FROM_HOUR = 18
    const val UNTIL_HOUR = 20

    /**
     * Vrai si on doit rappeler à l'élève de sauver sa série : série en cours, session du jour pas encore
     * faite, dans la fenêtre du soir, et rappel pas encore envoyé aujourd'hui.
     */
    fun shouldRemind(streak: Int, doneToday: Boolean, hour: Int, lastSentDay: Long, today: Long): Boolean =
        streak > 0 && !doneToday && hour in FROM_HOUR..UNTIL_HOUR && lastSentDay != today

    /** Texte de la notification : ton familier ivoirien, jamais vulgaire, sans émoji. Varie selon le jour. */
    fun message(streak: Int, shields: Int, today: Long): String {
        val jours = if (streak == 1) "1 jour" else "$streak jours"
        val base = when (Math.floorMod(today, 3L).toInt()) {
            0 -> "Ta série de $jours est en jeu ce soir. Une leçon à relire ou quelques cartes du Dojo, et c'est réglé !"
            1 -> "Ne laisse pas tes $jours de série tomber. Une petite session ou une leçon relue et tu es tranquille."
            else -> "Ça fait $jours que tu tiens bon, on ne lâche pas ce soir. Viens relire une leçon ou faire ta session !"
        }
        return if (shields > 0) "$base Tu as encore un bouclier en réserve, mais autant ne pas t'en servir." else base
    }
}
