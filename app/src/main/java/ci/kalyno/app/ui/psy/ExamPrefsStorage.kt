package ci.kalyno.app.ui.psy

import android.content.Context

/** Stockage local du test d'évaluation : écriture synchrone (commit) pour ne rien perdre si l'application est tuée. */
internal class ExamPrefsStorage(context: Context, userId: String) : ExamStorage {
    private val prefs = context.getSharedPreferences("psy_exam_$userId", Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(key: String, value: String): Boolean = prefs.edit().putString(key, value).commit()
}
