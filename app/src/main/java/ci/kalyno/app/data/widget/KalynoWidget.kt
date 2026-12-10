package ci.kalyno.app.data.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import ci.kalyno.app.MainActivity
import ci.kalyno.app.R
import ci.kalyno.app.data.StreakLogic
import ci.kalyno.app.data.StreakStore
import java.time.LocalTime

/** Widget de l'écran d'accueil du téléphone : série en cours et cartes à revoir, un toucher ouvre l'appli. */
class KalynoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KalynoWidget.render(context, appWidgetManager, appWidgetIds)
    }
}

object KalynoWidget {
    private const val TAG = "KalynoWidget"
    private const val PREFS = "kalyno_widget"
    private const val KEY_URGENT = "urgent"
    private const val KEY_URGENT_DAY = "urgent_day"

    /** Mémorise le nombre de cartes à revoir (valable pour la journée en cours) puis met le widget à jour. */
    fun saveUrgent(context: Context, count: Int) {
        val app = context.applicationContext
        try {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_URGENT, count.coerceAtLeast(0))
                .putLong(KEY_URGENT_DAY, StreakLogic.dayOf(System.currentTimeMillis()))
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Compteur non enregistré : ${e.message}")
        }
        refresh(app)
    }

    /** Redessine tous les widgets posés par l'élève (sans effet s'il n'y en a aucun). */
    fun refresh(context: Context) {
        try {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, KalynoWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(app, manager, ids)
        } catch (e: Exception) {
            Log.w(TAG, "Widget non mis à jour : ${e.message}")
        }
    }

    internal fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        try {
            val store = StreakStore(context)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = StreakLogic.dayOf(System.currentTimeMillis())
            // Un compteur d'hier n'est plus fiable : on l'ignore plutôt que d'afficher un chiffre faux
            val urgent = if (prefs.getLong(KEY_URGENT_DAY, -1L) == today) prefs.getInt(KEY_URGENT, 0) else 0
            val doneToday = store.doneToday()
            val content = WidgetText.compute(
                streak = store.current(),
                doneToday = doneToday,
                urgent = urgent,
                hour = LocalTime.now().hour
            )
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_kalyno).apply {
                    setTextViewText(R.id.widget_badge, content.badge)
                    // Pastille pleine : journée validée. Pastille creuse : série encore à sauver ou à lancer
                    setInt(R.id.widget_badge, "setBackgroundResource", if (doneToday) R.drawable.widget_badge_done else R.drawable.widget_badge_pending)
                    setTextColor(R.id.widget_badge, if (doneToday) 0xFF14213D.toInt() else 0xFFFFC24D.toInt())
                    setTextViewText(R.id.widget_title, content.title)
                    setTextViewText(R.id.widget_subtitle, content.subtitle)
                    setOnClickPendingIntent(R.id.widget_root, open)
                }
                manager.updateAppWidget(id, views)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Widget non dessiné : ${e.message}")
        }
    }
}
