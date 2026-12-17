package ci.kalyno.app.ui.psy

import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoShimmerHighlight
import ci.kalyno.app.ui.theme.KalynoShimmerBase
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetryText
import ci.kalyno.app.ui.theme.KalynoShadow
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.SectionHeader
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.theme.KalynoSkySoft
import ci.kalyno.app.ui.theme.KalynoPurpleSoft
import ci.kalyno.app.ui.theme.KalynoBlueChipSoft
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoSurfaceVariant

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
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

private val ROUND = RoundedCornerShape(18.dp)

private class Skin(val icon: String, val color: Color)

@Composable
private fun skin(slug: String) = when (slug) {
    "numerique" -> Skin("🔢", KalynoBlueChipSoft)
    "logique" -> Skin("🧩", KalynoPurpleSoft)
    "verbal" -> Skin("💬", KalynoSkySoft)
    "spatial" -> Skin("🧊", KalynoAmberSoft)
    "attention" -> Skin("🎯", KalynoDangerSoft)
    else -> Skin("📐", KalynoSurfaceVariant)
}

@Composable
private fun Tile(color: Color = KalynoSurface, modifier: Modifier = Modifier, border: Color = KalynoOutline, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    KalynoCard(modifier = modifier, onClick = onClick, background = color, borderColor = border) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun PsyTestsScreen(levelId: String, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val api = remember { PsyApi(context) }
    var content by remember { mutableStateOf<Content?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var testId by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var level by rememberSaveable { mutableStateOf("debutant") }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(0) }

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
    val back = {
        if (testId != null) testId = null
        else if (categoryId != null) categoryId = null
        else if (showStats) showStats = false
        else onBack()
    }
    BackHandler { back() }
    val scroll = key(testId, categoryId, showStats, page) { rememberScrollState() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = { back() }) { Text("← Retour") }
        val data = content
        val test = data?.tests?.firstOrNull { it.getString("id") == testId }
        val category = data?.categories?.firstOrNull { it.getString("id") == categoryId }
        when {
            showStats -> PsyPerformance(api, levelId)
            error != null -> {
                Text(error.orEmpty())
                Button(onClick = { retry++ }) { Text("Réessayer") }
            }
            data == null -> CircularProgressIndicator()
            test != null -> key(testId) {
                TestRunner(api, levelId, category?.optString("title").orEmpty(), test) { page = it }
            }
            category != null -> {
                val look = skin(category.getString("slug"))
                Text("${look.icon}  ${category.getString("title")}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LEVELS.forEach { (code, label) ->
                        FilterChip(selected = level == code, onClick = { level = code }, label = { Text(label) })
                    }
                }
                val tests = data.tests.filter { it.getString("category_id") == categoryId && it.getString("difficulty") == level }
                if (tests.isEmpty()) Text("Bientôt disponible")
                tests.forEach { t ->
                    Tile(modifier = Modifier.fillMaxWidth(), onClick = { page = 0; testId = t.getString("id") }) {
                        Text(t.getString("title"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KalynoPill("${t.getInt("question_count")} questions", container = look.color, content = KalynoText)
                            KalynoPill("⏱ ${clock(t.getInt("time_limit_seconds"))}", container = look.color, content = KalynoText)
                        }
                    }
                }
            }
            else -> {
                Column(
                    Modifier.fillMaxWidth().clip(ROUND)
                        .background(Brush.linearGradient(listOf(Color(0xFF14213D), Color(0xFF3E5390))))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Tests psychotechniques", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("${data.tests.size} séries chronométrées avec correction détaillée", color = Color.White)
                    Button(
                        onClick = { showStats = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF14213D))
                    ) { Text("📈 Mes performances") }
                }
                SectionHeader("Choisis une matière")
                data.categories.chunked(2).forEach { pair ->
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { c ->
                            val look = skin(c.getString("slug"))
                            val id = c.getString("id")
                            Tile(look.color, Modifier.weight(1f).fillMaxHeight().entrance(index = 1), onClick = { categoryId = id }) {
                                Text(look.icon, fontSize = 32.sp)
                                Text(c.getString("title"), fontWeight = FontWeight.Bold)
                                Text("${data.tests.count { it.getString("category_id") == id }} séries", fontSize = 13.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
private fun Reference(spec: JSONObject) {
    Tile(KalynoSurfaceVariant, Modifier.fillMaxWidth()) {
        KalynoPill("Figure de référence", Modifier.align(Alignment.CenterHorizontally))
        PsyFigure(spec, Modifier.width(184.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Choice(letter: Char, text: String, spec: JSONObject?, accent: Color?, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    Tile(accent?.copy(alpha = 0.14f) ?: KalynoSurface, modifier, accent ?: KalynoOutline, onClick) {
        if (spec != null) PsyFigure(spec, Modifier.fillMaxWidth())
        Text("$letter   $text", fontWeight = FontWeight.SemiBold, color = KalynoText)
    }
}

@Composable
private fun TestRunner(api: PsyApi, levelId: String, category: String, test: JSONObject, onPage: (Int) -> Unit) {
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
    var index by rememberSaveable { mutableIntStateOf(0) }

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
    if (started == 0L) {
        Text(test.getString("title"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Tile(modifier = Modifier.fillMaxWidth()) {
            Text("📝 ${list.size} questions")
            Text("⏱ ${clock(limit)} au total")
            Text(test.optString("instructions"))
        }
        KalynoPrimaryButton("Commencer", onClick = { started = SystemClock.elapsedRealtime() })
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

    val good = list.indices.count { right(it) }
    if (!done) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Question ${index + 1} / ${list.size}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Surface(shape = ROUND, color = if (left <= 30) KalynoDanger else MaterialTheme.colorScheme.primary) {
                Text("⏱ ${clock(left)}", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), color = if (left <= 30) Color.White else MaterialTheme.colorScheme.onPrimary)
            }
        }
        KalynoProgressBar(progress = (index + 1f) / list.size, modifier = Modifier.fillMaxWidth())
    } else {
        val percent = if (max > 0) (score * 100 / max).toInt() else 0
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { percent / 100f }, modifier = Modifier.size(140.dp), strokeWidth = 12.dp)
                Text("$percent %", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Text(if (percent >= 80) "Excellent !" else if (percent >= 50) "Bon travail" else "Continue à t’entraîner", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("$good / ${list.size} bonnes réponses · score $score / $max · ${clock(used)}", textAlign = TextAlign.Center)
        }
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
        Text("Correction détaillée", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }

    (if (done) list.indices.toList() else listOf(index)).forEach { i ->
        val q = list[i]
        Text("${i + 1}. ${q.optString("prompt")}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        figures[q.optString("figure_id")]?.let { Reference(it) }
        val choices = q.getJSONArray("choices").objects()
        val columns = if (choices.any { figures[it.optString("figure_id")] != null }) 2 else 1
        choices.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { c ->
                    val choice = choices[c]
                    val correct = done && c == q.getInt("correct_index")
                    val accent = when {
                        correct -> Color(0xFF16A34A)
                        c != answers[i] -> null
                        done -> KalynoDanger
                        else -> KalynoBlue
                    }
                    val mark = if (correct) "✓ " else if (done && c == answers[i]) "✗ " else ""
                    Choice('A' + c, mark + choice.optString("text"), figures[choice.optString("figure_id")], accent, Modifier.weight(1f)) {
                        if (!done) answers = answers.copyOf().also { it[i] = c }
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
        if (done) Tile(KalynoAmberSoft, Modifier.fillMaxWidth()) { Text("💡 ${q.optString("explanation")}") }
    }
    if (!done) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { index--; onPage(index) }, enabled = index > 0, modifier = Modifier.weight(1f)) { Text("Précédent") }
            Button(
                onClick = {
                    if (index < list.lastIndex) { index++; onPage(index) }
                    else { used = ((SystemClock.elapsedRealtime() - started) / 1000).toInt().coerceAtMost(limit); onPage(-1) }
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (index < list.lastIndex) "Suivant" else "Terminer") }
        }
        if (index == list.lastIndex) {
            val missing = answers.count { it < 0 }
            if (missing > 0) Text("$missing question(s) sans réponse")
        }
    }
}
