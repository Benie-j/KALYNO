package ci.kalyno.app.ui.exercises

import ci.kalyno.app.ui.theme.KalynoCardBrush
import androidx.compose.runtime.saveable.rememberSaveable
import ci.kalyno.app.ui.dojo.CalculatorModel
import ci.kalyno.app.ui.dojo.ScientificCalculatorDialog
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.ConfettiBurst
import ci.kalyno.app.ui.components.DriftingBlob
import ci.kalyno.app.ui.components.KalynoAurora
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.KalynoRing
import ci.kalyno.app.ui.components.ShimmerBlock
import ci.kalyno.app.ui.components.bouncyClick
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.components.sheen
import ci.kalyno.app.ui.explorer.RichText
import ci.kalyno.app.ui.theme.KalynoPurpleSoft
import ci.kalyno.app.ui.explorer.disciplineAccent
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoPurple
import ci.kalyno.app.ui.theme.KalynoRetry
import ci.kalyno.app.ui.theme.KalynoTealDark
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// ===========================================================================
// Exercices IA : « le Labo ».
// Un orbe qui émet des ondes, un parcours qui se remplit, des défis présentés comme des
// tickets numérotés, une correction qui célèbre. Couleurs inchangées (palette KALYNO).
// ===========================================================================

// ---------------------------------------------------------------------------
// Aides
// ---------------------------------------------------------------------------

private data class KindInfo(val icon: String, val label: String, val mission: String, val badge: String)

private fun kindInfo(kind: String): KindInfo = when (kind) {
    "qcm", "multiple_choice" -> KindInfo("target", "CHOIX MULTIPLES", "Fais ton choix", "QCM")
    "table" -> KindInfo("layers", "TABLEAU À COMPLÉTER", "Complète le tableau", "TABLEAU")
    else -> KindInfo("pen-line", "RÉPONSE ÉCRITE", "Construis ta réponse", "RÉDACTION")
}

private fun difficultyLevel(raw: String): Int = when (raw.lowercase()) {
    "easy", "facile", "beginner" -> 1
    "medium", "intermediate", "moyen" -> 2
    "hard", "difficult", "difficile", "advanced" -> 3
    else -> 0
}

private fun difficultyLabel(level: Int): String = when (level) {
    1 -> "Facile"
    2 -> "Intermédiaire"
    3 -> "Avancé"
    else -> "Entraînement"
}

internal fun blankKeysOf(rows: JSONArray): Set<String> {
    val keys = linkedSetOf<String>()
    for (r in 0 until rows.length()) {
        val row = rows.optJSONArray(r) ?: JSONArray()
        for (c in 0 until row.length()) {
            val cell = row.optJSONObject(c) ?: JSONObject()
            if (cell.optString("type") == "blank") {
                val key = cell.optString("key")
                if (key.isNotBlank()) keys.add(key)
            }
        }
    }
    return keys
}

@Composable
internal fun kalynoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = KalynoBlue,
    unfocusedBorderColor = KalynoOutline,
    cursorColor = KalynoBlue,
    focusedTextColor = KalynoText,
    unfocusedTextColor = KalynoText,
    focusedContainerColor = KalynoSurface,
    unfocusedContainerColor = KalynoSurface
)

// ---------------------------------------------------------------------------
// Petits éléments animés
// ---------------------------------------------------------------------------

/** Pastilles de difficulté (1 à 3 points). Rien n'est affiché si le niveau est inconnu. */
@Composable
private fun DifficultyDots(level: Int, onDark: Boolean = false) {
    if (level <= 0) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 1..3) {
            val filled = i <= level
            val color = when {
                filled && onDark -> Color.White
                filled -> KalynoYellow
                onDark -> Color.White.copy(alpha = 0.3f)
                else -> KalynoOutline
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * L'orbe du Labo : un noyau Vert Pétrole portant l'icône des exercices IA, qui flotte doucement
 * et émet des ondes de sonar. Sert de signature visuelle à l'onglet.
 */
@Composable
internal fun AiOrb(modifier: Modifier = Modifier, diameter: Dp = 56.dp) {
    val transition = rememberInfiniteTransition(label = "orb")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2600, easing = LinearEasing)),
        label = "orbWave"
    )
    val bob by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBob"
    )

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer { translationY = bob * 2.dp.toPx() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val core = this.size.minDimension * 0.39f
            val reach = this.size.minDimension * 0.5f
            for (k in 0..1) {
                val p = (wave + k * 0.5f) % 1f
                drawCircle(
                    color = KalynoBlue.copy(alpha = (1f - p) * 0.35f),
                    radius = core + (reach - core) * p,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
        Box(
            modifier = Modifier
                .size(diameter * 0.78f)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(KalynoBlue, KalynoTealDark))),
            contentAlignment = Alignment.Center
        ) {
            KalynoSvgIcon(name = "exercise-spark", size = diameter * 0.42f, tint = Color.White)
        }
    }
}

