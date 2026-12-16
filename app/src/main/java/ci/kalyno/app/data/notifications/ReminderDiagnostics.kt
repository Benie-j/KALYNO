package ci.kalyno.app.data.notifications

import android.content.Context

/**
 * Mémorise le dernier passage des rappels et son résultat (« envoyée », « heures de silence », « notifications
 * refusées »…). Quand un rappel n'arrive pas, la raison est ainsi lisible dans l'appli au lieu de rester invisible.
 */
object ReminderDiagnostics {

    private const val PREFS = "kalyno_reminders"
    private const val KEY_AT = "diag_at"
    private const val KEY_OUTCOME = "diag_outcome"

    class Last(val atMillis: Long, val outcome: String)

    fun record(context: Context, outcome: String, now: Long = System.currentTimeMillis()) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_AT, now).putString(KEY_OUTCOME, outcome).apply()
    }

    fun last(context: Context): Last? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_AT, 0L)
        val outcome = prefs.getString(KEY_OUTCOME, null)
        return if (at > 0L && outcome != null) Last(at, outcome) else null
    }
}
