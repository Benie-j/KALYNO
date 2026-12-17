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
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.cos
import kotlin.math.sin
import ci.kalyno.app.ui.components.rememberPulse
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoLightBlue
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Brush
import ci.kalyno.app.ui.components.ConfettiBurst
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.rememberHaptic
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

private class Content(val categories: List<JSONObject>, val tests: List<JSONObject>) {
    fun formatOf(test: JSONObject): PsyFormat = PsyFormats.resolve(
        test.text("format"),
        categories.firstOrNull { it.getString("id") == test.getString("category_id") }?.text("format")
    )

    /** Seulement les tests des catégories actives dont le format est géré : aucun ancien test réactivé. */
    fun playable() = Content(categories, tests.filter { t ->
        categories.any { it.getString("id") == t.getString("category_id") } && formatOf(t) != PsyFormat.UNSUPPORTED
    })
}

private fun levelLabel(code: String) = LEVELS.firstOrNull { it.first == code }?.second ?: code

private fun testDetail(t: JSONObject, format: PsyFormat, withLevel: Boolean): String {
    val parts = mutableListOf("${t.getInt("question_count")} " + if (format == PsyFormat.PERSONALITY) "énoncés" else "questions")
    if (format == PsyFormat.APTITUDE) parts += clock(t.getInt("time_limit_seconds"))
    if (format == PsyFormat.APTITUDE && withLevel) parts += levelLabel(t.optString("difficulty"))
    t.text("source")?.let { parts += it }
    return parts.joinToString(" · ")
}

internal val ROUND = RoundedCornerShape(16.dp)

// Identité KALYNO (crème, encre, soleil), claire ou sombre selon le thème, avec des tuiles vives.
internal val Page: Color get() = KalynoBackground
internal val Card: Color get() = KalynoSurface
internal val Line: Color get() = KalynoOutline
internal val Ink: Color get() = KalynoText
internal val Dim: Color @Composable get() = KalynoMuted
internal val Petrol: Color get() = KalynoLightBlue
internal val PetrolSoft: Color get() = KalynoAmberSoft
internal val OnPetrol = Color(0xFF14213D)
private val Night = Color(0xFF14213D)
private val Tones = listOf(Color(0xFFB45309), Color(0xFF0F7A55), Color(0xFF7A3E6B), Color(0xFF2B4A8B), Color(0xFFB4432F), Color(0xFF7C5E10))
private fun tone(n: Int) = Tones[n.mod(Tones.size)]

/** Trois étoiles qui surgissent l'une après l'autre. */
@Composable
private fun Stars(earned: Int) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        repeat(3) { n ->
            val grow by animateFloatAsState(if (shown) 1f else 0f, tween(450, delayMillis = 300 + n * 220, easing = FastOutSlowInEasing), label = "star")
            val color = if (n < earned) Color(0xFFF77F00) else Line
            Canvas(Modifier.size(if (n == 1) 64.dp else 48.dp).graphicsLayer { scaleX = grow; scaleY = grow; rotationZ = (1f - grow) * -90f }) {
                val star = Path()
                repeat(10) { k ->
                    val a = Math.PI * k / 5 - Math.PI / 2
                    val r = size.minDimension / 2 * if (k % 2 == 0) 1f else 0.46f
                    val x = center.x + (r * cos(a)).toFloat(); val y = center.y + (r * sin(a)).toFloat()
                    if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, color)
            }
        }
    }
}

private fun icon(slug: String) = when (slug) {
    "numerique" -> "calculator"
    "logique" -> "brain"
    "verbal" -> "message-circle"
    "spatial" -> "layers"
    "attention" -> "target"
    else -> "sparkles"
}

@Composable
internal fun Tile(color: Color = Card, modifier: Modifier = Modifier, border: Color = Line, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    KalynoCard(modifier = modifier, onClick = onClick, shape = ROUND, background = color, borderColor = border, contentPadding = 16.dp) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun Subject(iconName: String, title: String, count: Int, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Tile(color, modifier.clip(ROUND).drawWithContent {
        drawContent()
        drawCircle(Color.White.copy(alpha = 0.10f), radius = size.width * 0.42f, center = Offset(size.width, 0f))
    }, color, { haptic(); onClick() }) {
        Box(Modifier.size(52.dp).clip(ROUND).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            KalynoSvgIcon(name = iconName, size = 26.dp, tint = Color.White)
        }
        Spacer(Modifier.height(10.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
        Text("$count séries", fontSize = 13.sp, color = Color.White)
    }
}

/** Ligne de liste : icône, titre, détail, chevron. */
@Composable
internal fun Entry(iconName: String, title: String, detail: String, onClick: () -> Unit) {
    Tile(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(PetrolSoft), contentAlignment = Alignment.Center) {
                KalynoSvgIcon(name = iconName, size = 22.dp, tint = Petrol)
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink)
                Text(detail, fontSize = 13.sp, color = Dim)
            }
            KalynoSvgIcon(name = "chevron-right", size = 18.dp, tint = Dim)
        }
    }
}

