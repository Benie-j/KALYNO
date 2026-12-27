package ci.kalyno.app.data.teach

import android.content.Context
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.cloud.CloudSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** Leçon à faire expliquer : le texte est envoyé à la fonction Edge, qui fabrique les consignes de KALYNO. */
data class TeachLesson(val title: String, val subject: String, val level: String, val content: String)

data class TeachTurn(val fromStudent: Boolean, val text: String)

data class TeachSession(val token: String, val model: String, val systemInstruction: String?)

data class TeachNotion(val name: String, val status: String)

data class TeachDebrief(
    val clarityScore: Int,
    val summary: String,
    val notions: List<TeachNotion>,
    val strengths: List<String>,
    val gaps: List<String>,
    val toReview: List<String>
)

class TeachException(val code: String, override val message: String, val retryable: Boolean) : Exception(message)

/** Appels à la fonction Edge `kalyno-teach` avec le jeton de l'élève connecté. Aucune clé IA dans l'appli. */
class TeachRepository private constructor(context: Context) {

    private val cloud = CloudSync(context.applicationContext)
    // Survit à la fermeture de l'écran : la mesure part même si l'élève quitte la séance.
    private val usageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun logVoiceUsage(model: String, durationMs: Long, usage: JSONObject) {
        usageScope.launch {
            runCatching {
                val token = cloud.validAccessToken() ?: return@runCatching
                val body = JSONObject().put("p_model", model).put("p_duration_ms", durationMs).put("p_usage", usage)
                val c = URL("${SupabaseConfig.BASE_URL}/rest/v1/rpc/log_voice_usage").openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"
                    c.connectTimeout = 10_000
                    c.readTimeout = 10_000
                    c.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                    c.setRequestProperty("Authorization", "Bearer $token")
                    c.setRequestProperty("Content-Type", "application/json")
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    c.responseCode
                } finally {
                    c.disconnect()
                }
            }
        }
    }

    suspend fun openSession(lesson: TeachLesson): TeachSession {
        val json = call(lesson, "session", null)
        val token = json.optString("token")
        if (token.isBlank()) throw TeachException("malformed_result", "KALYNO n'est pas disponible. Réessaie.", true)
        return TeachSession(
            token,
            json.optString("model").ifBlank { "gemini-3.1-flash-live-preview" },
            json.optString("system_instruction").takeIf { it.isNotBlank() }
        )
    }

    suspend fun debrief(lesson: TeachLesson, transcript: List<TeachTurn>): TeachDebrief {
        val turns = JSONArray()
        transcript.takeLast(80).forEach {
            turns.put(JSONObject().put("role", if (it.fromStudent) "eleve" else "kofi").put("text", it.text.take(600)))
        }
        val r = call(lesson, "debrief", turns).optJSONObject("result")
            ?: throw TeachException("malformed_result", "Bilan illisible, réessaie.", true)
        fun list(key: String): List<String> = r.optJSONArray(key)?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
        val notions = r.optJSONArray("notions")?.let { a ->
            List(a.length()) { i -> a.getJSONObject(i).let { TeachNotion(it.optString("name"), it.optString("status")) } }
        }.orEmpty()
        return TeachDebrief(
            clarityScore = r.optInt("clarity_score").coerceIn(0, 100),
            summary = r.optString("summary"),
            notions = notions,
            strengths = list("strengths"),
            gaps = list("gaps"),
            toReview = list("to_review")
        )
    }

    private suspend fun call(lesson: TeachLesson, action: String, transcript: JSONArray?): JSONObject = withContext(Dispatchers.IO) {
        val token = try {
            cloud.validAccessToken()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw TeachException("network", "Connexion impossible. Vérifie ta connexion et réessaie.", true)
        } ?: throw TeachException("unauthenticated", "Connecte-toi pour parler à KALYNO.", false)

        val body = JSONObject()
            .put("action", action)
            .put("title", lesson.title)
            .put("subject", lesson.subject)
            .put("level", lesson.level)
            .put("content", lesson.content)
        if (transcript != null) body.put("transcript", transcript)

        val connection = URL("${SupabaseConfig.BASE_URL}/functions/v1/kalyno-teach").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 40_000
            connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code in 200..299 && json?.optBoolean("ok") == true) return@withContext json
            val err = json?.optJSONObject("error")
            ci.kalyno.app.data.ai.PaywallEvents.report(err?.optString("code").orEmpty())
            throw TeachException(
                err?.optString("code").orEmpty().ifBlank { "http_$code" },
                if (err?.optString("code") == "budget_exhausted") ci.kalyno.app.data.ai.PaywallEvents.EXHAUSTED
                else err?.optString("message").orEmpty().ifBlank { "KALYNO est indisponible. Réessaie." },
                err?.optBoolean("retryable") ?: (code >= 500 || code == 429)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: TeachException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw TeachException("timeout", "KALYNO met trop de temps à répondre. Réessaie.", true)
        } catch (e: IOException) {
            throw TeachException("network", "Connexion impossible. Vérifie ta connexion et réessaie.", true)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        @Volatile private var instance: TeachRepository? = null
        fun get(context: Context): TeachRepository =
            instance ?: synchronized(this) { instance ?: TeachRepository(context).also { instance = it } }
    }
}
