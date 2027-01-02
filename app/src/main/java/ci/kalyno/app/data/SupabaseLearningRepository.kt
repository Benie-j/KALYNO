package ci.kalyno.app.data

import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LearningCard(
    val id: String,
    val capsuleId: String?,
    val kind: String,
    val front: String,
    val back: String?,
    val choices: List<String>,
    val correctIndex: Int?,
    val explanation: String?,
    /** Bonnes réponses d'un QCM à choix multiples (colonne `correct_indices`, optionnelle). */
    val correctIndices: List<Int> = emptyList(),
    /** Réponse de référence rédigée par l'admin (colonne `admin_reference`, optionnelle). */
    val adminReference: String? = null,
    /** Date de modification en base : évite de retélécharger une carte inchangée. */
    val updatedAt: String? = null
)

/**
 * Figure (schéma, graphique, image du cours) rattachée à un bloc de leçon.
 * L'image vit dans un bucket privé : on ne garde ici que son chemin, l'URL signée est demandée à l'affichage.
 * [aspectRatio] = largeur / hauteur (sert à réserver la place avant le chargement) ; null si inconnu.
 */
data class LearningFigure(
    val id: String,
    val bucket: String = "",
    val storagePath: String = "",
    val aspectRatio: Float? = null,
    val description: String? = null,
    val order: Int = 0,
    /**
     * Identifiants des placements de cette figure dans la capsule. Le repère `[[figure:<id>]]` écrit dans le texte
     * porte l'identifiant du placement (kalyno-figures) ou celui de la figure : les deux sont reconnus.
     */
    val placementIds: Set<String> = emptySet(),
    /**
     * Figure vectorielle (schéma tracé dans le PDF) : JSON `{v:1, w, h, shapes:[...]}` de `capsule_vector_figures_v`.
     * Si renseigné, la figure se dessine (Canvas) ; [bucket] et [storagePath] restent alors vides.
     */
    val vectorSpec: String? = null
) {
    val isVector: Boolean get() = vectorSpec != null
}

/**
 * Lit les lignes de la vue `capsule_figures_v` et les range par capsule, dans l'ordre d'affichage.
 * Les lignes sans identifiant, sans capsule ou sans chemin d'image sont ignorées.
 */
internal fun parseFigureRows(rows: JSONArray): Map<String, List<LearningFigure>> {
    fun JSONObject.text(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    val result = LinkedHashMap<String, MutableList<LearningFigure>>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val capsuleId = row.text("capsule_id") ?: continue
        val figureId = row.text("figure_id") ?: continue
        val path = row.text("storage_path") ?: continue
        val ratio = row.optDouble("aspect_ratio", Double.NaN)
        result.getOrPut(capsuleId) { mutableListOf() }.add(
            LearningFigure(
                id = figureId,
                bucket = row.text("bucket") ?: "kalyno-documents",
                storagePath = path,
                aspectRatio = if (ratio.isNaN() || ratio <= 0.0) null else ratio.toFloat(),
                description = row.text("description"),
                order = row.optInt("display_order", i)
            )
        )
    }
    return result.mapValues { (_, list) -> list.sortedBy { it.order } }
}

/**
 * Lit les lignes de la vue `capsule_vector_figures_v` (figures vectorielles du cours) et les range par capsule,
 * dans l'ordre d'affichage. Les lignes sans identifiant, sans capsule ou sans tracé sont ignorées.
 * Le `spec` reste du JSON brut : il n'est interprété qu'à l'affichage.
 */
