package ci.kalyno.app.ui.psy

import android.content.Context
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.auth.AuthStore
import ci.kalyno.app.data.auth.SupabaseAuthApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

internal class PsyApi(context: Context) {
    private val store = AuthStore(context)
    private val pending = context.getSharedPreferences("psy_pending", Context.MODE_PRIVATE)

    fun userId(): String = store.userId().orEmpty()

    private suspend fun call(path: String, body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        var session = store.session() ?: throw PsySignedOutException("Connecte-toi pour accéder aux tests.")
        if (session.expiresAtMillis <= System.currentTimeMillis() + 60_000L) {
            session = SupabaseAuthApi().refresh(session.refreshToken).also { store.saveSession(it) }
        }
        val c = URL("${SupabaseConfig.BASE_URL}/rest/v1/$path").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            c.setRequestProperty("Authorization", "Bearer ${session.accessToken}")
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Prefer", "return=minimal,resolution=ignore-duplicates")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (c.responseCode !in 200..299) throw IOException("Erreur ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    suspend fun list(path: String): List<JSONObject> = JSONArray(call(path)).objects()

    /** Le résultat est d'abord gardé sur le téléphone, puis envoyé ; le serveur recalcule le score. */
    suspend fun saveAttempt(attempt: JSONObject) {
        val key = "${userId()}:${attempt.getString("client_attempt_id")}"
        pending.edit().putString(key, attempt.toString()).apply()
        send(key, attempt)
    }

    /** Renvoie les résultats du compte actif restés en attente (hors connexion). */
    suspend fun flush() {
        pending.all.filterKeys { it.startsWith("${userId()}:") }.forEach { (key, value) ->
            runCatching { send(key, JSONObject(value as String)) }
        }
    }

    private suspend fun send(key: String, attempt: JSONObject) {
        call("psy_attempts?on_conflict=user_id,client_attempt_id", attempt)
        pending.edit().remove(key).apply()
    }
}

/**
 * Réponses d'un questionnaire de personnalité, gardées uniquement sur le téléphone.
 * Elles ne partent pas vers psy_attempts : cette table recalcule un score avec correct_index (voir docs/psy-cafop-contrat-api.md).
 */
internal class PsyDraftStore(context: Context, private val userId: String) {
    private val prefs = context.getSharedPreferences("psy_personality", Context.MODE_PRIVATE)
    private fun key(testId: String) = "$userId:$testId"

    fun load(testId: String): String? = prefs.getString(key(testId), null)
    fun save(testId: String, answers: List<Int>) { prefs.edit().putString(key(testId), PsyScoring.encodeAnswers(answers)).apply() }
    fun clear(testId: String) { prefs.edit().remove(key(testId)).apply() }
}
