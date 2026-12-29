package ci.kalyno.app.ui.exercises

import androidx.activity.compose.BackHandler
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.KalynoRing
import ci.kalyno.app.ui.components.DriftingBlob
import ci.kalyno.app.ui.components.ConfettiBurst
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import ci.kalyno.app.ui.theme.KalynoLightBlue
import ci.kalyno.app.ui.theme.KalynoYellow

import ci.kalyno.app.data.LearningSubject
import ci.kalyno.app.data.SupabaseLearningRepository
import ci.kalyno.app.ui.explorer.LearningContentCache
import ci.kalyno.app.ui.explorer.RichText
import android.content.Context
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.auth.AuthStore
import ci.kalyno.app.data.dashboard.KalynoDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch

private class GeneratedExerciseApi(private val context: Context) {

    private val authStore = AuthStore(context)

    private class HttpStatusException(
        val status: Int,
        message: String,
        val body: String = ""
    ) : Exception(message)

    private suspend fun refreshSession(): ci.kalyno.app.data.auth.AuthSession {
        val oldSession = authStore.session()
            ?: throw IllegalStateException("Reconnecte-toi à ton compte pour accéder aux exercices.")

        return try {
            authStore.refreshSession(oldSession.accessToken)
        } catch (e: Exception) {
            throw IllegalStateException(
                "Ta session ne peut plus être renouvelée. Déconnecte-toi puis reconnecte-toi.",
                e
            )
        }
    }

    private suspend fun request(body: JSONObject, readTimeoutMs: Int = 60000): JSONObject {
        var session = authStore.session()
            ?: throw IllegalStateException("Connecte-toi à ton compte pour accéder aux exercices.")

        // Renouvellement préventif si le jeton approche de son expiration.
        if (session.expiresAtMillis <= System.currentTimeMillis() + 60_000L) {
            session = refreshSession()
        }

        try {
            return requestWithToken(body, session.accessToken, readTimeoutMs)
        } catch (e: HttpStatusException) {
            if (e.status != 401) throw e

            // Le serveur refuse le jeton : renouvellement puis une seule nouvelle tentative.
            session = refreshSession()
            return requestWithToken(body, session.accessToken, readTimeoutMs)
        }
    }

    private suspend fun requestWithToken(
        body: JSONObject,
        accessToken: String,
        readTimeoutMs: Int
    ): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL("${SupabaseConfig.BASE_URL}/functions/v1/kalyno-generate")
            .openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $accessToken")

            connection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                ci.kalyno.app.data.ai.PaywallEvents.report(
                    runCatching { JSONObject(response).getJSONObject("error").getString("code") }.getOrDefault("")
                )
                throw HttpStatusException(code, "Erreur serveur ($code) : $response", response)
            }

            JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun list(): JSONObject =
        request(JSONObject().put("action", "list"))

    /**
     * Demande de génération faite par l'élève (seul déclencheur de l'IA).
     * [requestId] identifie le clic : le rejouer après un échec réseau ne crée jamais de doublon.
     * La génération peut durer plus d'une minute (plusieurs tentatives côté serveur).
     */
    suspend fun generate(
        requestId: String,
        subjectId: String,
        chapterId: String,
        sessionId: String?
    ): JSONObject = request(
        JSONObject()
            .put("action", "generate")
            .put("request_id", requestId)
            .put("subject_id", subjectId)
            .put("chapter_id", chapterId)
            .put("session_id", sessionId ?: JSONObject.NULL),
        readTimeoutMs = 170_000
    )

    /** Message lisible envoyé par le serveur (limite quotidienne, génération en cours, leçon vide…). */
    fun serverMessage(e: Throwable): String? {
        val body = (e as? HttpStatusException)?.body ?: return null
        return runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }
            .getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun submit(
        exerciseId: String,
        answer: JSONObject,
        attemptId: String
    ): JSONObject = request(
        JSONObject()
            .put("action", "submit")
            .put("exercise_id", exerciseId)
            .put("client_attempt_id", attemptId)
            .put("submitted_answer", answer)
    )
}

