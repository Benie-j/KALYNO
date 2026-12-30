package ci.kalyno.app.data.auth

import android.util.Log
import ci.kalyno.app.data.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Erreur d'authentification avec un message prêt à être affiché à l'élève. */
class AuthException(message: String, val sessionRevoked: Boolean = false) : Exception(message)

class SupabaseAuthApi {

    /**
     * Échange le jeton Google contre une session Supabase.
     * Le compte est créé automatiquement à la première connexion (inscription = connexion).
     */
    suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String): AuthSession =
        requestSession(
            grantType = "id_token",
            body = JSONObject()
                .put("provider", "google")
                .put("id_token", idToken)
                .put("nonce", rawNonce)
        )

    suspend fun signInWithPassword(email: String, password: String): AuthSession =
        requestSession("password", JSONObject().put("email", email).put("password", password))

    /** Crée le compte. Renvoie null si le serveur attend la confirmation de l'adresse. */
    suspend fun signUp(email: String, password: String): AuthSession? {
        val text = send("POST", "signup", JSONObject().put("email", email).put("password", password))
        return if (JSONObject(text).has("access_token")) parseSession(text) else null
    }

    /** Définit un nouveau mot de passe pour la session ouverte par le code reçu. */
    suspend fun updatePassword(accessToken: String, password: String) {
        send("PUT", "user", JSONObject().put("password", password), accessToken)
    }

    private suspend fun send(method: String, path: String, body: JSONObject, token: String? = null): String =
        withContext(Dispatchers.IO) {
            val connection = URL("${SupabaseConfig.BASE_URL}/auth/v1/$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                connection.setRequestProperty("Content-Type", "application/json")
                if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw AuthException(friendlyMessage(code, text))
                text
            } finally {
                connection.disconnect()
            }
        }

    /** Renouvelle la session avant l'expiration du jeton d'accès. */
    suspend fun refresh(refreshToken: String): AuthSession =
        requestSession(
            grantType = "refresh_token",
            body = JSONObject().put("refresh_token", refreshToken)
        )

    /**
     * Envoie un code à usage unique par e-mail (pas de mot de passe — adapté aux téléphones
     * partagés). Crée le compte automatiquement si l'adresse est inconnue.
     */
    suspend fun sendEmailOtp(email: String) {
        withContext(Dispatchers.IO) {
            val connection = URL("${SupabaseConfig.BASE_URL}/auth/v1/otp")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                val body = JSONObject().put("email", email).put("create_user", true)
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    Log.w(TAG, "Supabase OTP HTTP $code: $text")
                    throw AuthException(friendlyMessage(code, text))
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    /** Vérifie le code reçu par e-mail et ouvre la session (inscription = connexion, comme Google). */
    suspend fun verifyEmailOtp(email: String, token: String): AuthSession =
        withContext(Dispatchers.IO) {
            val connection = URL("${SupabaseConfig.BASE_URL}/auth/v1/verify")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                val body = JSONObject().put("type", "email").put("email", email).put("token", token)
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    Log.w(TAG, "Supabase verify HTTP $code: $text")
                    throw AuthException(friendlyMessage(code, text))
                }
                parseSession(text)
            } finally {
                connection.disconnect()
            }
        }

    private suspend fun requestSession(grantType: String, body: JSONObject): AuthSession =
        withContext(Dispatchers.IO) {
            val connection = URL("${SupabaseConfig.BASE_URL}/auth/v1/token?grant_type=$grantType")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    Log.w(TAG, "Supabase auth HTTP $code: $text")
                    val revoked = grantType == "refresh_token" &&
                        (text.contains("refresh_token_not_found") || text.contains("refresh_token_already_used"))
                    throw AuthException(friendlyMessage(code, text), revoked)
                }
                parseSession(text)
            } finally {
                connection.disconnect()
            }
        }

    private fun friendlyMessage(code: Int, text: String): String {
        val detail = try {
            val json = JSONObject(text)
            listOf("error_description", "msg", "message", "error")
                .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.isNotBlank() } }
                .orEmpty()
        } catch (e: JSONException) {
            ""
        }
        return when {
            detail.contains("invalid login credentials", ignoreCase = true) ->
                "E-mail ou mot de passe incorrect. Compte créé avec un code ? Touche « Mot de passe oublié »."
            detail.contains("already registered", ignoreCase = true) ->
                "Un compte existe déjà avec cet e-mail. Connecte-toi."
            detail.contains("not confirmed", ignoreCase = true) ->
                "Confirme d'abord ton adresse depuis l'e-mail reçu."
            detail.contains("password should", ignoreCase = true) || text.contains("weak_password") ->
                "Mot de passe trop faible. Choisis-en un plus long."
            detail.contains("different from the old", ignoreCase = true) ->
                "Choisis un mot de passe différent de l'ancien."
            code == 429 -> "Trop d'essais. Patiente quelques minutes."
            detail.contains("provider is not enabled", ignoreCase = true) ->
                "La connexion Google n'est pas encore activée sur le serveur."
            detail.contains("signups not allowed", ignoreCase = true) ->
                "L'inscription par e-mail n'est pas encore activée sur le serveur."
            detail.contains("token has expired", ignoreCase = true) || detail.contains("otp_expired", ignoreCase = true) ->
                "Ce code a expiré. Demande-en un nouveau."
            detail.contains("token is invalid", ignoreCase = true) || detail.contains("invalid", ignoreCase = true) && detail.contains("otp", ignoreCase = true) ->
                "Code incorrect. Vérifie et réessaie."
            detail.contains("nonce", ignoreCase = true) ->
                "Vérification de sécurité échouée. Réessaie."
            detail.contains("audience", ignoreCase = true) || detail.contains("client", ignoreCase = true) ->
                "La configuration Google ne correspond pas au serveur."
            else -> "Connexion refusée par le serveur (code $code)."
        }
    }

    private fun parseSession(text: String): AuthSession {
        try {
            val json = JSONObject(text)
            val user = json.getJSONObject("user")
            val meta = user.optJSONObject("user_metadata")
            val name = meta?.cleanString("full_name") ?: meta?.cleanString("name")
            return AuthSession(
                accessToken = json.getString("access_token"),
                refreshToken = json.getString("refresh_token"),
                expiresAtMillis = System.currentTimeMillis() + json.optLong("expires_in", 3600L) * 1000L,
                userId = user.getString("id"),
                email = user.cleanString("email"),
                name = name
            )
        } catch (e: JSONException) {
            Log.w(TAG, "Réponse d'authentification illisible", e)
            throw AuthException("Réponse inattendue du serveur.")
        }
    }

    private fun JSONObject.cleanString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private companion object {
        const val TAG = "KalynoAuth"
    }
}
