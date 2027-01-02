package ci.kalyno.app.data.auth

import android.content.Context
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.HttpURLConnection

/** Aucune donnée n'est lisible sans compte : chaque lecture part avec le jeton de l'élève. */
object AuthHeader {

    private const val MARGIN_MS = 60_000L
    private var store: AuthStore? = null

    fun init(context: Context) {
        store = AuthStore(context.applicationContext)
    }

    /** À appeler depuis un fil d'arrière-plan : renouvelle le jeton s'il expire. */
    fun apply(connection: HttpURLConnection) {
        val current = store?.session() ?: throw IOException("Connexion requise.")
        val session = if (current.expiresAtMillis - MARGIN_MS > System.currentTimeMillis()) current
        else try {
            runBlocking { store!!.refreshSession(current.accessToken) }
        } catch (e: Exception) {
            throw IOException("Session expirée.", e)
        }
        connection.setRequestProperty("Authorization", "Bearer ${session.accessToken}")
    }
}