/** Trois points qui rebondissent : « l'IA réfléchit ». */
@Composable
internal fun ThinkingDots(color: Color = KalynoBlue) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            val lift by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(i * 160)
                ),
                label = "dot$i"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        translationY = -lift * 5.dp.toPx()
                        alpha = 0.45f + 0.55f * lift
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun rememberSpin(): State<Float> {
    val transition = rememberInfiniteTransition(label = "spin")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "spinAngle"
    )
}

/**
 * Aperçu léger d'un énoncé pour la liste : texte brut, sans HTML ni WebView KaTeX.
 * L'énoncé complet (formules comprises) reste affiché en entier dans l'écran de résolution.
 */
private fun plainPreview(raw: String): String {
    var s = raw
    s = s.replace(Regex("<br\\s*/?>|</p>|</li>", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("<[^>]+>"), "")
    s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    s = s.replace(Regex("\\\\frac\\{([^{}]*)\\}\\{([^{}]*)\\}"), "$1/$2")
    s = s.replace(Regex("\\\\sqrt\\{([^{}]*)\\}"), "√($1)")
    s = s.replace("\\times", "×").replace("\\div", "÷").replace("\\cdot", "·")
        .replace("\\left", "").replace("\\right", "").replace("\\,", " ")
    s = s.replace("$", "").replace("{", "").replace("}", "")
    return s.replace(Regex("\\s+"), " ").trim()
}

// ===========================================================================
// LISTE DES DÉFIS
// ===========================================================================

@Composable
internal fun ExerciseListContent(
    exercises: List<JSONObject>,
    loading: Boolean,
    error: String?,
    filter: String,
    onFilterChange: (String) -> Unit,
    isCompleted: (JSONObject) -> Boolean,
    onRefresh: () -> Unit,
    onOpen: (JSONObject) -> Unit,
    onGenerate: (String) -> Unit = {},
    subjects: List<ci.kalyno.app.data.LearningSubject> = emptyList(),
    generating: Boolean = false,
    notice: String? = null,
    catalog: ExerciseCatalog = ExerciseCatalog.EMPTY,
    expandedSubjects: Set<String> = emptySet(),
    onToggleSubject: (String) -> Unit = {},
    onOpenLeaderboard: () -> Unit = {}
) {
    val haptic = rememberHaptic()
    var openKey by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val allGroups = remember(exercises, catalog) { catalog.group(exercises, exercises, isCompleted) }
    // Toutes les matières, même sans exercice
    val groups = allGroups + subjects
        .filter { s -> s.chapters.isNotEmpty() && allGroups.none { it.key == s.id } }
        .map { ExerciseSubjectGroup(it.id, it.name, null, 0, 0, emptyList()) }
    val open = groups.firstOrNull { it.key == openKey }
    if (open != null) {
        SubjectExercisesScreen(
            subject = open, exercises = exercises, catalog = catalog, filter = filter,
            onFilterChange = onFilterChange, isCompleted = isCompleted, onOpen = onOpen,
            onGenerate = { onGenerate(open.key) }, generating = generating, notice = notice,
            onBack = { openKey = null }
        )
        return
    }
    val completedCount = exercises.count { isCompleted(it) }
    val remaining = exercises.size - completedCount
    val progress = if (exercises.isEmpty()) 0f else completedCount.toFloat() / exercises.size
    val next = exercises.firstOrNull { !isCompleted(it) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ----- En-tête : orbe + titre + actualiser -----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .entrance(0),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiOrb(diameter = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Exercices",
                    color = KalynoText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Taillés pour toi, corrigés par KALYNO",
                    color = KalynoMuted,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            val spin: State<Float>? = if (loading) rememberSpin() else null
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .bouncyClick(shape = CircleShape, enabled = !loading) {
                        haptic()
                        onRefresh()
                    }
                    .background(KalynoCardBrush)
                    .border(1.dp, KalynoOutline, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.graphicsLayer { rotationZ = spin?.value ?: 0f }) {
                    KalynoSvgIcon(
                        name = "refresh-cw",
                        size = 20.dp,
                        tint = KalynoBlue,
                        contentDescription = "Actualiser"
                    )
                }
            }
        }

        // ----- Carte parcours -----
        val headline = when {
            exercises.isEmpty() -> "Ton labo est vide"
            remaining == 1 -> "1 défi t'attend"
            remaining > 1 -> "$remaining défis t'attendent"
            else -> "Labo vidé : bravo !"
        }
        val subline = when {
            exercises.isEmpty() -> "Choisis une matière et une leçon : KALYNO te prépare des exercices."
            remaining > 0 -> "$completedCount sur ${exercises.size} relevés. Chaque réponse est analysée."
            else -> "Tu as relevé les ${exercises.size} défis disponibles."
        }

        KalynoAurora(modifier = Modifier.fillMaxWidth().entrance(1)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        KalynoPill(
                            text = "TON LABO",
                            container = KalynoAmberSoft,
                            content = KalynoAmberDeep,
                            fontSize = 11
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = headline,
                            color = Color.White,
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = subline,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    val percent = rememberCountUp((progress * 100).roundToInt())
                    KalynoRing(
                        progress = progress,
                        diameter = 60.dp,
                        strokeWidth = 6.dp,
                        color = Color.White,
                        track = Color.White.copy(alpha = 0.22f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$percent%",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                if (next != null) {
                    Text(
                        text = "LANCER LE PROCHAIN DÉFI",
                        color = KalynoBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier
                            .bouncyClick(shape = CircleShape) {
                                haptic()
                                onOpen(next)
                            }
                            .background(KalynoCardBrush)
                            .sheen(color = KalynoBlue.copy(alpha = 0.16f))
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (error != null) {
            Text(text = error, color = KalynoDanger, fontSize = 13.sp)
        }

        groups.forEachIndexed { index, subject ->
            SubjectHeader(subject = subject, accentIndex = index, expanded = false, onToggle = { openKey = subject.key })
        }

        ci.kalyno.app.ui.explorer.CompetitionCard(onClick = onOpenLeaderboard)
    }
}

/** Écran d'une matière : demande d'exercices, filtres et exercices rangés par leçon. */
@Composable
private fun SubjectExercisesScreen(
    subject: ExerciseSubjectGroup,
    exercises: List<JSONObject>,
    catalog: ExerciseCatalog,
    filter: String,
    onFilterChange: (String) -> Unit,
    isCompleted: (JSONObject) -> Boolean,
    onOpen: (JSONObject) -> Unit,
    onGenerate: () -> Unit,
    generating: Boolean,
    notice: String?,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val visible = exercises.filter {
        when (filter) {
            "todo" -> !isCompleted(it)
            "done" -> isCompleted(it)
            else -> true
        }
    }
    val lessons = catalog.group(exercises, visible, isCompleted).firstOrNull { it.key == subject.key }?.lessons.orEmpty()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "‹  " + subject.name,
            color = KalynoText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().bouncyClick(shape = RoundedCornerShape(12.dp), onClick = onBack).padding(vertical = 6.dp)
        )
        KalynoPrimaryButton(
            label = if (generating) "EN COURS…" else "DEMANDER DES EXERCICES",
            onClick = onGenerate,
            enabled = !generating,
            height = 52.dp,
            modifier = Modifier.fillMaxWidth()
        )
        if (notice != null) Text(text = notice, color = KalynoBlue, fontSize = 13.sp)
        SegmentedFilter(
            selected = filter,
            counts = listOf(subject.total, subject.total - subject.done, subject.done),
            onSelect = onFilterChange
        )
        if (lessons.isEmpty()) {
            Text(text = "Aucun exercice ici pour le moment.", color = KalynoMuted, fontSize = 14.sp)
        }
        lessons.forEach { lesson ->
            LessonBlock(lesson = lesson, numberOf = { exercises.indexOf(it) + 1 }, isCompleted = isCompleted, onOpen = onOpen)
        }
    }
}

/** Sélecteur à trois segments : la pastille Vert Pétrole glisse d'un choix à l'autre. */
@Composable
private fun SegmentedFilter(
    selected: String,
    counts: List<Int>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptic()
    val options = listOf("all" to "Tout", "todo" to "À faire", "done" to "Terminés")
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val shape = RoundedCornerShape(16.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
    ) {
        val segment = maxWidth / options.size
        val thumbX by animateDpAsState(
            targetValue = segment * index,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "segmentThumb"
        )
        Box(
            modifier = Modifier
                .offset(x = thumbX)
                .width(segment)
                .fillMaxHeight()
                .padding(4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(KalynoBlue)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { i, option ->
                val active = i == index
                val textColor by animateColorAsState(
                    targetValue = if (active) Color.White else KalynoMuted,
                    animationSpec = tween(180),
                    label = "segmentText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            haptic()
                            onSelect(option.first)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${option.second} · ${counts.getOrElse(i) { 0 }}",
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Un défi présenté comme un ticket : numéro, type, titre, aperçu de l'énoncé, difficulté. */
@Composable
internal fun ExerciseCard(
    number: Int,
    exercise: JSONObject,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kind = kindInfo(exercise.optString("kind"))
    val level = difficultyLevel(exercise.optString("difficulty"))
    // Une couleur par défi, comme les matières de l'onglet Cours
    val (accentSoft, accent) = if (done) KalynoCorrectSoft to KalynoCorrect else disciplineAccent(number - 1)
    val title = exercise.optString("title").ifBlank { "Défi $number" }
    val statement = exercise.optString("statement")

    KalynoCard(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    KalynoSvgIcon(
                        name = if (done) "check" else kind.icon,
                        size = 24.dp,
                        tint = accent
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "N°" + number.toString().padStart(2, '0'),
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = kind.label,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    KalynoPill(
                        text = if (done) "Terminé" else "À faire",
                        container = if (done) KalynoCorrectSoft else KalynoAmberSoft,
                        content = if (done) KalynoCorrectText else KalynoAmberDeep,
                        fontSize = 11
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = title,
                    color = KalynoText,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = remember(statement) { plainPreview(statement) },
                    color = KalynoMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DifficultyDots(level)
                        if (level > 0) {
                            Text(
                                text = difficultyLabel(level),
                                color = KalynoMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (done) "Revoir" else "Relever le défi",
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.width(4.dp))
                        KalynoSvgIcon(name = "chevron-right", size = 14.dp, tint = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLab(
    noExercises: Boolean,
    filter: String,
    loading: Boolean,
    onGenerate: () -> Unit,
    generating: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AiOrb(diameter = 110.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (noExercises) "Aucun exercice pour l'instant" else "Tout est à jour !",
            color = KalynoText,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                noExercises -> "Demande à KALYNO des exercices sur la matière, la leçon et la séance que tu veux réviser."
                filter == "todo" -> "Tu as terminé tous les exercices disponibles. Bravo !"
                else -> "Aucun exercice dans cette catégorie pour le moment."
            },
            color = KalynoMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (noExercises) {
            Spacer(Modifier.height(16.dp))
            KalynoPrimaryButton(
                label = "DEMANDER DES EXERCICES",
                onClick = onGenerate,
                enabled = !loading && !generating,
                height = 48.dp
            )
        }
    }
}

// ===========================================================================
// RÉSOLUTION D'UN DÉFI + BILAN
// ===========================================================================

@Composable
internal fun ExerciseSolveContent(
    exercise: JSONObject,
    position: Int,
    total: Int,
    result: JSONObject?,
    loading: Boolean,
    error: String?,
    selectedChoices: Set<Int>,
    onToggleChoice: (Int) -> Unit,
    tableAnswers: Map<String, String>,
    onTableAnswer: (String, String) -> Unit,
    freeAnswer: String,
    onFreeAnswer: (String) -> Unit,
    reasoningAnswer: String,
    onReasoningAnswer: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    onNext: (() -> Unit)?
) {
    // Position du bouton calculatrice (parts de l'espace libre) : gardée d'un défi à l'autre
    var calculatorX by rememberSaveable { mutableStateOf(0f) }
    var calculatorY by rememberSaveable { mutableStateOf(0.5f) }

    // Repart de zéro (défilement compris) à chaque nouveau défi
    key(exercise.optString("id")) {
        val kindRaw = exercise.optString("kind")
        val kind = kindInfo(kindRaw)
        val level = difficultyLevel(exercise.optString("difficulty"))
        val payload = exercise.optJSONObject("payload") ?: JSONObject()
        val isQcm = kindRaw == "qcm" || kindRaw == "multiple_choice"
        val scroll = rememberScrollState()
        val haptic = rememberHaptic()
        val calculator = remember { CalculatorModel() }
        var calculatorOpen by remember { mutableStateOf(false) }

        // La correction arrive en haut de page
        LaunchedEffect(result) { scroll.animateScrollTo(0) }

        val verdict = result?.optString("verdict")?.lowercase().orEmpty()
        val celebrate = result != null && verdict in setOf("correct", "success", "passed")

        // Petite vibration de victoire quand la réponse est juste
        LaunchedEffect(celebrate) { if (celebrate) haptic() }

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        top = 14.dp,
                        bottom = if (result == null) 150.dp else 28.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // ----- Barre du haut : retour, progression, difficulté -----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .bouncyClick(shape = CircleShape) {
                                haptic()
                                onBack()
                            }
                            .background(KalynoCardBrush)
                            .border(1.dp, KalynoOutline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        KalynoSvgIcon(
                            name = "arrow-left",
                            size = 22.dp,
                            tint = KalynoText,
                            contentDescription = "Retour à mes exercices"
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Défi $position",
                                color = KalynoText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = " sur $total",
                                color = KalynoMuted,
                                fontSize = 13.sp
                            )
                        }
                        KalynoProgressBar(
                            progress = position.toFloat() / total.toFloat(),
                            height = 6.dp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(KalynoAmberSoft)
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        DifficultyDots(level)
                        Text(
                            text = difficultyLabel(level).uppercase(),
                            color = KalynoAmberDeep,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp
                        )
                    }
                }

                // ----- Titre du défi -----
                KalynoAurora(modifier = Modifier.fillMaxWidth().entrance(0)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                KalynoSvgIcon(name = kind.icon, size = 18.dp, tint = Color.White)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "DÉFI · ${kind.label}",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                        RichText(
                            html = exercise.optString("title"),
                            color = Color.White,
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // ----- Énoncé -----
                KalynoCard(
                    modifier = Modifier.entrance(1),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KalynoPill(text = "ÉNONCÉ", container = KalynoAmberSoft, content = KalynoAmberDeep, fontSize = 11)
                        Spacer(Modifier.width(8.dp))
                        Text(text = "Lis attentivement", color = KalynoMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    RichText(
                        html = exercise.optString("statement"),
                        color = KalynoText,
                        fontSize = 16.sp,
                        lineHeight = 24.sp
                    )
                }

                if (result == null) {
                    // ----- Zone de réponse -----
                    KalynoCard(
                        modifier = Modifier.entrance(2),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "TA MISSION",
                                    color = KalynoPurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = kind.mission,
                                    color = KalynoText,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            KalynoPill(text = kind.badge, container = KalynoPurpleSoft, content = KalynoPurple, fontSize = 11)
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(KalynoOutline)
                        )
                        Spacer(Modifier.height(14.dp))

                        when {
                            isQcm -> QcmAnswer(
                                choices = payload.optJSONArray("choices") ?: JSONArray(),
                                selected = selectedChoices,
                                onToggle = onToggleChoice
                            )

                            kindRaw == "table" -> TableAnswer(
                                payload = payload,
                                answers = tableAnswers,
                                onAnswer = onTableAnswer
                            )

                            else -> FreeTextAnswer(
                                reasoning = reasoningAnswer,
                                onReasoning = onReasoningAnswer,
                                answer = freeAnswer,
                                onAnswer = onFreeAnswer
                            )
                        }
                    }
                } else {
                    ExerciseResultBlocks(
                        correction = result,
                        verdict = verdict,
                        onBack = onBack,
                        onNext = onNext
                    )
                }
            }

            if (celebrate) ConfettiBurst()

            if (result == null) {
                SolveFooter(
                    loading = loading,
                    error = error,
                    onSubmit = onSubmit,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
                MovableCalculatorButton(
                    x = calculatorX,
                    y = calculatorY,
                    onMove = { newX, newY ->
                        calculatorX = newX
                        calculatorY = newY
                    },
                    onClick = {
                        haptic()
                        calculatorOpen = true
                    }
                )
            }
        }

        if (calculatorOpen && result == null) {
            ScientificCalculatorDialog(
                model = calculator,
                // Le résultat ne se recopie que dans une réponse rédigée
                canUseResult = !isQcm && kindRaw != "table" && !loading,
                onUseResult = {
                    onFreeAnswer(it)
                    calculatorOpen = false
                },
                onDismiss = { calculatorOpen = false }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Réponses
// ---------------------------------------------------------------------------
