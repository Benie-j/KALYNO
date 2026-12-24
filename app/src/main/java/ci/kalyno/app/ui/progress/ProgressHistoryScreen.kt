package ci.kalyno.app.ui.progress

import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ci.kalyno.app.data.dashboard.MasteredCard
import ci.kalyno.app.data.dashboard.MasteredNotion
import ci.kalyno.app.data.dashboard.MasteryTier
import ci.kalyno.app.data.dashboard.SubjectProgress
import ci.kalyno.app.ui.components.SectionHeader
import ci.kalyno.app.ui.components.DriftingBlob
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.KalynoRing
import ci.kalyno.app.ui.components.MathText
import ci.kalyno.app.ui.components.ShimmerBlock
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.components.rememberPulse
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetryText
import ci.kalyno.app.ui.theme.KalynoShadow
import ci.kalyno.app.ui.theme.KalynoTealDark
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow

private val SideMargin = 16.dp

/** Les quatre écrans de « Ma progression » : l'accueil et les trois écrans détaillés. */
private enum class ProgressSection { HUB, HISTORY, CARDS, SHEETS, NOTIONS, EXAM }

/**
 * « Ma progression » : un accueil (rétention, bilan, semaine) et trois cartes cliquables qui ouvrent chacune
 * un écran détaillé classé par matière puis par leçon : Historique du Dojo, Cartes apprises, Fiches apprises.
 * Tout vient de Room (hors-ligne) ; [retentionScore] est la rétention FSRS déjà calculée par le tableau de bord,
 * pour que le chiffre soit identique à celui de la carte.
 */
@Composable
fun ProgressHistoryScreen(
    levelId: String,
    retentionScore: Float?,
    onBack: () -> Unit,
    masteredCount: Int? = null,
    masteredCards: List<MasteredCard> = emptyList(),
    masteredNotions: List<MasteredNotion> = emptyList(),
    readiness: ci.kalyno.app.data.srs.ExamReadinessReport? = null,
    examLabel: String? = null,
    dueCards: Int = 0,
    waiting: String? = null,
    streak: Int = 0,
    streakDoneToday: Boolean = false,
    streakShields: Int = 0,
    subjectProgress: List<SubjectProgress> = emptyList(),
    onReview: () -> Unit = {},
    // Un ViewModel par classe : changer de classe ne réutilise jamais l'historique de la précédente
    viewModel: ProgressHistoryViewModel = viewModel(key = "history-$levelId")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf(ProgressSection.HUB) }

    // Retour système : écran détaillé -> accueil de la progression (puis MainScreen reprend la main)
    BackHandler(enabled = section != ProgressSection.HUB) { section = ProgressSection.HUB }

    AnimatedContent(
        targetState = section,
        transitionSpec = {
            val dir = if (targetState != ProgressSection.HUB) 1 else -1
            (slideInHorizontally(tween(300)) { it / 4 * dir } + fadeIn(tween(300))) togetherWith
                (slideOutHorizontally(tween(300)) { -it / 6 * dir } + fadeOut(tween(180)))
        },
        label = "progressSection"
    ) { current ->
        when (current) {
            ProgressSection.HUB -> ProgressHub(
                retentionScore = retentionScore,
                masteredCount = masteredCount,
                masteredCards = masteredCards,
                readiness = readiness,
                today = TodayUi(dueCards, waiting, streak, streakDoneToday, streakShields),
                subjects = subjectProgress,
                onReview = onReview,
                state = state,
                onBack = onBack,
                onOpen = { section = it }
            )

            ProgressSection.HISTORY -> HistoryDetailScreen(
                viewModel = viewModel,
                onBack = { section = ProgressSection.HUB }
            )

            ProgressSection.CARDS -> MasteredDetailScreen(
                cards = masteredCards,
                onBack = { section = ProgressSection.HUB }
            )

            ProgressSection.NOTIONS -> MasteredNotionsDetailScreen(
                notions = masteredNotions,
                onBack = { section = ProgressSection.HUB }
            )

            // Le bouton d'entrée n'existe que si le bilan existe : readiness n'est donc jamais nul ici
            ProgressSection.EXAM -> readiness?.let {
                ExamReadinessDetailScreen(
                    report = it,
                    examLabel = examLabel,
                    onBack = { section = ProgressSection.HUB }
                )
            }

            ProgressSection.SHEETS -> SheetsDetailScreen(
                viewModel = viewModel,
                onBack = { section = ProgressSection.HUB }
            )
        }
    }
}

