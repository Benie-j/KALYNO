package ci.kalyno.app.data.notifications

import java.time.Duration
import java.time.LocalTime

/**
 * Apprend l'heure à laquelle l'élève révise d'habitude, pour le prévenir à ce moment-là plutôt qu'à des heures
 * fixes. Logique pure (sans Android), testable sur la JVM.
 */
object StudyHabit {

    /** En dessous, on ne connaît pas encore assez l'élève : aucun rappel personnalisé. */
    const val MIN_SAMPLES = 5

    /** On ne garde que les dernières journées d'étude : l'habitude suit l'emploi du temps actuel. */
    const val MAX_SAMPLES = 30

    /** Pas de rappel personnalisé à moins d'une heure d'un rappel fixe (pas de double notification). */
    const val MIN_GAP_MINUTES = 60L

    const val QUIET_FROM_HOUR = 21
    const val QUIET_UNTIL_HOUR = 7

    /** Ajoute l'heure d'une journée d'étude (une seule par jour) et garde les [MAX_SAMPLES] dernières. */
    fun addSample(history: List<Int>, hour: Int): List<Int> = (history + hour.coerceIn(0, 23)).takeLast(MAX_SAMPLES)

    fun encode(history: List<Int>): String = history.joinToString(",")

    /** Relit l'historique ; un texte abîmé ou vide donne simplement une liste vide ou partielle. */
    fun decode(text: String?): List<Int> =
        text.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..23 }

    /**
     * L'heure la plus fréquente, en comptant aussi les heures voisines (réviser à 15 h 50 ou 16 h 10 est la même
     * habitude). En cas d'égalité : l'heure la plus souvent observée, puis la plus tôt.
     */
    fun preferredHour(history: List<Int>): Int? {
        if (history.size < MIN_SAMPLES) return null
        val counts = IntArray(24)
        history.forEach { counts[it.coerceIn(0, 23)]++ }
        fun score(h: Int) = counts[(h + 23) % 24] + counts[h] + counts[(h + 1) % 24]
        return (0..23).maxWithOrNull(compareBy<Int> { score(it) }.thenBy { counts[it] }.thenByDescending { it })
    }

    /**
     * Heure du rappel personnalisé, ou null : pas assez de données, heure de silence, ou trop proche d'un rappel fixe.
     */
    fun reminderTime(history: List<Int>, fixedSlots: List<LocalTime>): LocalTime? {
        val hour = preferredHour(history) ?: return null
        if (hour >= QUIET_FROM_HOUR || hour < QUIET_UNTIL_HOUR) return null
        val time = LocalTime.of(hour, 0)
        val tooClose = fixedSlots.any { Math.abs(Duration.between(it, time).toMinutes()) < MIN_GAP_MINUTES }
        return if (tooClose) null else time
    }

    fun title(): String = "C'est ton heure de révision"

    /** Texte du rappel : ton familier ivoirien, jamais vulgaire, sans émoji. Varie selon le jour. */
    fun message(streak: Int, today: Long): String {
        val jours = if (streak == 1) "1 jour" else "$streak jours"
        return when (Math.floorMod(today, 3L).toInt()) {
            0 -> "Tu révises souvent à cette heure-ci. Quelques minutes et ta journée est validée !"
            1 -> if (streak > 0) "Ta série de $jours t'attend, c'est ton heure habituelle. On s'y met ?"
            else "C'est ton heure habituelle, on commence une petite session ?"
            else -> "Le moment parfait pour réviser, comme d'habitude. Une leçon ou quelques cartes, et c'est bon !"
        }
    }
}