@Composable
internal fun PsyTestsScreen(levelId: String, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val api = remember { PsyApi(context) }
    var content by remember { mutableStateOf<Content?>(null) }
    var failure by remember { mutableStateOf<PsyFailure?>(null) }
    var testId by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var level by rememberSaveable { mutableStateOf("debutant") }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showExam by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(0) }

    LaunchedEffect(levelId, retry) {
        failure = null
        runCatching { api.flush() }
        runCatching {
            Content(
                api.list("psy_categories?level_id=eq.$levelId&is_active=eq.true&order=position"),
                api.list("psy_test_overview_v?level_id=eq.$levelId&status=eq.published&question_count=gt.0&order=position")
            ).playable()
        }.onSuccess { content = it }.onFailure { failure = classifyFailure(it) }
    }
    val back = {
        if (testId != null) testId = null
        else if (categoryId != null) categoryId = null
        else if (showStats) showStats = false
        else if (showExam) showExam = false
        else onBack()
    }
    BackHandler { back() }
    val route = when {
        showStats -> "stats"
        showExam -> "exam"
        testId != null -> "test:$testId"
        categoryId != null -> "cat:$categoryId"
        else -> "home"
    }
    fun depth(r: String) = if (r == "home") 0 else if (r.startsWith("test:")) 2 else 1

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = Petrol, onPrimary = OnPetrol, outline = Line, surface = Card, onSurface = Ink, onSurfaceVariant = Dim, background = Page, onBackground = Ink)) {
        CompositionLocalProvider(LocalContentColor provides Ink) {
        AnimatedContent(
            targetState = route,
            modifier = Modifier.fillMaxSize().background(Page),
            transitionSpec = {
                val dir = if (depth(targetState) > depth(initialState)) 1 else -1
                (slideInHorizontally(tween(300)) { it / 4 * dir } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 6 * dir } + fadeOut(tween(180)))
            },
            label = "psyRoute"
        ) { current ->
            val scroll = key(page) { rememberScrollState() }
            Column(
                Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(onClick = { back() }) { KalynoSvgIcon(name = "arrow-left", size = 22.dp, tint = Ink, contentDescription = "Retour") }
                val data = content
                val id = current.substringAfter(':', "")
                val test = if (current.startsWith("test:")) data?.tests?.firstOrNull { it.getString("id") == id } else null
                val category = data?.categories?.firstOrNull { it.getString("id") == if (current.startsWith("cat:")) id else categoryId }
                when {
                    current == "stats" -> PsyPerformance(api, levelId)
                    current == "exam" -> ConsistencyExamScreen { page = it }
                    failure != null -> {
                        Text(failureMessage(failure!!), color = Ink)
                        KalynoPrimaryButton("Réessayer", onClick = { retry++ }, container = Petrol, content = OnPetrol)
                        ConsistencyExamEntry { page = 0; showExam = true }
                    }
                    data == null -> CircularProgressIndicator()
                    test != null && data.formatOf(test) == PsyFormat.PERSONALITY -> PersonalityRunner(api, levelId, test) { page = it }
                    test != null -> TestRunner(api, levelId, category?.optString("title").orEmpty(), test) { page = it }
                    current.startsWith("cat:") && category != null -> {
                        Text(category.getString("title"), Modifier.entrance(0), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Row(Modifier.fillMaxWidth().clip(ROUND).background(Line).padding(4.dp)) {
                            LEVELS.forEach { (code, label) ->
                                val on = level == code
                                val fill by animateColorAsState(if (on) Card else Line, label = "level")
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(fill)
                                        .clickable { level = code }.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Petrol else Dim) }
                            }
                        }
                        val tests = data.tests.filter { it.getString("category_id") == id && data.formatOf(it) == PsyFormat.APTITUDE && it.getString("difficulty") == level }
                        if (tests.isEmpty()) Text("Aucune série à ce niveau pour le moment. Essaie un autre niveau.", color = Dim)
                        tests.forEachIndexed { n, t ->
                            key(t.getString("id")) {
                                Box(Modifier.entrance(n + 1)) {
                                    Entry("clock", t.getString("title"), testDetail(t, PsyFormat.APTITUDE, withLevel = false)) {
                                        page = 0; testId = t.getString("id")
                                    }
                                }
                            }
                        }
                    }
                    else -> PsyHome(data, onStats = { showStats = true }, onExam = { page = 0; showExam = true }, onRetry = { retry++ }, onCategory = { categoryId = it }, onTest = { page = 0; testId = it })
                }
            }
        }
        }
    }
}

