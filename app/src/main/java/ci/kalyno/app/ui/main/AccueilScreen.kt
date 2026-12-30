package ci.kalyno.app.ui.main

import ci.kalyno.app.ui.theme.KalynoCardBrush
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.components.rememberHaptic
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import ci.kalyno.app.ui.explorer.prettyTitle
import ci.kalyno.app.ui.theme.KalynoLightBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.StreakLogic
import ci.kalyno.app.data.badges.BadgeCatalog
import ci.kalyno.app.data.badges.BadgeCategory
import ci.kalyno.app.data.badges.BadgeDef
import ci.kalyno.app.data.dashboard.DailyQuote
import ci.kalyno.app.data.dashboard.DashboardUiState
import ci.kalyno.app.data.dashboard.LastLessonUi
import ci.kalyno.app.ui.components.DriftingBlob
import ci.kalyno.app.ui.components.KalynoErrorCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.OfflineBanner
import ci.kalyno.app.ui.components.rememberIsOnline
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.rememberPulse
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.onboarding.tourTarget
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoTealDark
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow

/**
 * Écran d'Accueil (Command Center).
 *
 * - Sans défilement sur un téléphone courant : la citation prend la place restante et défile dans sa
 *   propre carte. Contenu plafonné à 840 dp sur tablette.
 * - Aucune mention de classe ou de niveau (rôle du Profil), aucun emoji, aucune donnée en dur :
 *   tout vient de [DashboardUiState] (série, révisions, examen, citation, message du coach publiés
 *   par l'admin) ou du catalogue de badges (paliers de série). Seules les phrases du coach ont un
 *   repli écrit dans l'appli, utilisé quand l'admin n'en a publié aucune.
 *
 * [onStartMission] est conservé pour ne pas toucher à MainScreen ; l'Accueil ne l'utilise plus.
 */