internal fun parseVectorFigureRows(rows: JSONArray): Map<String, List<LearningFigure>> {
    fun JSONObject.text(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    val result = LinkedHashMap<String, MutableList<LearningFigure>>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val capsuleId = row.text("capsule_id") ?: continue
        val figureId = row.text("figure_id") ?: continue
        val spec = row.optJSONObject("spec") ?: continue
        if ((spec.optJSONArray("shapes")?.length() ?: 0) == 0) continue
        val ratio = row.optDouble("aspect_ratio", Double.NaN)
        result.getOrPut(capsuleId) { mutableListOf() }.add(
            LearningFigure(
                id = figureId,
                aspectRatio = if (ratio.isNaN() || ratio <= 0.0) null else ratio.toFloat(),
                description = row.text("label"),
                order = row.optInt("display_order", i),
                vectorSpec = spec.toString()
            )
        )
    }
    return result.mapValues { (_, list) -> list.sortedBy { it.order } }
}

/**
 * Ajoute à chaque figure l'identifiant de ses placements, d'après les lignes de la vue `capsule_figure_placements_v`
 * (capsule_id, placement_id, figure_id). Lignes incomplètes ignorées ; sans ligne, les figures sont rendues telles quelles.
 */
internal fun attachPlacementIds(
    figures: Map<String, List<LearningFigure>>,
    rows: JSONArray
): Map<String, List<LearningFigure>> {
    if (figures.isEmpty() || rows.length() == 0) return figures
    fun JSONObject.text(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    val byCapsuleAndFigure = HashMap<Pair<String, String>, MutableSet<String>>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val capsuleId = row.text("capsule_id") ?: continue
        val figureId = row.text("figure_id") ?: continue
        val placementId = row.text("placement_id") ?: continue
        byCapsuleAndFigure.getOrPut(capsuleId to figureId) { linkedSetOf() }.add(placementId)
    }
    return figures.mapValues { (capsuleId, list) ->
        list.map { figure ->
            val ids = byCapsuleAndFigure[capsuleId to figure.id]
            if (ids.isNullOrEmpty()) figure else figure.copy(placementIds = ids)
        }
    }
}

data class LearningCapsule(
    val id: String,
    val title: String,
    val body: String,
    val minutes: Int,
    val cards: List<LearningCard>,
    /**
     * Type de bloc configuré par l'admin : "intro", "text", "rule" (formule / règle d'or),
     * "tip" (astuce) ou "pitfall" (piège à éviter). "text" par défaut : si la colonne `kind`
     * n'existe pas encore côté back-end, l'app reste 100 % fonctionnelle.
     */
    val kind: String = "text",
    /** Séance de la leçon à laquelle appartient le bloc ; null = bloc hors séance (leçons créées avant les séances). */
    val sessionId: String? = null,
    /** Figures du bloc, dans l'ordre d'affichage (vide si aucune ou si la vue `capsule_figures_v` n'existe pas encore). */
    val figures: List<LearningFigure> = emptyList(),
    val updatedAt: String? = null
)

/** Séance d'une leçon (Séance 1, Séance 2…) : étape chronologique regroupant plusieurs blocs. */
/** [isAvailable] = false : séance masquée aux élèves par l'admin (true si la colonne n'existe pas encore). */
data class LearningSession(val id: String, val title: String, val isAvailable: Boolean = true)

data class LearningChapter(
    val id: String,
    val title: String,
    val capsules: List<LearningCapsule>,
    val cards: List<LearningCard>,
    /** Smart Tag choisi par l'admin ("urgent", "populaire", texte libre…) ; null si absent. */
    val tag: String? = null,
    /** Thème (chapitre global) auquel appartient la leçon ; null tant que l'admin ne l'a pas rangée. */
    val themeId: String? = null,
    /** Séances de la leçon, dans l'ordre chronologique défini par l'admin (vide pour les anciennes leçons). */
    val sessions: List<LearningSession> = emptyList(),
    /** Notes et ressources complémentaires facultatives saisies par l'admin ; null si absentes. */
    val complement: String? = null
)

/** Thème = chapitre global d'une discipline, qui regroupe plusieurs leçons. */
data class LearningTheme(val id: String, val title: String)

data class LearningSubject(
    val id: String,
    val name: String,
    val chapters: List<LearningChapter>,
    /** Clé d'icône vectorielle choisie par l'admin ; null = icône par défaut. */
    val iconKey: String? = null,
    val themes: List<LearningTheme> = emptyList(),
    /** Hérité, plus jamais lu ni affiché (l'interface n'utilise plus d'emoji). */
    val emoji: String = ""
)

