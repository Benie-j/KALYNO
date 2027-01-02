package ci.kalyno.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Charge les images des figures de leçon.
 *
 * Les images sont dans un bucket Supabase privé : on demande d'abord une URL signée (clé publique
 * uniquement, jamais de clé secrète), puis on télécharge le fichier une seule fois dans le cache
 * de l'appli. Le nom des images contient leur empreinte : le cache disque n'a donc pas besoin d'expirer,
 * et une figure déjà vue s'affiche hors ligne.
 */
object FigureImageLoader {

    private const val SIGN_TTL_SECONDS = 3600
    private const val MAX_DECODE_WIDTH = 1600
    private const val PUBLIC_FIGURES_BUCKET = "kalyno-documents"

    private val memory = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** Bitmap de la figure, ou null si elle est introuvable ou illisible (jamais d'exception visible). */
    suspend fun load(context: Context, figure: LearningFigure): Bitmap? = withContext(Dispatchers.IO) {
        memory.get(figure.storagePath)?.let { return@withContext it }
        try {
            val dir = File(context.applicationContext.cacheDir, "figures").apply { mkdirs() }
            val file = File(dir, figure.storagePath.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            if (!file.exists() || file.length() == 0L) {
                download(figure, file)
            }
            val bitmap = decode(file)
            if (bitmap != null) memory.put(figure.storagePath, bitmap)
            bitmap
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) {
            file.delete() // fichier corrompu : on retéléchargera au prochain essai
            return null
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_DECODE_WIDTH) sample *= 2
        return BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    private fun download(figure: LearningFigure, target: File) {
        val connection = URL(objectUrl(figure)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Storage HTTP $code")

            val tmp = File(target.parentFile, target.name + ".tmp")
            connection.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            connection.disconnect()
        }
    }

    /** URL de lecture adaptée au modèle d'accès réel du bucket. */
    private fun objectUrl(figure: LearningFigure): String {
        val path = figure.storagePath.split('/')
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        // Un bucket public se lit via /object/public. L'endpoint /object/sign peut échouer
        // lorsque l'application n'a pas de session utilisateur.
        if (figure.bucket == PUBLIC_FIGURES_BUCKET) {
            return "${SupabaseConfig.BASE_URL}/storage/v1/object/public/${figure.bucket}/$path"
        }
        return signedUrl(figure.bucket, path)
    }

    /** URL signée temporaire pour les buckets privés. */
    private fun signedUrl(bucket: String, encodedPath: String): String {
        val connection = URL(
            "${SupabaseConfig.BASE_URL}/storage/v1/object/sign/$bucket/$encodedPath"
        ).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            ci.kalyno.app.data.auth.AuthHeader.apply(connection)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("""{"expiresIn":$SIGN_TTL_SECONDS}""".toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("Storage HTTP $code: $detail")
            }
            val relative = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                .getString("signedURL")
            return when {
                relative.startsWith("http") -> relative
                relative.startsWith("/storage/v1") -> SupabaseConfig.BASE_URL + relative
                relative.startsWith("/") -> "${SupabaseConfig.BASE_URL}/storage/v1$relative"
                else -> "${SupabaseConfig.BASE_URL}/storage/v1/$relative"
            }
        } finally {
            connection.disconnect()
        }
    }
}
