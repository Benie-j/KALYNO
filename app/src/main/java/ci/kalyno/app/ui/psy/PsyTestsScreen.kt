package ci.kalyno.app.ui.psy

import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.SectionHeader
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoSurfaceVariant

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.luminance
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
import ci.kalyno.app.ui.theme.KalynoCorrect
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val LEVELS = listOf("debutant" to "Débutant", "intermediaire" to "Intermédiaire", "avance" to "Avancé")

private class Content(val categories: List<JSONObject>, val tests: List<JSONObject>)

private val ROUND = RoundedCornerShape(16.dp)

// Palette des tests psy : fond clair, cartes blanches, vert pétrole (et équivalent sombre).
private val isDark: Boolean @Composable get() = KalynoSurface.luminance() < 0.5f
private val Petrol: Color @Composable get() = if (isDark) Color(0xFF2DD4BF) else Color(0xFF0F766E)
private val PetrolSoft: Color @Composable get() = if (isDark) Color(0xFF12353A) else Color(0xFFE6F4F1)
private val OnPetrol: Color @Composable get() = if (isDark) Color(0xFF042F2E) else Color.White
private val Page: Color @Composable get() = if (isDark) Color(0xFF0B1220) else Color(0xFFF8FAFC)
private val Line: Color @Composable get() = if (isDark) Color(0xFF283548) else Color(0xFFE2E8F0)

private fun icon(slug: String) = when (slug) {
    "numerique" -> "calculator"
    "logique" -> "brain"
    "verbal" -> "message-circle"
    "spatial" -> "layers"
    "attention" -> "target"
    else -> "sparkles"
}

@Composable
private fun Tile(color: Color = KalynoSurface, modifier: Modifier = Modifier, border: Color = Line, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    KalynoCard(modifier = modifier, onClick = onClick, shape = ROUND, background = color, borderColor = border, contentPadding = 16.dp) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** Ligne de liste : icône, titre, détail, chevron. */
@Composable
private fun Entry(iconName: String, title: String, detail: String, onClick: () -> Unit) {
    Tile(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(PetrolSoft), contentAlignment = Alignment.Center) {
                KalynoSvgIcon(name = iconName, size = 22.dp, tint = Petrol)
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = KalynoText)
                Text(detail, fontSize = 13.sp, color = KalynoMuted)
            }
            KalynoSvgIcon(name = "chevron-right", size = 18.dp, tint = KalynoMuted)
        }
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

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = Petrol, onPrimary = OnPetrol, outline = Line)) {
    Column(
        Modifier.fillMaxSize().background(Page).statusBarsPadding().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(onClick = { back() }) { KalynoSvgIcon(name = "arrow-left", size = 22.dp, tint = KalynoText, contentDescription = "Retour") }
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
                Text(category.getString("title"), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = KalynoText)
                Row(Modifier.fillMaxWidth().clip(ROUND).background(Line).padding(4.dp)) {
                    LEVELS.forEach { (code, label) ->
                        val on = level == code
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) KalynoSurface else Color.Transparent)
                                .clickable { level = code }.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Petrol else KalynoMuted) }
                    }
                }
                val tests = data.tests.filter { it.getString("category_id") == categoryId && it.getString("difficulty") == level }
                if (tests.isEmpty()) Text("Aucune série à ce niveau pour le moment. Essaie un autre niveau.", color = KalynoMuted)
                tests.forEach { t ->
                    Entry("clock", t.getString("title"), "${t.getInt("question_count")} questions, ${clock(t.getInt("time_limit_seconds"))}") {
                        page = 0; testId = t.getString("id")
                    }
                }
            }
            else -> {
                Text("Tests psychotechniques", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = KalynoText)
                Text("Choisis une matière et entraîne-toi contre la montre.", color = KalynoMuted)
                data.categories.forEach { c ->
                    val id = c.getString("id")
                    Entry(icon(c.getString("slug")), c.getString("title"), "${data.tests.count { it.getString("category_id") == id }} séries") {
                        categoryId = id
                    }
                }
                TextButton(onClick = { showStats = true }, modifier = Modifier.fillMaxWidth()) { Text("Voir mes performances") }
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
    Tile(accent?.copy(alpha = 0.10f) ?: KalynoSurface, modifier, accent ?: Line, onClick) {
        if (spec != null) PsyFigure(spec, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent ?: PetrolSoft), contentAlignment = Alignment.Center) {
                Text("$letter", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (accent != null) Page else Petrol)
            }
            Text(text, Modifier.weight(1f), fontWeight = FontWeight.Medium, color = KalynoText)
        }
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
        Text(test.getString("title"), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = KalynoText)
        Tile(modifier = Modifier.fillMaxWidth()) {
            Text("${list.size} questions en ${clock(limit)}", fontWeight = FontWeight.SemiBold, color = Petrol)
            Text(test.optString("instructions"))
        }
        KalynoPrimaryButton("Commencer", container = Petrol, content = OnPetrol, onClick = { started = SystemClock.elapsedRealtime() })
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
            Text("Question ${index + 1} sur ${list.size}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = KalynoText)
            Row(
                Modifier.clip(ROUND).background(if (left <= 30) KalynoDangerSoft else PetrolSoft).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tone = if (left <= 30) KalynoDanger else Petrol
                KalynoSvgIcon(name = "clock", size = 16.dp, tint = tone)
                Text(clock(left), color = tone, fontWeight = FontWeight.Bold)
            }
        }
        list.indices.chunked(10).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                group.forEach { n ->
                    Box(Modifier.weight(1f).height(24.dp).clickable { index = n; onPage(n) }, contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().height(if (n == index) 10.dp else 6.dp).clip(ROUND)
                            .background(if (n == index || answers[n] >= 0) Petrol else Line))
                    }
                }
                repeat(10 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    } else {
        val percent = if (max > 0) (score * 100 / max).toInt() else 0
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { percent / 100f }, modifier = Modifier.size(140.dp), strokeWidth = 8.dp, trackColor = Line)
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
                        correct -> KalynoCorrect
                        c != answers[i] -> null
                        done -> KalynoDanger
                        else -> Petrol
                    }
                    val mark = if (correct) "Bonne réponse : " else if (done && c == answers[i]) "Ta réponse : " else ""
                    Choice('A' + c, mark + choice.optString("text"), figures[choice.optString("figure_id")], accent, Modifier.weight(1f)) {
                        if (!done) answers = answers.copyOf().also { it[i] = c }
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
        if (done) Tile(PetrolSoft, Modifier.fillMaxWidth()) { Text(q.optString("explanation"), color = KalynoText) }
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