class SupabaseLearningRepository {

    /**
     * @param reuse leçons inchangées, reprises du cache sans retéléchargement.
     * @param onIncomplete reçoit l'identifiant d'une leçon dont les figures n'ont pas pu être lues.
     */
    suspend fun loadPublishedContent(
        levelId: String,
        reuse: Map<String, LearningChapter> = emptyMap(),
        onIncomplete: (String) -> Unit = {},
        previous: Map<String, LearningChapter> = emptyMap(),
        onProgress: (Float) -> Unit = {}
    ): List<LearningSubject> =
        withContext(Dispatchers.IO) {
            // Au plus 6 leçons en cours de téléchargement à la fois
            val permits = Semaphore(6)
            try {
                val subjects = loadSubjectRows(levelId)

                val done = AtomicInteger()
                coroutineScope {
                    // Toutes les listes de leçons d'abord : la barre connaît le vrai total
                    val rowsBySubject = List(subjects.length()) { i ->
                        async { loadChapterRows(subjects.getJSONObject(i).getString("id")) }
                    }.awaitAll()
                    val total = rowsBySubject.sumOf { it.length() }.coerceAtLeast(1)

                    List(subjects.length()) { i ->
                        async {
                            val subject = subjects.getJSONObject(i)
                            val subjectId = subject.getString("id")

                            val chapterRows = rowsBySubject[i]

                            val chapters = coroutineScope {
                                List(chapterRows.length()) { j ->
                                    async {
                                        permits.withPermit {
                                            val chapter = chapterRows.getJSONObject(j)
                                            val chapterId = chapter.getString("id")
                                            // Leçon inchangée : contenu repris du cache, titre et rangement à jour
                                            reuse[chapterId]?.copy(
                                                title = chapter.optString("title", ""),
                                                tag = chapter.textOrNull("tag"),
                                                themeId = chapter.textOrNull("theme_id"),
                                                complement = chapter.textOrNull("complement")
                                            ) ?: downloadChapter(chapter, previous[chapterId], onIncomplete)
                                        }.also {
                                            onProgress(done.incrementAndGet().toFloat() / total)
                                        }
                                    }
                                }.awaitAll()
                            }

                            val themeRows = loadThemeRows(subjectId)
                            val themes = buildList {
                                for (t in 0 until themeRows.length()) {
                                    val row = themeRows.getJSONObject(t)
                                    add(LearningTheme(id = row.getString("id"), title = row.optString("title", "")))
                                }
                            }

                            LearningSubject(
                                id = subjectId,
                                name = subject.optString("name", ""),
                                chapters = chapters,
                                iconKey = subject.textOrNull("icon_key"),
                                themes = themes
                            )
                        }
                    }.awaitAll()
                }
            } catch (e: CancellationException) {
                throw e
            }
        }