/** Accueil de la préparation CAFOP-IA CIV : aptitude par catégories, questionnaires de personnalité à part. */
@Composable
private fun PsyHome(data: Content, onStats: () -> Unit, onExam: () -> Unit, onRetry: () -> Unit, onCategory: (String) -> Unit, onTest: (String) -> Unit) {
    val aptitude = data.tests.filter { data.formatOf(it) == PsyFormat.APTITUDE }
    val personality = data.tests.filter { data.formatOf(it) == PsyFormat.PERSONALITY }
    Text("KALYNO", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
    val glow = rememberPulse(min = 0f, max = 1f, durationMillis = 2200)
    Column(
        Modifier.entrance(0).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Night)
            .drawBehind {
                val sun = Offset(size.width * 0.86f, size.height * 0.20f)
                val r = 30.dp.toPx()
                listOf(2.9f to 0.10f, 2.0f to 0.18f, 1.45f to 0.30f).forEach { (k, a) ->
                    drawCircle(Color(0xFFF77F00).copy(alpha = a), r * (k + glow * 0.12f), sun)
                }
                drawCircle(Color(0xFFF77F00), r, sun)
            }
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.graphicsLayer { translationY = -glow * 6.dp.toPx() }) { KalynoSvgIcon(name = "brain", size = 40.dp, tint = Color.White) }
        Spacer(Modifier.height(12.dp))
        Text("Prépare le\nCAFOP-IA CIV", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        val summary = listOfNotNull(
            if (aptitude.isNotEmpty()) "${aptitude.size} séries d'aptitude chronométrées" else null,
            if (personality.isNotEmpty()) "${personality.size} questionnaire(s) de personnalité" else null
        ).joinToString(" · ").ifEmpty { "Tests psychotechniques et psychométriques du concours" }
        Text(summary, color = Color(0xFFC3CCE3), fontSize = 14.sp)
        KalynoPrimaryButton("Voir mon radar", onClick = onStats, height = 48.dp, container = Color(0xFFF77F00), content = Night)
    }
    Text("TEST DE COHÉRENCE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
    Box(Modifier.entrance(1)) { ConsistencyExamEntry(onExam) }
    if (data.tests.isEmpty()) {
        Tile(modifier = Modifier.entrance(1).fillMaxWidth()) {
            Text("Aucun test disponible pour le moment", fontWeight = FontWeight.SemiBold, color = Ink)
            Text("Les tests psychotechniques et les questionnaires de personnalité du concours CAFOP-IA CIV apparaîtront ici dès leur publication.", color = Dim)
        }
        KalynoPrimaryButton("Actualiser", onClick = onRetry, container = Petrol, content = OnPetrol)
        return
    }
    if (aptitude.isNotEmpty()) {
        Text("TESTS D'APTITUDE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        val categories = data.categories.filter { c -> aptitude.any { it.getString("category_id") == c.getString("id") } }
        categories.chunked(2).forEachIndexed { n, pair ->
            Row(Modifier.entrance(n + 1).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { c ->
                    val cid = c.getString("id")
                    Subject(
                        icon(c.getString("slug")), c.getString("title"), aptitude.count { it.getString("category_id") == cid },
                        tone(data.categories.indexOf(c)), Modifier.weight(1f).fillMaxHeight()
                    ) { onCategory(cid) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (personality.isNotEmpty()) {
        Text("QUESTIONNAIRES DE PERSONNALITÉ", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Text("Pas de bonne ou mauvaise réponse : ils décrivent ta façon d'agir, de t'organiser et de réagir.", color = Dim, fontSize = 13.sp)
        personality.forEachIndexed { n, t ->
            key(t.getString("id")) {
                Box(Modifier.entrance(n + 1)) {
                    Entry("brain", t.getString("title"), testDetail(t, PsyFormat.PERSONALITY, withLevel = false)) { onTest(t.getString("id")) }
                }
            }
        }
    }
}

internal fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
private fun Reference(spec: JSONObject) {
    Tile(Card, Modifier.fillMaxWidth()) {
        KalynoPill("Figure de référence", Modifier.align(Alignment.CenterHorizontally))
        PsyFigure(spec, Modifier.width(184.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Choice(letter: Char, text: String, spec: JSONObject?, accent: Color?, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val haptic = rememberHaptic()
    val base = tone(letter - 'A')
    val fill by animateColorAsState(if (accent == null || accent == Petrol) base else accent, tween(250), label = "fill")
    val edge by animateColorAsState(if (accent == null) base else if (accent == Petrol) Petrol else Color.White, tween(250), label = "edge")
    Tile(fill, modifier.border(3.dp, edge, ROUND), edge, { haptic(); onClick() }) {
        if (spec != null) PsyFigure(spec, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (accent == Petrol) Petrol else Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Text("$letter", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (accent == Petrol) OnPetrol else Color.White)
            }
            Text(text, Modifier.weight(1f), fontWeight = FontWeight.Medium, color = Color.White)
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
    var loadFailure by remember { mutableStateOf<PsyFailure?>(null) }
    var loadTry by remember { mutableIntStateOf(0) }
    var index by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(loadTry) {
        loadFailure = null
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
        }.onFailure { loadFailure = classifyFailure(it) }
    }

    val list = questions
    loadFailure?.let { problem ->
        Text(failureMessage(problem), color = Ink)
        Button(onClick = { loadTry++ }) { Text("Réessayer") }
        return
    }
    if (list == null) {
        CircularProgressIndicator()
        return
    }
    if (started == 0L) {
        Text(test.getString("title"), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KalynoPill("Test d'aptitude", container = PetrolSoft, content = Petrol)
            KalynoPill(levelLabel(test.optString("difficulty")), container = PetrolSoft, content = Petrol)
            test.text("source")?.let { KalynoPill(it, container = PetrolSoft, content = Petrol) }
        }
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

    val result = PsyScoring.aptitude(answers.toList(), list.map { it.getInt("correct_index") }, list.map { it.getDouble("points") })
    val max = result.max
    val score = result.score
    val good = result.correct
    if (!done) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Question ${index + 1} sur ${list.size}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink)
            Row(
                Modifier.clip(ROUND).background(if (left <= 30) KalynoDangerSoft else PetrolSoft).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tone = if (left <= 30) KalynoDanger else Petrol
                KalynoSvgIcon(name = "clock", size = 16.dp, tint = tone)
                Text(clock(left), color = tone, fontWeight = FontWeight.Bold)
            }
        }
        val remaining by animateFloatAsState(left.toFloat() / limit.coerceAtLeast(1), tween(900, easing = LinearEasing), label = "time")
        val urgency by animateColorAsState(if (left <= 30) KalynoDanger else if (remaining < 0.5f) Petrol else KalynoCorrect, label = "urgency")
        Box(Modifier.fillMaxWidth().height(8.dp).clip(ROUND).background(Line)) {
            Box(Modifier.fillMaxWidth(remaining.coerceIn(0f, 1f)).fillMaxHeight().clip(ROUND).background(urgency))
        }
        list.indices.chunked(10).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                group.forEach { n ->
                    Box(Modifier.weight(1f).height(24.dp).clickable { index = n; onPage(n) }, contentAlignment = Alignment.Center) {
                        val tall by animateDpAsState(if (n == index) 10.dp else 6.dp, label = "dot")
                        val tint by animateColorAsState(if (n == index || answers[n] >= 0) Petrol else Line, label = "dotColor")
                        Box(Modifier.fillMaxWidth().height(tall).clip(ROUND).background(tint))
                    }
                }
                repeat(10 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    } else {
        val percent = result.percent
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = rememberCountUp(percent, 1400)
            Stars(PsyScoring.stars(percent))
            Text(
                if (percent >= 80) "Tu as géré !" else if (percent >= 50) "Bien joué, continue" else "On reprend, ça va venir",
                fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink
            )
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                if (percent >= 80) ConfettiBurst(Modifier.matchParentSize())
                CircularProgressIndicator(progress = { shown / 100f }, modifier = Modifier.size(140.dp), strokeWidth = 8.dp, trackColor = Line)
                Text("$shown %", fontSize = 30.sp, fontWeight = FontWeight.Bold)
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
                        .put("correct_count", good).put("total_count", list.size)
                        .put("duration_seconds", used).put("time_limit_seconds", limit)
                        .put("timed_out", used >= limit).put("answers", JSONArray(answers.toList()))
                )
            }.fold({ "" }, { "Résultat gardé sur le téléphone, réessayer l'envoi" })
        }
        if (saveState.isNotEmpty()) TextButton(onClick = { saveTry++ }) { Text(saveState) }
        Text("Correction détaillée", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }

    val question: @Composable (Int) -> Unit = { i ->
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
                        c != answers[i] -> if (done) Card else null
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
        if (done) Tile(PetrolSoft, Modifier.fillMaxWidth()) { Text(q.optString("explanation"), color = Ink) }
    }
    if (done) {
        list.indices.forEach { i ->
            Column(Modifier.entrance(i), verticalArrangement = Arrangement.spacedBy(12.dp)) { question(i) }
        }
    } else {
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(320)) { it / 2 * dir } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 2 * dir } + fadeOut(tween(200)))
            },
            label = "psyQuestion"
        ) { i ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { question(i) }
        }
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
