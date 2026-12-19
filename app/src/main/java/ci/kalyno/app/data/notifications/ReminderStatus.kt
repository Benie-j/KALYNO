package ci.kalyno.app.data.notifications

import java.time.Instant
import java.time.ZoneId

/** Phrase affichée dans le Profil pour dire où en sont les rappels (Kotlin pur, testable sur la JVM). */
object ReminderStatus {

    fun subtitle(
        allowed: Boolean,
        last: ReminderDiagnostics.Last?,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): String = when {
        !allowed -> "Désactivés dans Android : touche pour les réactiver."
        last == null -> "Pas encore de passage. Les rappels partent dès que quelque chose est disponible."
        else -> "Dernier passage ${whenLabel(last.atMillis, now, zone)} : ${last.outcome}."
    }

    /** « aujourd'hui à 17 h 33 », « hier à 12 h 31 » ou « le 12/12 à 19 h 30 ». */
    fun whenLabel(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val moment = Instant.ofEpochMilli(at).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = "${moment.hour} h ${moment.minute.toString().padStart(2, '0')}"
        return when (moment.toLocalDate()) {
            today -> "aujourd'hui à $time"
            today.minusDays(1) -> "hier à $time"
            else -> "le ${moment.dayOfMonth.toString().padStart(2, '0')}/${moment.monthValue.toString().padStart(2, '0')} à $time"
        }
    }
}