    private fun downloadChapter(
        chapter: JSONObject,
        previous: LearningChapter?,
        onIncomplete: (String) -> Unit
    ): LearningChapter {
        val chapterId = chapter.getString("id")
                                val capsuleRows = loadCapsuleDelta(chapterId, previous)
                                val sessions = loadSessions(chapterId)

                                val cards = loadCardsDelta(chapterId, previous)
                                val figuresByCapsule = loadFigures(
                                    List(capsuleRows.length()) { capsuleRows.getJSONObject(it).getString("id") }
                                ) { onIncomplete(chapterId) }

                                val capsules = buildList {
                                    for (k in 0 until capsuleRows.length()) {
                                        val capsule = capsuleRows.getJSONObject(k)
                                        val capsuleId = capsule.getString("id")

                                        val old = capsuleRows.getJSONObject(k).takeIf { it.has(REUSED) }
                                            ?.let { previous?.capsules?.firstOrNull { c -> c.id == capsuleId } }
                                        if (old != null) {
                                            add(old.copy(
                                                cards = cards.filter { it.capsuleId == capsuleId },
                                                figures = figuresByCapsule[capsuleId].orEmpty()
                                            ))
                                            continue
                                        }

                                        add(
                                            LearningCapsule(
                                                id = capsuleId,
                                                title = capsule.optString("title", ""),
                                                body = capsule.optString("body", ""),
                                                minutes = capsule.optInt("minutes", 0),
                                                cards = cards.filter {
                                                    it.capsuleId == capsuleId
                                                },
                                                kind = capsule.optString("kind", "text")
                                                    .takeUnless {
                                                        it.isBlank() || it.equals("null", ignoreCase = true)
                                                    } ?: "text",
                                                sessionId = capsule.textOrNull("session_id"),
                                                figures = figuresByCapsule[capsuleId].orEmpty(),
                                                updatedAt = capsule.textOrNull("updated_at")
                                            )
                                        )
                                    }
                                }

        return LearningChapter(
            id = chapterId,
            title = chapter.optString("title", ""),
            capsules = capsules,
            cards = cards,
            tag = chapter.textOrNull("tag"),
            themeId = chapter.textOrNull("theme_id"),
            sessions = sessions,
            complement = chapter.textOrNull("complement")
        )
    }

