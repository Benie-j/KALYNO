package ci.kalyno.app.data.notifications

import android.content.Context
import java.time.LocalTime

/** Garde sur le téléphone les heures auxquelles l'élève a révisé (une par jour) et l'heure du rappel déjà programmé. */
class StudyHabitStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("kalyno_habit", Context.MODE_PRIVATE)

    /** Note l'heure de la première étude du jour ; les sessions suivantes du même jour sont ignorées. */
    fun recordStudy(hour: Int, today: Long) {
        if (prefs.getLong(KEY_LAST_DAY, -1L) == today) return
        val updated = StudyHabit.addSample(StudyHabit.decode(prefs.getString(KEY_HOURS, null)), hour)
        prefs.edit().putString(KEY_HOURS, StudyHabit.encode(updated)).putLong(KEY_LAST_DAY, today).apply()
    }

    fun reminderTime(fixedSlots: List<LocalTime>): LocalTime? =
        StudyHabit.reminderTime(StudyHabit.decode(prefs.getString(KEY_HOURS, null)), fixedSlots)

    /** Heure du rappel personnalisé actuellement programmé (« 15:00 »), ou null s'il n'y en a pas. */
    var scheduledAt: String?
        get() = prefs.getString(KEY_SCHEDULED, null)
        set(value) {
            prefs.edit().apply { if (value == null) remove(KEY_SCHEDULED) else putString(KEY_SCHEDULED, value) }.apply()
        }

    private companion object {
        const val KEY_HOURS = "hours"
        const val KEY_LAST_DAY = "last_day"
        const val KEY_SCHEDULED = "scheduled_at"
    }
}
