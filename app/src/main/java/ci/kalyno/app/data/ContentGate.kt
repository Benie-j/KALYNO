package ci.kalyno.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import ci.kalyno.app.ui.explorer.LearningContentCache

/** Avancement du téléchargement en cours, pour l'écran de préparation. */
object ContentProgress {
    val value = MutableStateFlow(0f)
}

/**
 * Évite de retélécharger tout le programme à chaque rafraîchissement.
 *
 * Supabase tient un numéro de version du contenu (table content_meta) que la base augmente toute seule
 * à chaque modification de l'admin. Ici :
 * - version inchangée et contenu en cache : aucun téléchargement (une seule petite requête) ;
 * - version différente (ou première fois) : téléchargement complet, puis la version est mémorisée.
 *
 * Si content_meta n'existe pas encore (SQL pas lancé), l'ancien comportement est conservé, mais le contenu
 * n'est pas retéléchargé plus d'une fois par [FALLBACK_MIN_INTERVAL_MS].
 */
class ContentGate(context: Context) {

    /** [revision] change à chaque nouveau contenu écrit, même par la synchronisation en arrière-plan. */
    class Loaded(val subjects: List<LearningSubject>, val revision: Long)

    private val remote = SupabaseLearningRepository()
    private val cache = LearningContentCache(context.applicationContext)
    private val prefs = context.applicationContext.getSharedPreferences("kalyno_content_gate", Context.MODE_PRIVATE)

    /** Contenu déjà sur le téléphone, sans aucun réseau. */
    fun cached(levelId: String): List<LearningSubject>? = cache.read(levelId)?.takeIf { it.isNotEmpty() }

    // Un seul téléchargement à la fois : les écrans attendent celui en cours au lieu d'en lancer un second
    suspend fun load(levelId: String): Loaded = withContext(Dispatchers.IO) { lock.withLock { loadLocked(levelId) } }

    private suspend fun loadLocked(levelId: String): Loaded {
        val now = System.currentTimeMillis()
        val cached = cache.read(levelId)?.takeIf { it.isNotEmpty() }
        val version = remote.loadContentVersion() // lue AVANT le téléchargement : une modification en cours sera reprise au tour suivant

        if (cached != null) {
            val known = prefs.getLong(versionKey(levelId), NONE)
            val fetchedAt = prefs.getLong(fetchedKey(levelId), 0L)
            if (version != null && version == known) return Loaded(cached, fetchedAt)
            if (version == null && now - fetchedAt < FALLBACK_MIN_INTERVAL_MS) return Loaded(cached, fetchedAt)
        }

        // Seules les leçons dont la version a changé sont retéléchargées
        val versions = remote.loadChapterVersions()
        val saved = runCatching { JSONObject(prefs.getString(chaptersKey(levelId), "{}")!!) }.getOrDefault(JSONObject())
        val reuse = cached.orEmpty().flatMap { it.chapters }
            .filter { versions[it.id] != null && saved.optLong(it.id, NONE) == versions[it.id] }
            .associateBy { it.id }

        val incomplete = ConcurrentHashMap.newKeySet<String>()
        val previous = cached.orEmpty().flatMap { it.chapters }.associateBy { it.id }
        ContentProgress.value.value = 0f
        val fresh = remote.loadPublishedContent(
            levelId, reuse,
            onIncomplete = { incomplete.add(it) },
            previous = previous,
            onProgress = { p -> ContentProgress.value.update { maxOf(it, p) } }
        )
        cache.write(levelId, fresh)

        val kept = JSONObject()
        fresh.flatMap { it.chapters }.filter { it.id !in incomplete }
            .forEach { chapter -> versions[chapter.id]?.let { kept.put(chapter.id, it) } }
        prefs.edit()
            // Figures manquantes : on ne valide pas la version globale, pour réessayer au prochain passage
            .putLong(versionKey(levelId), if (incomplete.isEmpty()) version ?: NONE else NONE)
            .putLong(fetchedKey(levelId), now)
            .putString(chaptersKey(levelId), kept.toString())
            .apply()
        return Loaded(fresh, now)
    }

    private fun versionKey(levelId: String) = "v$FORMAT:version:$levelId"
    private fun fetchedKey(levelId: String) = "v$FORMAT:fetched:$levelId"

    private fun chaptersKey(levelId: String) = "v$FORMAT:chapters:$levelId"

    private companion object {
        val lock = Mutex()
        const val NONE = -1L
        /** À changer si le format du cache évolue : force un nouveau téléchargement. */
        const val FORMAT = 2
        const val FALLBACK_MIN_INTERVAL_MS = 10 * 60 * 1000L
    }
}
