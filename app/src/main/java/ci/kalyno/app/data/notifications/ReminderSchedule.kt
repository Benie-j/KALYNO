package ci.kalyno.app.data.notifications

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Calcul des heures d'envoi des rappels, en Kotlin pur (testable sur la JVM).
 *
 * Pourquoi pas une tâche périodique de 24 h : WorkManager recompte les 24 h à partir de l'heure RÉELLE de la
 * dernière exécution. Si Android la retarde (économie d'énergie), la tâche dérive de jour en jour jusqu'à tomber
 * dans les heures de silence, où elle est ignorée, puis y retombe chaque jour : les rappels s'arrêtent sans bruit.
 * Ici, chaque exécution programme la suivante à l'heure exacte du créneau, sans accumuler de retard.
 */
object ReminderSchedule {

    /** Prochaine occurrence STRICTEMENT future du créneau : aujourd'hui s'il n'est pas passé, sinon demain. */
    fun nextOccurrence(slot: LocalTime, now: LocalDateTime): LocalDateTime {
        var next = now.toLocalDate().atTime(slot)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next
    }

    /** Millisecondes à attendre jusqu'à [target] (jamais négatif). */
    fun delayMillis(now: LocalDateTime, target: LocalDateTime): Long =
        Duration.between(now, target).toMillis().coerceAtLeast(0L)

    /**
     * Occurrence à programmer quand l'exécution de [currentOccurrence] a lieu (éventuellement en retard, même après
     * minuit). Toujours un jour calendaire plus tard que l'occurrence en cours : la chaîne ne se referme jamais sur
     * elle-même et ne saute aucun jour.
     */
    fun nextAfterRun(slot: LocalTime, now: LocalDateTime, currentOccurrence: LocalDate?): LocalDateTime {
        val next = nextOccurrence(slot, now)
        if (currentOccurrence != null && !next.toLocalDate().isAfter(currentOccurrence)) {
            return currentOccurrence.plusDays(1).atTime(slot)
        }
        return next
    }

    /** Nom unique d'une occurrence (un par créneau et par jour) : deux programmations du même jour n'en font qu'une. */
    fun workName(prefix: String, slot: LocalTime, date: LocalDate): String =
        "$prefix-${slot.hour}h${slot.minute.toString().padStart(2, '0')}-$date"

    /**
     * Rattrapage d'une exécution tombée dans les heures de silence : à la fin du silence (+ [marginMinutes]),
     * ce matin s'il n'est pas encore passé, sinon demain matin.
     */
    fun catchUpAt(now: LocalDateTime, quietUntilHour: Int, marginMinutes: Long = 5): LocalDateTime {
        val today = now.toLocalDate().atTime(quietUntilHour, 0).plusMinutes(marginMinutes)
        return if (now.isBefore(today)) today else today.plusDays(1)
    }
}