@Composable
fun AccueilScreen(
    state: DashboardUiState,
    onStartMission: () -> Unit,
    onReviewUrgent: () -> Unit,
    onRetry: () -> Unit,
    onResumeLastLesson: (LastLessonUi) -> Unit,
    onShuffleQuote: () -> Unit = {},
    onToggleFavoriteQuote: (DailyQuote) -> Unit = {},
    onSessionMinutes: (Int) -> Unit = {},
    onOpenProgress: () -> Unit = {},
    nickname: String = "",
    onOpenExplorer: () -> Unit = {},
    onShieldEventSeen: () -> Unit = {}
) {
    // Annonce unique quand un bouclier vient d'être gagné ou utilisé
    state.shieldEvent?.let { event ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onShieldEventSeen,
            containerColor = KalynoSurface,
            title = {
                Text(
                    text = ci.kalyno.app.data.ShieldMessages.title(event),
                    color = KalynoText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = ci.kalyno.app.data.ShieldMessages.body(
                        event, state.streak, StreakLogic.dayOf(System.currentTimeMillis())
                    ),
                    color = KalynoText
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = onShieldEventSeen) {
                    Text(text = "C'est noté", color = KalynoAmberDeep, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Détail de la série : s'ouvre en touchant la flamme à côté de la salutation
    var showStreak by rememberSaveable { mutableStateOf(false) }
    if (showStreak) {
        StreakDetailsSheet(
            streak = state.streak,
            doneToday = state.streakDoneToday,
            goals = state.streakGoals,
            shields = state.streakShields,
            weekly = state.weekly,
            nickname = state.nickname,
            readinessPercent = state.readiness?.percent,
            onDismiss = { showStreak = false }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
    ) {
        val wide = maxWidth >= 600.dp
        // Écran courant : tout tient sans défiler. Très petit écran (ou mode partagé) : on laisse défiler.
        val fits = maxHeight >= 600.dp
        val dense = maxHeight < 780.dp
        val gap = if (dense) 10.dp else 14.dp
        val sidePadding = if (wide) 32.dp else 20.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .then(if (fits) Modifier.weight(1f) else Modifier)
                    .padding(horizontal = sidePadding, vertical = if (dense) 8.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                if (!rememberIsOnline()) OfflineBanner()

                SunHeader(
                    streak = state.streak,
                    doneToday = state.streakDoneToday,
                    nickname = nickname.ifBlank { state.nickname },
                    onStreakClick = { showStreak = true },
                    modifier = Modifier.tourTarget("sun").entrance(0)
                )

                SessionHero(
                    state = state,
                    onReviewUrgent = onReviewUrgent,
                    dense = dense,
                    onSessionMinutes = onSessionMinutes,
                    onResume = onResumeLastLesson,
                    onExplore = onOpenExplorer,
                    modifier = Modifier.tourTarget("session").entrance(1)
                )

                AnimatedVisibility(
                    visible = state.examDaysLeft != null,
                    enter = fadeIn() + expandVertically()
                ) {
                    state.examDaysLeft?.let { days ->
                        ExamStrip(
                            daysLeft = days,
                            label = state.examLabel,
                            coachLine = coachLine(state),
                            modifier = Modifier.tourTarget("exam").entrance(2)
                        )
                    }
                }

                if (state.examDaysLeft == null) {
                    state.heroMessage?.takeIf { it.isNotBlank() }?.let {
                        CoachNote(text = it, modifier = Modifier.entrance(2))
                    }
                }

                state.error?.let { KalynoErrorCard(message = it, onRetry = onRetry) }

                ProgressStrip(
                    masteredCards = state.masteredCards.size,
                    retentionScore = state.retentionScore,
                    onOpenDetail = onOpenProgress,
                    modifier = Modifier.tourTarget("progress").entrance(3)
                )

                if (state.dailyQuote != null || !state.quoteReady) {
                    QuoteModule(
                        state = state,
                        onShuffle = onShuffleQuote,
                        onToggleFavorite = onToggleFavoriteQuote,
                        modifier = Modifier
                            .fillMaxWidth()
                            .tourTarget("quote")
                            .then(if (fits) Modifier.weight(1f) else Modifier.height(200.dp))
                            .entrance(4)
                    )
                }
            }
        }
    }
}

// ---------- 1. En-tête signature : le soleil du jour ----------

/**
 * En-tête propre à KALYNO : un soleil sur un arc. Il reste bas à l'horizon tant que la session du jour n'est pas
 * validée, et monte au zénith (avec ses rayons) quand elle l'est. La série d'affilée est au centre de l'arc ; un
 * toucher ouvre son détail. Ni date ni salutation : la phrase dit où en est la journée.
 */
@Composable
private fun SunHeader(
    streak: Int,
    doneToday: Boolean,
    nickname: String,
    onStreakClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptic()
    val streakLabel = if (streak <= 1) "Série de $streak jour" else "Série de $streak jours"
    val shownStreak = rememberCountUp(streak, durationMillis = 900)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "sunPress"
    )
    // Position du soleil sur l'arc : 0 = horizon gauche, 0,5 = zénith
    val sunPos by animateFloatAsState(
        targetValue = if (doneToday) 0.5f else 0.1f,
        animationSpec = tween(durationMillis = 1300),
        label = "sunPos"
    )
    val breathe = rememberPulse(min = 0f, max = 1f, durationMillis = 1800)
    val sunColor = KalynoLightBlue
    val sunCore = KalynoYellow
    val trackColor = KalynoOutline

    val headline: String
    val sub: String
    when {
        doneToday -> {
            headline = "Journée validée"
            sub = "Ton soleil est au plus haut. Reviens demain pour garder ta série."
        }
        streak > 0 -> {
            headline = "Garde ta flamme allumée"
            sub = "Une session ou une leçon et ta série passe à ${streak + 1}."
        }
        else -> {
            headline = "Lève ton soleil"
            sub = "Une seule session suffit pour lancer ta série."
        }
    }
    val tag = nickname.trim().takeIf { it.isNotEmpty() }?.let { "SOLEIL DE ${it.uppercase()}" } ?: "TON SOLEIL"

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 132.dp, height = 78.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "$streakLabel. Voir le détail"
                    role = Role.Button
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = "Voir le détail de ma série"
                ) {
                    haptic()
                    onStreakClick()
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val stroke = 9.dp.toPx()
                val radius = size.width / 2f - stroke
                val center = Offset(size.width / 2f, size.height - 4.dp.toPx())
                val topLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2f, radius * 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                val sweep = 180f * sunPos
                drawArc(
                    color = sunColor,
                    startAngle = 180f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )

                // Le soleil, au bout de l'arc lumineux
                val angle = (180f + sweep) * (PI.toFloat() / 180f)
                val sun = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
                val halo = 30.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(sunColor.copy(alpha = if (doneToday) 0.40f else 0.22f), Color.Transparent),
                        center = sun,
                        radius = halo
                    ),
                    radius = halo,
                    center = sun
                )
                if (doneToday) {
                    // Rayons : visibles seulement quand la journée est validée
                    for (k in 0 until 8) {
                        val a = k * (PI.toFloat() / 4f) + breathe * 0.12f
                        val dx = cos(a)
                        val dy = sin(a)
                        val inner = 13.dp.toPx()
                        val outer = inner + 4.dp.toPx() + 2.dp.toPx() * breathe
                        drawLine(
                            color = sunColor,
                            start = Offset(sun.x + dx * inner, sun.y + dy * inner),
                            end = Offset(sun.x + dx * outer, sun.y + dy * outer),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                val disc = 9.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(colors = listOf(sunCore, sunColor), center = sun, radius = disc),
                    radius = disc,
                    center = sun
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Text(
                    text = shownStreak.toString(),
                    color = KalynoText,
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (streak <= 1) "jour" else "jours",
                    color = KalynoMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tag,
                color = KalynoAmberDeep,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = headline,
                color = KalynoText,
                fontSize = 20.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = sub,
                color = KalynoMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------- 2. Hero : la session du jour (le déclencheur d'habitude) ----------

@Composable
private fun SessionHero(
    state: DashboardUiState,
    onReviewUrgent: () -> Unit,
    onSessionMinutes: (Int) -> Unit,
    onResume: (LastLessonUi) -> Unit,
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
    dense: Boolean = false
) {
    val urgent = state.urgentTotal
    val lastLesson = state.lastLesson
    val shownUrgent = rememberCountUp(urgent, durationMillis = 900)

    val title: String
    val subtitle: String?
    val cta: String
    val action: () -> Unit
    when {
        urgent > 0 -> {
            title = if (urgent == 1) "1 notion t'attend" else "$shownUrgent notions t'attendent"
            // Le détail du rattrapage (faites / restantes) vit désormais dans le Dojo
            subtitle = "Une session courte pour les ancrer durablement en mémoire."
            cta = "Réviser maintenant"
            action = onReviewUrgent
        }
        lastLesson != null -> {
            // Le Dojo et l'en-tête disent déjà que tout est à jour : ici, on montre la suite concrète
            title = "Prochaine étape"
            subtitle = null
            cta = "Reprendre l'aventure"
            action = { onResume(lastLesson) }
        }
        else -> {
            title = "Un nouveau chapitre t'attend"
            subtitle = "C'est le bon moment pour attaquer un nouveau chapitre."
            cta = "Explorer les chapitres"
            action = onExplore
        }
    }

    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(KalynoBlue, KalynoTealDark)))
    ) {
        // Halo de soleil en haut à droite (l'accent de la marque)
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val center = Offset(size.width * 0.92f, size.height * 0.04f)
                    val radius = size.width * 0.7f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(KalynoLightBlue.copy(alpha = 0.32f), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
        )
        Column(modifier = Modifier.padding(if (dense) 16.dp else 22.dp)) {
            Text(
                text = "TA SESSION DU JOUR",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = if (dense) 20.sp else 24.sp,
                lineHeight = if (dense) 25.sp else 30.sp,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null && !dense) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (urgent <= 0 && lastLesson != null) {
                Spacer(Modifier.height(14.dp))
                NextStepBlock(lesson = lastLesson)
            }
            if (urgent > 0) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Combien de temps as-tu ?",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                SessionLengthPicker(selected = state.sessionMinutes, onSelect = onSessionMinutes, onDark = true)
            }
            Spacer(Modifier.height(if (dense) 12.dp else 18.dp))
            KalynoPrimaryButton(
                label = cta,
                onClick = action,
                height = if (dense) 46.dp else 52.dp,
                container = KalynoLightBlue,
                content = SunInk
            )
        }
    }
}

/** Encre fixe de la marque : texte du bouton « soleil », lisible en clair comme en sombre. */
private val SunInk = Color(0xFF14213D)

/** Où l'élève en était : matière, leçon, séance et avancement réel de la leçon. */
@Composable
private fun NextStepBlock(lesson: LastLessonUi) {
    Column {
        if (lesson.subjectName.isNotBlank()) {
            Text(
                text = lesson.subjectName.uppercase(),
                color = KalynoLightBlue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = prettyTitle(lesson.chapterTitle),
            color = Color.White,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        lesson.sessionTitle?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                text = it,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (lesson.totalCards > 0) {
            Spacer(Modifier.height(12.dp))
            KalynoProgressBar(
                progress = lesson.progress,
                height = 6.dp,
                color = KalynoLightBlue,
                track = Color.White.copy(alpha = 0.22f)
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "${lesson.discoveredCards}/${lesson.totalCards} cartes découvertes",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

// ---------- 3. Compte à rebours (date et intitulé publiés par l'admin) ----------

@Composable
private fun ExamStrip(
    daysLeft: Int,
    label: String?,
    coachLine: String?,
    modifier: Modifier = Modifier
) {
    val shown = rememberCountUp(daysLeft, durationMillis = 1000)
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(KalynoBlue)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = if (daysLeft == 0) "Jour J" else "J-$shown",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (!label.isNullOrBlank()) label else "avant les épreuves",
                color = KalynoText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!coachLine.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = coachLine,
                    color = KalynoMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Message du coach publié par l'admin, affiché seul quand aucune date d'examen n'est publiée. */
@Composable
private fun CoachNote(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KalynoBlueSoft),
            contentAlignment = Alignment.Center
        ) {
            KalynoSvgIcon(name = "sparkles", size = 20.dp, tint = KalynoBlue)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            color = KalynoText,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Message du coach : priorité au texte publié par l'admin ([DashboardUiState.heroMessage], table
 * `home_messages`). À défaut, une phrase générée côté client selon l'activité de l'élève — pas une
 * donnée éducative, juste une tournure motivante en nouchi léger, jamais la même à chaque relance
 * d'écran pour un même état (choisie sur le jour courant).
 */
private fun coachLine(state: DashboardUiState): String? {
    state.heroMessage?.takeIf { it.isNotBlank() }?.let { return it }

    val pool = when {
        state.urgentTotal >= 10 ->
            listOf(
                "Y'a du taf qui t'attend au Dojo, mais tu gères ça tranquille !",
                "Le cerveau est chaud, il faut juste le nourrir un peu, on y va !"
            )
        state.urgentTotal > 0 ->
            listOf(
                "Petit coup au Dojo et c'est réglé, on avance doucement mais sûrement !",
                "Quelques notions à revoir, rien de sorcier, tu connais la musique !"
            )
        state.streak >= 7 ->
            listOf(
                "Ça fait des jours que tu tiens, respect, continue comme ça !",
                "Série solide, le cerveau commence à kiffer la routine !"
            )
        state.waiting != null ->
            listOf("Petite pause. ${state.waiting}")
        else ->
            listOf(
                "Tout est à jour, profite pour avancer dans l'Explorer !",
                "Rien d'urgent pour le moment, c'est le bon moment pour explorer un nouveau chapitre !"
            )
    }
    if (pool.isEmpty()) return null
    val dayIndex = (System.currentTimeMillis() / 86_400_000L).toInt()
    return pool[((dayIndex % pool.size) + pool.size) % pool.size]
}