    /** Version de chaque leçon (tenue par la base) ; vide si indisponible : tout est alors retéléchargé. */
    suspend fun loadChapterVersions(): Map<String, Long> = withContext(Dispatchers.IO) {
        try {
            val rows = getArray("content_chapter_versions?select=chapter_id,version&limit=1000")
            List(rows.length()) { rows.getJSONObject(it) }
                .associate { it.getString("chapter_id") to it.getLong("version") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Numéro de version du contenu publié (augmenté par la base à chaque modification de l'admin) ; null si indisponible. */
    suspend fun loadContentVersion(): Long? = withContext(Dispatchers.IO) {
        try {
            val rows = getArray("content_meta?select=version&id=eq.1")
            if (rows.length() == 0) null else rows.getJSONObject(0).optLong("version", -1L).takeIf { it >= 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Toutes les annonces « à la une » actives pour cette classe, dans l'ordre de l'admin (10 au maximum). */
    suspend fun loadBanners(levelId: String): List<ExplorerBanner> = withContext(Dispatchers.IO) {
        try {
            val rows = getArray(
                "explorer_banners?select=id,title,subtitle,button_label,chapter_id,level_id" +
                    "&is_active=eq.true&or=(level_id.is.null,level_id.eq.${enc(levelId)})" +
                    "&order=position.asc&limit=10"
            )
            (0 until rows.length()).mapNotNull { i ->
                val row = rows.getJSONObject(i)
                val title = row.textOrNull("title") ?: return@mapNotNull null
                ExplorerBanner(
                    id = row.optString("id"),
                    title = title,
                    subtitle = row.textOrNull("subtitle"),
                    buttonLabel = row.textOrNull("button_label"),
                    chapterId = row.textOrNull("chapter_id")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Bannière « à la une » de l'admin pour cette classe. Table facultative : jamais d'erreur visible. */
    suspend fun loadBanner(levelId: String): ExplorerBanner? = withContext(Dispatchers.IO) {
        try {
            val rows = getArray(
                "explorer_banners?select=id,title,subtitle,button_label,chapter_id,level_id" +
                    "&is_active=eq.true&or=(level_id.is.null,level_id.eq.${enc(levelId)})" +
                    "&order=position.asc&limit=1"
            )
            if (rows.length() == 0) {
                null
            } else {
                val row = rows.getJSONObject(0)
                val title = row.textOrNull("title")
                if (title == null) {
                    null
                } else {
                    ExplorerBanner(
                        id = row.optString("id"),
                        title = title,
                        subtitle = row.textOrNull("subtitle"),
                        buttonLabel = row.textOrNull("button_label"),
                        chapterId = row.textOrNull("chapter_id")
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Niveau de colonnes que la table `chapters` sait servir : 3 = tag + theme_id + complement, 2 = tag + theme_id,
     * 1 = tag, 0 = rien.
     * On descend d'un cran dès que le back-end répond HTTP 400 (colonne inconnue) : l'app reste fonctionnelle
     * même si la migration SQL n'est pas encore passée.
     */
    @Volatile
    private var chapterColumnsLevel = 3

    private fun loadChapterRows(subjectId: String): JSONArray {
        val filter = "&subject_id=eq.${enc(subjectId)}&status=eq.published&order=position.asc"
        while (true) {
            val columns = when (chapterColumnsLevel) {
                3 -> "id,title,position,tag,theme_id,complement"
                2 -> "id,title,position,tag,theme_id"
                1 -> "id,title,position,tag"
                else -> "id,title,position"
            }
            try {
                return getArray("chapters?select=$columns$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true && chapterColumnsLevel > 0) {
                    chapterColumnsLevel--
                } else {
                    throw e
                }
            }
        }
    }

    /** Faux dès qu'on sait que la table `subjects` n'a pas (encore) la colonne `icon_key`. */
    @Volatile
    private var subjectIconSupported = true

    private fun loadSubjectRows(levelId: String): JSONArray {
        val filter = "&level_id=eq.${enc(levelId)}&is_active=eq.true&order=position.asc"
        if (subjectIconSupported) {
            try {
                return getArray("subjects?select=id,name,icon_key,position$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true) subjectIconSupported = false else throw e
            }
        }
        return getArray("subjects?select=id,name,position$filter")
    }

    /** Thèmes publiés d'une discipline. Table facultative : absente (404) ou non migrée (400) = aucun thème. */
    @Volatile
    private var themesSupported = true

    private fun loadThemeRows(subjectId: String): JSONArray {
        if (!themesSupported) return JSONArray()
        return try {
            getArray(
                "themes?select=id,title,position&subject_id=eq.${enc(subjectId)}" +
                    "&status=eq.published&order=position.asc"
            )
        } catch (e: IOException) {
            val message = e.message.orEmpty()
            if (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400")) {
                themesSupported = false
                JSONArray()
            } else {
                throw e
            }
        }
    }

    /** Faux dès qu'on sait que la table `levels` n'a pas (encore) les colonnes cycle / icon_key / tagline. */
    @Volatile
    private var levelExtrasSupported = true

    /** Classes et séries actives publiées par l'admin (Tle A1, Tle A2, Tle C…). */
    suspend fun loadLevels(): List<LevelInfo> = withContext(Dispatchers.IO) {
        val filter = "&is_active=eq.true&order=position.asc"
        val rows = if (levelExtrasSupported) {
            try {
                getArray("levels?select=id,label,position,cycle,icon_key,tagline$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true) {
                    levelExtrasSupported = false
                    getArray("levels?select=id,label,position$filter")
                } else {
                    throw e
                }
            }
        } else {
            getArray("levels?select=id,label,position$filter")
        }

        buildList {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val id = row.getString("id")
                add(
                    LevelInfo(
                        id = id,
                        label = row.textOrNull("label") ?: id,
                        // Repli d'affichage uniquement : le vrai groupe vient de la colonne `cycle` de l'admin
                        cycle = row.textOrNull("cycle") ?: if (id.startsWith("TLE", ignoreCase = true)) "BAC" else "BEPC",
                        iconKey = row.textOrNull("icon_key"),
                        tagline = row.textOrNull("tagline"),
                        position = row.optInt("position", i)
                    )
                )
            }
        }
    }

    private fun JSONObject.textOrNull(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }

    /** Colonnes que la table `capsules` sait servir : 2 = kind + session_id, 1 = kind, 0 = rien (HTTP 400 = colonne inconnue). */
    @Volatile
    private var capsuleColumnsLevel = 2

    /**
     * Charge les blocs d'une leçon. On demande d'abord `kind` et `session_id` ; si le back-end ne les
     * connaît pas encore (HTTP 400), on descend d'un cran sans casser l'écran.
     */
    private fun loadCapsuleRows(filter: String): JSONArray {
        while (true) {
            val columns = when (capsuleColumnsLevel) {
                2 -> "id,title,body,minutes,position,kind,session_id,updated_at"
                1 -> "id,title,body,minutes,position,kind"
                else -> "id,title,body,minutes,position"
            }
            try {
                return getArray("capsules?select=$columns$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true && capsuleColumnsLevel > 0) {
                    capsuleColumnsLevel--
                } else {
                    throw e
                }
            }
        }
    }

    /** Séances d'une leçon. Table facultative : absente (404) ou non migrée (400) = aucune séance, rien ne casse. */
    @Volatile
    private var sessionsSupported = true

    /** Faux dès qu'on sait que `lesson_sessions` n'a pas (encore) la colonne `is_available`. */
    @Volatile
    private var sessionAvailabilitySupported = true

    private fun loadSessionRows(chapterId: String): JSONArray {
        val filter = "&chapter_id=eq.${enc(chapterId)}&order=position.asc"
        if (sessionAvailabilitySupported) {
            try {
                return getArray("lesson_sessions?select=id,title,position,is_available$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true) sessionAvailabilitySupported = false else throw e
            }
        }
        return getArray("lesson_sessions?select=id,title,position$filter")
    }

    private fun loadSessions(chapterId: String): List<LearningSession> {
        if (!sessionsSupported) return emptyList()
        return try {
            val rows = loadSessionRows(chapterId)
            List(rows.length()) { i ->
                val row = rows.getJSONObject(i)
                LearningSession(
                    id = row.getString("id"),
                    title = row.optString("title", "").trim(),
                    // Colonne absente ou nulle : séance considérée disponible (comportement historique)
                    isAvailable = if (row.isNull("is_available")) true else row.optBoolean("is_available", true)
                )
            }
        } catch (e: IOException) {
            val message = e.message.orEmpty()
            if (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400")) {
                sessionsSupported = false
                emptyList()
            } else {
                throw e
            }
        }
    }

    /** Faux dès qu'on sait que la vue `capsule_figures_v` n'existe pas (404) ou n'est pas migrée (400). */
    @Volatile
    private var figuresSupported = true

    /**
     * Toutes les figures des blocs d'une leçon : images, puis figures vectorielles, par capsule.
     * Les deux lectures sont indépendantes : si l'une échoue, l'autre s'affiche quand même.
     */
    private fun loadFigures(capsuleIds: List<String>, onFailure: () -> Unit): Map<String, List<LearningFigure>> {
        val images = loadImageFigures(capsuleIds, onFailure)
        val vectors = loadVectorFigures(capsuleIds, onFailure)
        if (vectors.isEmpty()) return images
        if (images.isEmpty()) return vectors
        return (images.keys + vectors.keys).associateWith { id -> images[id].orEmpty() + vectors[id].orEmpty() }
    }

    /**
     * Images des blocs d'une leçon, en une seule requête. Facultatif : toute erreur donne « aucune figure »,
     * la leçon s'affiche quand même (le texte ne dépend jamais des figures).
     */
    private fun loadImageFigures(capsuleIds: List<String>, onFailure: () -> Unit): Map<String, List<LearningFigure>> {
        if (!figuresSupported || capsuleIds.isEmpty()) return emptyMap()
        return try {
            val rows = getArray(
                "capsule_figures_v?select=capsule_id,figure_id,bucket,storage_path,aspect_ratio,description,display_order" +
                    "&capsule_id=in.(${capsuleIds.joinToString(",")})&order=capsule_id.asc,display_order.asc"
            )
            attachPlacementIds(parseFigureRows(rows), loadPlacementRows(capsuleIds, onFailure))
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (e is IOException && (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400"))) {
                figuresSupported = false
            } else {
                onFailure()
            }
            emptyMap()
        }
    }

    /** Faux dès qu'on sait que la vue `capsule_vector_figures_v` n'existe pas (404) ou n'est pas migrée (400). */
    @Volatile
    private var vectorFiguresSupported = true

    /**
     * Figures vectorielles des blocs d'une leçon, en une seule requête. Facultatif : toute erreur donne « aucune figure ».
     */
    private fun loadVectorFigures(capsuleIds: List<String>, onFailure: () -> Unit): Map<String, List<LearningFigure>> {
        if (!vectorFiguresSupported || capsuleIds.isEmpty()) return emptyMap()
        return try {
            parseVectorFigureRows(
                getArray(
                    "capsule_vector_figures_v?select=capsule_id,figure_id,label,spec,aspect_ratio,display_order" +
                        "&capsule_id=in.(${capsuleIds.joinToString(",")})&order=capsule_id.asc,display_order.asc"
                )
            )
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (e is IOException && (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400"))) {
                vectorFiguresSupported = false
            } else {
                onFailure()
            }
            emptyMap()
        }
    }

    /** Faux dès qu'on sait que la vue `capsule_figure_placements_v` n'existe pas (404) ou n'est pas migrée (400). */
    @Volatile
    private var placementsSupported = true

    /** Placements des figures (pour relier les repères du texte aux images). Facultatif : toute erreur donne « aucun ». */
    private fun loadPlacementRows(capsuleIds: List<String>, onFailure: () -> Unit): JSONArray {
        if (!placementsSupported) return JSONArray()
        return try {
            getArray(
                "capsule_figure_placements_v?select=capsule_id,placement_id,figure_id" +
                    "&capsule_id=in.(${capsuleIds.joinToString(",")})"
            )
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (e is IOException && (message.startsWith("Supabase HTTP 404") || message.startsWith("Supabase HTTP 400"))) {
                placementsSupported = false
            } else {
                onFailure()
            }
            JSONArray()
        }
    }

    /** Faux dès qu'on sait que la table `cards` n'a pas (encore) la colonne `correct_indices`. */
    @Volatile
    private var cardMultiAnswerSupported = true

    /** Faux dès qu'on sait que la table `cards` n'a pas (encore) la colonne `admin_reference`. */
    @Volatile
    private var cardReferenceSupported = true

    private fun readIndices(array: JSONArray?): List<Int> =
        if (array == null) emptyList() else List(array.length()) { array.optInt(it, -1) }.filter { it >= 0 }

    /**
     * Cartes d'un chapitre. Une colonne optionnelle absente côté serveur donne HTTP 400 : on retente
     * alors avec moins de colonnes (du plus complet au plus simple) et on s'en souvient jusqu'au
     * prochain lancement, pour ne payer l'échec qu'une fois.
     */
    private fun loadCardRows(filter: String): JSONArray {
        val base = "cards?select=id,capsule_id,kind,front,back,choices,correct_index,explanation,position,updated_at"
        if (cardMultiAnswerSupported && cardReferenceSupported) {
            try {
                return getArray("$base,correct_indices,admin_reference$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true) cardReferenceSupported = false else throw e
            }
        }
        if (cardMultiAnswerSupported) {
            try {
                return getArray("$base,correct_indices$filter")
            } catch (e: IOException) {
                if (e.message?.startsWith("Supabase HTTP 400") == true) {
                    cardMultiAnswerSupported = false
                } else {
                    throw e
                }
            }
        }
        return getArray("$base$filter")
    }

    private fun chapterFilter(chapterId: String) = "&chapter_id=eq.${enc(chapterId)}&order=position.asc"

    /** Identifiants et dates seulement : quelques octets par ligne. */
    private fun loadStamps(table: String, chapterId: String): List<Pair<String, String?>> {
        val rows = getArray("$table?select=id,updated_at${chapterFilter(chapterId)}")
        return List(rows.length()) { rows.getJSONObject(it).let { r -> r.getString("id") to r.textOrNull("updated_at") } }
    }

    /** Ne télécharge que les cartes nouvelles ou modifiées ; les cartes supprimées disparaissent. */
    private fun loadCardsDelta(chapterId: String, previous: LearningChapter?): List<LearningCard> {
        val known = previous?.cards.orEmpty().filter { it.updatedAt != null }.associateBy { it.id }
        if (known.isEmpty()) return parseCards(loadCardRows(chapterFilter(chapterId)))
        val stamps = loadStamps("cards", chapterId)
        val changed = stamps.filter { (id, at) -> known[id]?.updatedAt != at }.map { it.first }
        val fresh = changed.chunked(60)
            .flatMap { ids -> parseCards(loadCardRows("&id=in.(${ids.joinToString(",") { enc(it) }})")) }
            .associateBy { it.id }
        return stamps.mapNotNull { (id, _) -> fresh[id] ?: known[id] }
    }

    /** Même principe pour les blocs de cours : un bloc inchangé est marqué [REUSED] et repris du cache. */
    private fun loadCapsuleDelta(chapterId: String, previous: LearningChapter?): JSONArray {
        val known = previous?.capsules.orEmpty().filter { it.updatedAt != null }.associateBy { it.id }
        if (known.isEmpty()) return loadCapsuleRows(chapterFilter(chapterId))
        val stamps = loadStamps("capsules", chapterId)
        val changed = stamps.filter { (id, at) -> known[id]?.updatedAt != at }.map { it.first }
        val fresh = HashMap<String, JSONObject>()
        changed.chunked(60).forEach { ids ->
            val rows = loadCapsuleRows("&id=in.(${ids.joinToString(",") { enc(it) }})")
            for (i in 0 until rows.length()) rows.getJSONObject(i).let { fresh[it.getString("id")] = it }
        }
        return JSONArray().apply {
            stamps.forEach { (id, _) ->
                val row = fresh[id] ?: if (id in known) JSONObject().put("id", id).put(REUSED, true) else null
                if (row != null) put(row)
            }
        }
    }

    private fun parseCards(rows: JSONArray): List<LearningCard> {

        return buildList {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val rawChoices = row.optJSONArray("choices")
                val choices = if (rawChoices == null) {
                    emptyList()
                } else {
                    List(rawChoices.length()) { index ->
                        rawChoices.optString(index)
                    }
                }

                add(
                    LearningCard(
                        id = row.getString("id"),
                        capsuleId = if (row.isNull("capsule_id")) {
                            null
                        } else {
                            row.optString("capsule_id").takeIf { it.isNotBlank() }
                        },
                        kind = row.optString("kind", "flashcard"),
                        front = row.optString("front", ""),
                        back = if (row.isNull("back")) {
                            null
                        } else {
                            row.optString("back")
                        },
                        choices = choices,
                        correctIndex = if (row.isNull("correct_index")) {
                            null
                        } else {
                            row.optInt("correct_index")
                        },
                        explanation = if (row.isNull("explanation")) {
                            null
                        } else {
                            row.optString("explanation")
                        },
                        correctIndices = readIndices(row.optJSONArray("correct_indices")),
                        adminReference = if (row.isNull("admin_reference")) {
                            null
                        } else {
                            row.optString("admin_reference").trim().takeIf { it.isNotEmpty() }
                        },
                        updatedAt = row.textOrNull("updated_at")
                    )
                )
            }
        }
    }

    private val REUSED = "_cache"

    private fun getArray(path: String): JSONArray =
        JSONArray(get(path))

    private fun get(path: String): String {
        val connection = URL(
            "${SupabaseConfig.BASE_URL}/rest/v1/$path"
        ).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty(
                "apikey",
                SupabaseConfig.PUBLISHABLE_KEY
            )
            ci.kalyno.app.data.auth.AuthHeader.apply(connection)
            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()

                throw IOException("Supabase HTTP $code: $detail")
            }

            return connection.inputStream
                .bufferedReader()
                .use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8")
}
