package ci.kalyno.app.data.pay

import android.content.Context
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.cloud.CloudSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Appels à la fonction serveur kalyno-pay. */
object PayApi {
    suspend fun call(context: Context, body: JSONObject): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val token = CloudSync(context).validAccessToken() ?: error("Reconnecte-toi.")
            val c = URL("${SupabaseConfig.BASE_URL}/functions/v1/kalyno-pay").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 10_000
                c.readTimeout = 30_000
                c.doOutput = true
                c.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
                val json = JSONObject(stream.bufferedReader().use { it.readText() })
                if (!json.optBoolean("ok")) {
                    error(json.optJSONObject("error")?.optString("message") ?: "Paiement indisponible.")
                }
                json
            } finally {
                c.disconnect()
            }
        }
    }
}