@Composable
fun GeneratedExercisesScreen(levelId: String? = null) {
    val context = LocalContext.current
    val api = remember { GeneratedExerciseApi(context) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    // Liste BRUTE (serveur ou cache) : jamais affichée telle quelle, toujours filtrée par classe (voir `exercises`)
    var raw by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selected by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var selectedChoices by remember { mutableStateOf(setOf<Int>()) }
    var freeAnswer by remember { mutableStateOf("") }
    var reasoningAnswer by remember { mutableStateOf("") }
    var tableAnswers by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var filter by remember { mutableStateOf("all") }
    // Disciplines dépliées : tout est plié par défaut ; l'état survit à l'ouverture d'un exercice
    var expandedSubjects by remember { mutableStateOf(setOf<String>()) }

    // Génération IA : uniquement à la demande de l'élève (bouton + choix matière / leçon / séance)
    var showGenerate by remember { mutableStateOf(false) }
    var generateSubject by remember { mutableStateOf<String?>(null) }
    var generating by remember { mutableStateOf(false) }
    var generateError by remember { mutableStateOf<String?>(null) }
    var generateNotice by remember { mutableStateOf<String?>(null) }
    var subjects by remember { mutableStateOf<List<LearningSubject>>(emptyList()) }
    var loadingSubjects by remember { mutableStateOf(false) }
    // Identifiant du clic : conservé après un échec pour rejouer sans doublon, renouvelé quand le choix change
    var pendingRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Lot qui vient d'être généré : le « défi suivant » reste dans cette leçon avant de piocher ailleurs
    var batchIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Disciplines de la classe déjà connues de Room (en plus du contenu publié chargé ci-dessous)
    var roomSubjectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scopeSubjectIds = remember(subjects, roomSubjectIds) { roomSubjectIds + subjects.map { it.id } }
    val scopeChapterIds = remember(subjects) { subjects.flatMap { s -> s.chapters.map { it.id } }.toSet() }

    /** Vrai seulement si l'exercice est PROUVÉ de la classe active : sinon il reste caché. */
    fun inScope(exercise: JSONObject): Boolean {
        val level = levelId ?: return false
        return ClassScope.belongs(exercise, level, scopeSubjectIds, scopeChapterIds)
    }

    // Seule liste utilisée par l'écran (rangement, compteurs, « exercice suivant ») : jamais d'autre classe
    val exercises: List<JSONObject> = remember(raw, levelId, scopeSubjectIds, scopeChapterIds) {
        raw.filter { inScope(it) }
    }

    val cache = remember {
        context.getSharedPreferences("generated_exercises_cache", Context.MODE_PRIVATE).also {
            // L'ancien cache unique mélangeait toutes les classes et tous les comptes : on le supprime
            it.edit().remove(ClassScope.LEGACY_CACHE_KEY).apply()
        }
    }
    val userId = remember { AuthStore(context).userId() }

    fun saveCache(items: List<JSONObject>) {
        val level = levelId ?: return
        cache.edit().putString(
            ClassScope.cacheKey(userId, level),
            JSONArray().apply { items.forEach { put(it) } }.toString()
        ).apply()
    }

    fun loadCache(): List<JSONObject> {
        val level = levelId ?: return emptyList()
        val stored = cache.getString(ClassScope.cacheKey(userId, level), null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(stored)
            (0 until array.length()).map { array.getJSONObject(it) }
        }.getOrDefault(emptyList())
    }

    fun isCompleted(exercise: JSONObject): Boolean =
        exercise.optString("status").lowercase() in setOf(
            "completed", "done", "submitted", "corrected", "finished"
        )

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                val response = api.list()
                val array = response.optJSONArray("exercises") ?: JSONArray()
                val items = (0 until array.length()).map { array.getJSONObject(it) }
                raw = items
                saveCache(items)
            } catch (e: Exception) {
                error = "Impossible de récupérer tes exercices. Réessaie dans un instant."
                if (raw.isEmpty()) raw = loadCache()
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        // Lecture du cache hors du fil principal : l'écran s'ouvre sans attendre
        raw = withContext(Dispatchers.IO) { loadCache() }
        refresh()
    }

    // Balayage ou retour dans l'appli : on redemande la liste (le premier passage est déjà couvert ci-dessus)
    val refreshTick by ci.kalyno.app.ui.main.AppRefresh.tick.collectAsState()
    val firstTick = remember { refreshTick }
    LaunchedEffect(refreshTick) { if (refreshTick != firstTick && !loading) refresh() }

    // Noms des disciplines, leçons et séances : cache local d'abord, réseau seulement si une leçon reste inconnue
    var catalog by remember { mutableStateOf(ExerciseCatalog.EMPTY) }
    var catalogFetched by remember { mutableStateOf(false) }

    LaunchedEffect(levelId) {
        val level = levelId ?: return@LaunchedEffect
        roomSubjectIds = withContext(Dispatchers.IO) {
            runCatching { KalynoDatabase.get(context).dashboardDao().subjectIdsForLevel(level).toSet() }
                .getOrDefault(emptySet())
        }
    }

    LaunchedEffect(levelId) {
        val level = levelId ?: return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) { LearningContentCache(context).read(level) }
        if (!cached.isNullOrEmpty()) {
            catalog = ExerciseCatalog(cached)
            subjects = cached
        }
    }

    LaunchedEffect(levelId, raw, catalog) {
        val level = levelId ?: return@LaunchedEffect
        if (catalogFetched || raw.isEmpty() || raw.all { catalog.knows(it) }) return@LaunchedEffect
        catalogFetched = true
        val fresh = withContext(Dispatchers.IO) {
            runCatching { SupabaseLearningRepository().loadPublishedContent(level) }.getOrNull()
        }
        if (!fresh.isNullOrEmpty()) {
            catalog = ExerciseCatalog(fresh)
            subjects = fresh
        }
    }

    // Ouverture de la feuille de choix : on charge le contenu publié s'il n'est pas déjà en cache
    LaunchedEffect(showGenerate, levelId) {
        val level = levelId
        if (!showGenerate || level == null || subjects.isNotEmpty()) return@LaunchedEffect
        loadingSubjects = true
        val fresh = withContext(Dispatchers.IO) {
            runCatching { SupabaseLearningRepository().loadPublishedContent(level) }.getOrNull()
        }
        if (!fresh.isNullOrEmpty()) {
            subjects = fresh
            catalog = ExerciseCatalog(fresh)
        }
        loadingSubjects = false
    }

    // Retour système : un exercice ouvert se referme et ramène à la liste (au lieu de quitter l'onglet)
    BackHandler(enabled = selected != null) {
        selected = null
        result = null
        error = null
    }

    fun openExercise(exercise: JSONObject) {
        selected = exercise
        result = null
        selectedChoices = emptySet()
        freeAnswer = ""
        reasoningAnswer = ""
        tableAnswers = emptyMap()
        error = null
    }

    fun startGeneration(subjectId: String, chapterId: String, sessionId: String?) {
        if (generating) return
        val signature = "$subjectId|$chapterId|${sessionId.orEmpty()}"
        val requestId = pendingRequest?.takeIf { it.second == signature }?.first
            ?: UUID.randomUUID().toString()
        pendingRequest = requestId to signature
        scope.launch {
            generating = true
            generateError = null
            try {
                val knownIds = exercises.map { it.optString("id") }.toSet()
                val response = api.generate(requestId, subjectId, chapterId, sessionId)
                pendingRequest = null
                showGenerate = false

                // Liste à jour : les nouveaux exercices sont ceux qu'on ne connaissait pas encore
                val array = api.list().optJSONArray("exercises") ?: JSONArray()
                val items = (0 until array.length()).map { array.getJSONObject(it) }
                raw = items
                saveCache(items)
                val fresh = items.filter { inScope(it) && it.optString("id") !in knownIds }

                if (fresh.isNotEmpty()) {
                    // Rendre les exercices visibles : matière dépliée, filtre « Tout », file de travail = ce lot
                    filter = "all"
                    expandedSubjects = expandedSubjects +
                        fresh.mapNotNull { it.optString("subject_id").takeIf { id -> id.isNotBlank() } }
                    batchIds = fresh.map { it.optString("id") }
                    generateNotice = if (fresh.size == 1) "1 nouvel exercice est prêt." else "${fresh.size} nouveaux exercices sont prêts."
                    openExercise(fresh.first())
                } else {
                    generateNotice = when {
                        response.optBoolean("in_progress", false) ->
                            "Une génération est déjà en cours. Tes exercices arriveront dans un instant : actualise dans un moment."
                        else ->
                            "Aucun nouvel exercice cette fois : ils ressemblaient trop à ceux que tu as déjà. Essaie une autre séance ou une autre leçon."
                    }
                }
            } catch (e: Exception) {
                generateError = api.serverMessage(e)
                    ?: "La génération n'a pas abouti. Vérifie ta connexion puis réessaie."
            } finally {
                generating = false
            }
        }
    }

    fun sendAnswer() {
        val exercise = selected ?: return
        val kind = exercise.optString("kind")

        val answer = when (kind) {
            "qcm", "multiple_choice" -> JSONObject().put(
                "selected_indices", JSONArray(selectedChoices.sorted())
            )
            "table" -> JSONObject().put(
                "cells", JSONObject().apply {
                    tableAnswers.forEach { (key, value) -> put(key, value) }
                }
            )
            else -> JSONObject()
                .put("text", freeAnswer.trim())
                .put("reasoning", reasoningAnswer.trim())
        }

        if ((kind == "qcm" || kind == "multiple_choice") && selectedChoices.isEmpty()) {
            error = "Choisis au moins une réponse."
            return
        }
        if (kind == "table") {
            val payload = exercise.optJSONObject("payload") ?: JSONObject()
            val front = payload.optJSONObject("table_front") ?: JSONObject()
            val rows = front.optJSONArray("rows") ?: JSONArray()
            val blankKeys = linkedSetOf<String>()

            for (r in 0 until rows.length()) {
                val row = rows.optJSONArray(r) ?: JSONArray()

                for (c in 0 until row.length()) {
                    val cell = row.optJSONObject(c) ?: JSONObject()

                    if (cell.optString("type") == "blank") {
                        val key = cell.optString("key")
                        if (key.isNotBlank()) blankKeys.add(key)
                    }
                }
            }

            if (blankKeys.isEmpty()) {
                error = "Ce tableau ne contient aucune cellule à compléter."
                return
            }

            val missingCells = blankKeys.count {
                tableAnswers[it].isNullOrBlank()
            }

            if (missingCells > 0) {
                error = "Il te reste $missingCells cellule(s) à compléter."
                return
            }
        }

        if (kind == "free_text" && freeAnswer.isBlank()) {
            error = "Écris ta réponse avant de continuer."
            return
        }

        scope.launch {
            loading = true
            error = null
            try {
                result = api.submit(
                    exercise.optString("id"),
                    answer,
                    UUID.randomUUID().toString()
                )
                val response = api.list()
                val array = response.optJSONArray("exercises") ?: JSONArray()
                raw = (0 until array.length()).map { array.getJSONObject(it) }
                saveCache(raw)
            } catch (e: Exception) {
                error = "Ta réponse n'a pas pu être envoyée. Vérifie ta connexion puis réessaie."
            } finally {
                loading = false
            }
        }
    }

    var showLeaderboard by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    val current = selected
    if (current == null && showLeaderboard) {
        BackHandler { showLeaderboard = false }
        ci.kalyno.app.ui.explorer.LeaderboardScreen(
            levelLabel = ci.kalyno.app.data.Levels.label(levelId ?: ""),
            onBack = { showLeaderboard = false }
        )
    } else if (current == null) {
        ExerciseListContent(
            exercises = exercises,
            loading = loading,
            error = error,
            filter = filter,
            onFilterChange = { filter = it },
            isCompleted = { isCompleted(it) },
            onRefresh = { refresh() },
            onOpen = { openExercise(it) },
            subjects = subjects,
            onGenerate = { id ->
                generateSubject = id
                generateError = null
                generateNotice = null
                showGenerate = true
            },
            generating = generating,
            notice = generateNotice,
            catalog = catalog,
            expandedSubjects = expandedSubjects,
            onOpenLeaderboard = { showLeaderboard = true },
            onToggleSubject = { key ->
                expandedSubjects =
                    if (key in expandedSubjects) expandedSubjects - key else expandedSubjects + key
            }
        )
    } else {
        val currentId = current.optString("id")
        val position = (exercises.indexOfFirst { it.optString("id") == currentId } + 1).coerceAtLeast(1)
        val next = exercises.firstOrNull {
            it.optString("id") in batchIds && !isCompleted(it) && it.optString("id") != currentId
        } ?: exercises.firstOrNull { !isCompleted(it) && it.optString("id") != currentId }

        ExerciseSolveContent(
            exercise = current,
            position = position,
            total = exercises.size.coerceAtLeast(1),
            result = result,
            loading = loading,
            error = error,
            selectedChoices = selectedChoices,
            onToggleChoice = { index ->
                selectedChoices =
                    if (index in selectedChoices) selectedChoices - index
                    else selectedChoices + index
            },
            tableAnswers = tableAnswers,
            onTableAnswer = { key, value -> tableAnswers = tableAnswers + (key to value) },
            freeAnswer = freeAnswer,
            onFreeAnswer = { freeAnswer = it },
            reasoningAnswer = reasoningAnswer,
            onReasoningAnswer = { reasoningAnswer = it },
            onSubmit = { sendAnswer() },
            onBack = {
                selected = null
                result = null
                error = null
            },
            onNext = next?.let { target -> { openExercise(target) } }
        )
    }

    if (showGenerate) {
        GenerateExerciseSheet(
            subjects = subjects.filter { it.id == generateSubject },
            loadingSubjects = loadingSubjects,
            generating = generating,
            error = generateError,
            onDismiss = { showGenerate = false },
            onGenerate = { subjectId, chapterId, sessionId -> startGeneration(subjectId, chapterId, sessionId) }
        )
    }
}
