package ci.kalyno.app.data.dashboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Séance du Dojo en cours, gardée sur le téléphone : si l'application est fermée avant la fin,
 * les cartes restantes sont reproposées à la réouverture (le même jour, pour la même classe).
 */
object SessionStore {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("kalyno_dojo_session", Context.MODE_PRIVATE)

    fun save(context: Context, levelId: String, session: ReviewSession) {
        val items = JSONArray()
        session.items.forEach { c ->
            items.put(
                JSONObject()
                    .put("cardId", c.cardId)
                    .put("subjectName", c.subjectName)
                    .put("chapterTitle", c.chapterTitle)
                    .put("front", c.front)
                    .put("choices", JSONArray(c.choices))
                    .putOpt("correctIndex", c.correctIndex)
                    .put("answer", c.answer)
                    .putOpt("explanation", c.explanation)
                    .putOpt("hint", c.hint)
                    .putOpt("kind", c.kind)
                    .put("correctIndices", JSONArray(c.correctIndices))
            )
        }
        val json = JSONObject()
            .put("id", session.id)
            .putOpt("title", session.title)
            .put("levelId", levelId)
            .put("day", LocalDate.now().toString())
            .put("items", items)
        prefs(context).edit().putString("session", json.toString()).apply()
    }

    fun load(context: Context, levelId: String): ReviewSession? = runCatching {
        val json = JSONObject(prefs(context).getString("session", null) ?: return@runCatching null)
        if (json.getString("levelId") != levelId || json.getString("day") != LocalDate.now().toString()) return@runCatching null
        val array = json.getJSONArray("items")
        val items = List(array.length()) { i ->
            val c = array.getJSONObject(i)
            val choices = c.getJSONArray("choices")
            val indices = c.getJSONArray("correctIndices")
            ReviewItem(
                cardId = c.getString("cardId"),
                subjectName = c.getString("subjectName"),
                chapterTitle = c.getString("chapterTitle"),
                front = c.getString("front"),
                choices = List(choices.length()) { choices.getString(it) },
                correctIndex = if (c.has("correctIndex")) c.getInt("correctIndex") else null,
                answer = c.getString("answer"),
                explanation = if (c.has("explanation")) c.getString("explanation") else null,
                hint = if (c.has("hint")) c.getString("hint") else null,
                kind = if (c.has("kind")) c.getString("kind") else null,
                correctIndices = List(indices.length()) { indices.getInt(it) }
            )
        }
        if (items.isEmpty()) null
        else ReviewSession(json.getString("id"), if (json.has("title")) json.getString("title") else null, items)
    }.getOrNull()

    /** Carte réussie (ou qui ne reviendra plus) : elle ne sera pas reposée à la reprise. */
    fun markDone(context: Context, sessionId: String, cardId: String) {
        val raw = prefs(context).getString("session", null) ?: return
        val json = JSONObject(raw)
        if (json.getString("id") != sessionId) return
        val old = json.getJSONArray("items")
        val left = JSONArray()
        for (i in 0 until old.length()) {
            val card = old.getJSONObject(i)
            if (card.getString("cardId") != cardId) left.put(card)
        }
        prefs(context).edit().putString("session", json.put("items", left).toString()).apply()
    }

    fun clear(context: Context) = prefs(context).edit().remove("session").apply()
}
