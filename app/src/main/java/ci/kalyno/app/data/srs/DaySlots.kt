package ci.kalyno.app.data.srs

/**
 * Les révisions du jour sont servies en trois créneaux : 7 h - 11 h, 11 h - 16 h, 16 h - minuit.
 * Chaque créneau propose au plus [CARDS] cartes ; ce qui n'est pas fait ne s'empile pas sur le suivant.
 */
object DaySlots {
    val STARTS = listOf(7, 11, 16)
    val CARDS = DailyQuota.REVIEWS / STARTS.size

    /** Heure de début du créneau en cours ; null avant 7 h. */
    fun currentStart(hour: Int): Int? = STARTS.lastOrNull { hour >= it }

    /** Message affiché quand des cartes attendent le créneau suivant. */
    fun nextMessage(hour: Int): String {
        val next = STARTS.firstOrNull { it > hour }
        return if (next != null) "La suite arrive à $next h." else "La suite arrive demain à ${STARTS.first()} h."
    }
}