@Composable
private fun ProgressHub(
    retentionScore: Float?,
    masteredCount: Int?,
    masteredCards: List<MasteredCard>,
    readiness: ci.kalyno.app.data.srs.ExamReadinessReport?,
    today: TodayUi,
    subjects: List<SubjectProgress>,
    onReview: () -> Unit,
    state: ProgressHistoryUiState,
    onBack: () -> Unit,
    onOpen: (ProgressSection) -> Unit
) {
    val summary = state.summary
    val side = Modifier.padding(horizontal = SideMargin)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ----- 1. Héros : anneau de rétention -----
        ProgressHero(
            retentionScore = retentionScore,
            masteredCount = masteredCount,
            onBack = onBack,
            onOpenNotions = { onOpen(ProgressSection.NOTIONS) }
        )

        // ----- 2. Aujourd'hui -----
        SectionHeader("Aujourd'hui", side)
        TodayCard(today, onReview, side.entrance(1))

        // ----- 3. Ma maîtrise (la rétention est dans le héros) -----
        SectionHeader("Ma maîtrise", side)
        TierCard(masteredCards, side.entrance(2))

        // ----- 4. Mes matières -----
        if (subjects.isNotEmpty()) {
            SectionHeader("Mes matières", side)
            SubjectsCard(subjects, side.entrance(3))
        }

        // ----- 5. Mon activité -----
        SectionHeader("Mon activité", side)
        if (state.neverPlayed) {
            EmptyState(side.entrance(4))
        } else {
            WeekCard(state.week, side.entrance(4))
            if (summary != null && summary.total > 0) {
                SuccessCard(summary, side.entrance(4))
            }
        }

        // ----- 6. Détails -----
        SectionHeader("Détails", side)
        if (readiness != null) {
            ProgressNavCard(
                icon = "target",
                tint = readinessColor(readiness.percent),
                container = KalynoBlueSoft,
                title = "Préparation examen",
                subtitle = "Ton score le jour J, matière par matière et chapitre par chapitre",
                count = readiness.percent,
                detail = "% prêt · objectif ${ci.kalyno.app.data.srs.ExamReadiness.TARGET_PERCENT} % · J-${readiness.daysLeft}",
                onClick = { onOpen(ProgressSection.EXAM) },
                modifier = side.entrance(5)
            )
        }
        ProgressNavCard(
            icon = "history",
            tint = KalynoBlue,
            container = KalynoBlueSoft,
            title = "Historique du Dojo",
            subtitle = "Chaque réponse, classée par matière et par leçon",
            count = summary?.total,
            detail = summary?.takeIf { it.total > 0 }?.let { "${it.successes} succès · ${it.failures} échecs" },
            onClick = { onOpen(ProgressSection.HISTORY) },
            modifier = side.entrance(6)
        )
        ProgressNavCard(
            icon = "trophy",
            tint = KalynoAmberDeep,
            container = KalynoAmberSoft,
            title = "Cartes maîtrisées",
            subtitle = "Validées par 3 répétitions réussies, par matière et par leçon",
            count = masteredCards.size,
            detail = null,
            onClick = { onOpen(ProgressSection.CARDS) },
            modifier = side.entrance(7)
        )
        ProgressNavCard(
            icon = "layers",
            tint = KalynoCorrectText,
            container = KalynoCorrectSoft,
            title = "Fiches réussies",
            subtitle = "Réussies au moins une fois, à retourner pour réviser",
            count = summary?.learnedCards,
            detail = null,
            onClick = { onOpen(ProgressSection.SHEETS) },
            modifier = side.entrance(8)
        )
        Spacer(Modifier.height(20.dp))
    }
}

/** Carte d'entrée vers un écran détaillé : icône, titre, explication, total qui monte et flèche. */
@Composable
private fun ProgressNavCard(
    icon: String,
    tint: Color,
    container: Color,
    title: String,
    subtitle: String,
    count: Int?,
    detail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptic()
    val shown = rememberCountUp(count ?: 0, durationMillis = 900)

    KalynoCard(
        modifier = modifier.fillMaxWidth(),
        onClick = {
            haptic()
            onClick()
        },
        shape = RoundedCornerShape(22.dp),
        contentPadding = 16.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(container),
                contentAlignment = Alignment.Center
            ) {
                KalynoSvgIcon(name = icon, size = 28.dp, tint = tint)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = KalynoText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = KalynoMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (detail != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail,
                        color = tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (count == null) "–" else shown.toString(),
                color = KalynoText,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(4.dp))
            KalynoSvgIcon(name = "chevron-right", size = 18.dp, tint = KalynoMuted)
        }
    }
}

// ===========================================================================
// HÉROS
// ===========================================================================

internal fun retentionVerdict(percent: Int?): String = when {
    percent == null -> "Pas encore calculée"
    percent >= 85 -> "Mémoire en béton"
    percent >= 70 -> "Très solide"
    percent >= 50 -> "Ça se construit"
    else -> "À consolider"
}
