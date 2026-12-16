package ci.kalyno.app.ui.psy

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.KalynoDanger
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val LEVELS = listOf("debutant" to "Débutant", "intermediaire" to "Intermédiaire", "avance" to "Avancé")

private class Content(val categories: List<JSONObject>, val tests: List<JSONObject>)

@Composable
internal fun PsyTestsScreen(levelId: String, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val api = remember { PsyApi(context) }
    var content by remember { mutableStateOf<Content?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var testId by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf("") }
    var showStats by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(levelId, retry) {
        error = null
        runCatching { api.flush() }
        runCatching {
            Content(
                api.list("psy_categories?level_id=eq.$levelId&is_active=eq.true&order=position"),
                api.list("psy_test_overview_v?level_id=eq.$levelId&status=eq.published&question_count=gt.0&order=position")
            )
        }.onSuccess { content = it }.onFailure { error = it.message ?: "Chargement impossible." }
    }
    val back = { if (testId != null) testId = null else if (showStats) showStats = false else onBack() }
    BackHandler { back() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TextButton(onClick = { back() }) { Text("← Retour") }
        val data = content
        val test = data?.tests?.firstOrNull { it.getString("id") == testId }
        when {
            showStats -> PsyPerformance(api, levelId)
            error != null -> {
                Text(error.orEmpty())
                Button(onClick = { retry++ }) { Text("Réessayer") }
            }
            data == null -> CircularProgressIndicator()
            test != null -> {
                val category = data.categories.firstOrNull { it.getString("id") == test.getString("category_id") }
                key(testId) { TestRunner(api, levelId, category?.optString("title").orEmpty(), test) }
            }
            else -> {
                Text("Tests psychotechniques", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Button(onClick = { showStats = true }, modifier = Modifier.fillMaxWidth()) { Text("📈 Mes performances") }
                data.categories.forEach { category ->
                    val tests = data.tests.filter { it.getString("category_id") == category.getString("id") }
                    val categoryId = category.getString("id")
                    TextButton(onClick = { open = if (open.startsWith(categoryId)) "" else categoryId }) {
                        Text("${category.getString("title")} (${tests.size})", fontWeight = FontWeight.Bold)
                    }
                    if (open.startsWith(categoryId)) LEVELS.forEach { (code, label) ->
                        TextButton(onClick = { open = "$categoryId/$code" }) { Text("$label ›") }
                        if (open != "$categoryId/$code") return@forEach
                        tests.filter { it.getString("difficulty") == code }.forEach { t ->
                            OutlinedButton(onClick = { testId = t.getString("id") }, modifier = Modifier.fillMaxWidth()) {
                                Text("$label · ${t.getString("title")} · ${t.getInt("question_count")} q. · ${clock(t.getInt("time_limit_seconds"))}")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
private fun TestRunner(api: PsyApi, levelId: String, category: String, test: JSONObject) {
    val limit = test.getInt("time_limit_seconds")
    var questions by remember { mutableStateOf<List<JSONObject>?>(null) }
    var figures by remember { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var answers by rememberSaveable { mutableStateOf(IntArray(0)) }
    var started by rememberSaveable { mutableStateOf(0L) }
    var used by rememberSaveable { mutableStateOf(-1) }
    var left by remember { mutableIntStateOf(limit) }
    var saveState by remember { mutableStateOf("") }
    var saveTry by remember { mutableIntStateOf(0) }
    val attemptId = rememberSaveable { UUID.randomUUID().toString() }
    var loadFailed by remember { mutableStateOf(false) }
    var loadTry by remember { mutableIntStateOf(0) }

    LaunchedEffect(loadTry) {
        loadFailed = false
        runCatching {
            val rows = api.list("psy_questions?test_id=eq.${test.getString("id")}&order=position,id")
            val ids = rows.flatMap { q ->
                q.getJSONArray("choices").objects().map { it.optString("figure_id") } +
                    if (q.isNull("figure_id")) "" else q.getString("figure_id")
            }.filter { it.isNotBlank() && it != "null" }.distinct()
            if (ids.isNotEmpty()) {
                figures = api.list("psy_figures?id=in.(${ids.joinToString(",")})&select=id,spec")
                    .associate { it.getString("id") to it.getJSONObject("spec") }
            }
            rows
        }.onSuccess {
            if (answers.size != it.size) answers = IntArray(it.size) { -1 }
            if (started == 0L) started = SystemClock.elapsedRealtime()
            questions = it
        }.onFailure { loadFailed = true }
    }

    val list = questions
    if (loadFailed) {
        Button(onClick = { loadTry++ }) { Text("Chargement impossible, réessayer") }
        return
    }
    if (list == null) {
        CircularProgressIndicator()
        return
    }
    val done = used >= 0
    LaunchedEffect(done) {
        while (used < 0) {
            val elapsed = ((SystemClock.elapsedRealtime() - started) / 1000).toInt()
            left = (limit - elapsed).coerceAtLeast(0)
            if (left == 0) used = limit else delay(500)
        }
    }

    fun right(i: Int) = answers[i] == list[i].getInt("correct_index")
    val max = list.sumOf { it.getDouble("points") }
    val score = list.indices.filter { right(it) }.sumOf { list[it].getDouble("points") }

    Text(test.getString("title"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (!done) {
        Text("Temps restant : ${clock(left)}", color = if (left <= 30) KalynoDanger else MaterialTheme.colorScheme.onBackground)
        Text(test.optString("instructions"))
    } else {
        Text("Score : $score / $max · ${list.indices.count { right(it) }}/${list.size} bonnes réponses · ${clock(used)}", fontWeight = FontWeight.Bold)
        LaunchedEffect(saveTry) {
            saveState = runCatching {
                api.saveAttempt(
                    JSONObject()
                        .put("client_attempt_id", attemptId).put("test_id", test.getString("id"))
                        .put("level_id", levelId).put("category_title", category)
                        .put("test_title", test.getString("title")).put("difficulty", test.getString("difficulty"))
                        .put("score", score).put("max_score", max)
                        .put("correct_count", list.indices.count { right(it) }).put("total_count", list.size)
                        .put("duration_seconds", used).put("time_limit_seconds", limit)
                        .put("timed_out", used >= limit).put("answers", JSONArray(answers.toList()))
                )
            }.fold({ "" }, { "Résultat gardé sur le téléphone, réessayer l'envoi" })
        }
        if (saveState.isNotEmpty()) TextButton(onClick = { saveTry++ }) { Text(saveState) }
    }

    list.forEachIndexed { i, q ->
        Text("${i + 1}. ${q.optString("prompt")}", fontWeight = FontWeight.SemiBold)
        figures[q.optString("figure_id")]?.let { PsyFigure(it, Modifier.width(160.dp)) }
        q.getJSONArray("choices").objects().forEachIndexed { c, choice ->
            val correct = done && c == q.getInt("correct_index")
            val mark = if (!done) "" else if (correct) "✓ " else if (c == answers[i]) "✗ " else ""
            OutlinedButton(
                onClick = { if (!done) answers = answers.copyOf().also { it[i] = c } },
                border = BorderStroke(
                    if (c == answers[i] || correct) 3.dp else 1.dp,
                    if (done && c == answers[i] && !correct) KalynoDanger
                    else if (c == answers[i] || correct) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(mark + choice.optString("text"))
                figures[choice.optString("figure_id")]?.let { PsyFigure(it, Modifier.padding(start = 8.dp).width(72.dp)) }
            }
        }
        if (done) Text("Correction : ${q.optString("explanation")}")
    }
    if (!done) {
        Button(
            onClick = { used = ((SystemClock.elapsedRealtime() - started) / 1000).toInt().coerceAtMost(limit) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Terminer le test") }
    }
}
