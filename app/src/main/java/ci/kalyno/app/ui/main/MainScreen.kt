package ci.kalyno.app.ui.main

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import ci.kalyno.app.ui.components.kalynoPageTransition
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.AppPrefs
import ci.kalyno.app.data.Levels
import ci.kalyno.app.ui.onboarding.AppTour
import ci.kalyno.app.ui.onboarding.LocalTourTargets
import ci.kalyno.app.ui.onboarding.TourTargets
import androidx.compose.ui.semantics.clearAndSetSemantics
import ci.kalyno.app.data.StreakStore
import ci.kalyno.app.data.notifications.NotificationTarget
import ci.kalyno.app.data.notifications.StudyReminders
import ci.kalyno.app.ui.theme.*
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import androidx.lifecycle.viewmodel.compose.viewModel
import ci.kalyno.app.ui.dojo.DojoScreen
import ci.kalyno.app.ui.exercises.GeneratedExercisesScreen
import ci.kalyno.app.ui.faq.FaqScreen
import ci.kalyno.app.ui.explorer.ExplorerDeepLink
import ci.kalyno.app.ui.explorer.ExplorerScreen
import ci.kalyno.app.ui.profile.ProfileLinks
import ci.kalyno.app.ui.profile.ProfileScreen
import ci.kalyno.app.ui.profile.appVersionLabel
import ci.kalyno.app.ui.profile.emailSupportOrSoon
import ci.kalyno.app.ui.profile.openLinkOrSoon
import ci.kalyno.app.ui.dojo.DojoSessionScreen
import ci.kalyno.app.ui.progress.ProgressHistoryScreen
import ci.kalyno.app.ui.report.ReportSheetHost
import ci.kalyno.app.ui.report.ReportSnackbarHost
import ci.kalyno.app.ui.report.ReportTarget
import ci.kalyno.app.ui.report.rememberReportLayerState
import ci.kalyno.app.data.reports.ReportRepository
import ci.kalyno.app.ui.report.MyReportsScreen

private data class TabItem(val icon: String, val label: String)

private val TABS = listOf(
    TabItem("home", "Accueil"),
    TabItem("brain", "Dojo"),
    TabItem("exercise-spark", "Exercices"),
    TabItem("book-open", "Cours"),
    TabItem("user-round", "Profil")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    levelId: String,
    nickname: String,
    onChangeLevel: () -> Unit,
    onLoginClick: () -> Unit,
    signedIn: Boolean = false,
    accountLabel: String? = null,
    onNicknameChange: (String) -> Unit = {},
    onLogoutClick: () -> Unit = {},
    tourPending: Boolean = false,
    onTourChange: (Boolean) -> Unit = {}
) {
    val viewModel: DashboardViewModel = viewModel(key = "dashboard-$levelId")
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(levelId, nickname) { viewModel.load(levelId, nickname) }

    var tab by rememberSaveable { mutableStateOf(0) }

    // Actualisation automatique : à chaque retour dans l'appli, puis chaque minute tant qu'elle est affichée
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, levelId) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.reload()
                AppRefresh.request()
                delay(60_000)
            }
        }
    }
    // Actualisation manuelle : balayage vers le bas
    var pulling by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
    val onPull: () -> Unit = {
        pulling = true
        refreshScope.launch {
            AppRefresh.request()
            val job = viewModel.reload()
            delay(600)
            job?.join()
            pulling = false
        }
    }
    // Historique des onglets visités : le retour système revient à l'onglet précédent, puis à celui d'avant.
    // Règles : chaque onglet n'apparaît qu'une fois (pas de boucle A -> B -> A -> B), et l'Accueil est la racine :
    // y revenir vide l'historique, donc un retour depuis l'Accueil quitte l'app.
    val tabHistory = rememberSaveable(
        saver = listSaver<SnapshotStateList<Int>, Int>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf<Int>() }
    val selectTab: (Int) -> Unit = { target ->
        if (target != tab) {
            if (target == 0) {
                tabHistory.clear()
            } else {
                tabHistory.removeAll { it == target || it == tab }
                tabHistory.add(tab)
            }
            tab = target
        }
    }
    // Retour sur l'Accueil : « Reprendre l'aventure » reflète la dernière leçon réellement consultée
    LaunchedEffect(tab) { if (tab == 0) viewModel.refreshLastLesson() }
    var progressOpen by rememberSaveable { mutableStateOf(false) }
    var myReportsOpen by rememberSaveable { mutableStateOf(false) }
    var faqOpen by rememberSaveable { mutableStateOf(false) }
    val appContext = LocalContext.current
    val reportRepository = remember { ReportRepository.get(appContext) }
    val unreadReplies by reportRepository.observeUnreadReplies().collectAsStateWithLifecycle(initialValue = 0)
    // Réponses de l'équipe aux signalements : lues à l'ouverture (silencieux hors ligne ou sans compte)
    LaunchedEffect(signedIn) { if (signedIn) runCatching { reportRepository.refreshFromServer() } }
    val reportLayer = rememberReportLayerState()
    // Le lecteur de leçon demande à masquer la barre inférieure pendant la lecture
    val readerChrome = remember { ReaderChrome() }

    // Contact et signalement : mêmes actions depuis le Profil et depuis le Centre d'aide
    val levelLabel = Levels.label(levelId)
    val version = appContext.appVersionLabel()
    val contactSupport: () -> Unit = {
        appContext.emailSupportOrSoon(
            subject = "[KALYNO] Question",
            body = "\n\n---\nClasse : $levelLabel\n$version"
        )
    }
    val reportIssue: () -> Unit = {
        reportLayer.open(ReportTarget.settings(levelLabel = levelLabel, versionLabel = version))
    }

    // Tap sur une notification : on ouvre directement la partie concernée (Dojo, une leçon, ou l'Explorer)
    val notificationTarget by StudyReminders.pendingTarget
    LaunchedEffect(notificationTarget) {
        val target = notificationTarget ?: return@LaunchedEffect
        // Les écrans posés par-dessus les onglets laissent la place à la destination
        progressOpen = false
        faqOpen = false
        myReportsOpen = false
        when (target.kind) {
            NotificationTarget.Kind.DOJO -> selectTab(1)
            NotificationTarget.Kind.LESSON -> {
                ExplorerDeepLink.openLessonId.value = target.lessonId
                selectTab(3)
            }
            NotificationTarget.Kind.EXPLORER -> selectTab(3)
        }
        StudyReminders.pendingTarget.value = null
    }
    val session = state.session

    val screenKey = when {
        session != null -> "session"
        myReportsOpen -> "reports"
        faqOpen -> "faq"
        progressOpen -> "progress"
        else -> "tabs"
    }

    // La séance voyage avec la clé : l'écran sortant reste affiché pendant la transition
    AnimatedContent(
        targetState = screenKey to state.session,
        contentKey = { it.first },
        transitionSpec = { kalynoPageTransition(if (targetState.first == "tabs") -1 else 1) },
        label = "mainScreen"
    ) { (screen, session) ->
        if (session != null) {
            BackHandler { viewModel.closeSession(false) }
            DojoSessionScreen(
                session = session,
                levelId = levelId,
                onClose = { completed -> viewModel.closeSession(completed) },
                onOpenLesson = { lessonId ->
                    // Ouvre l'Explorer directement sur la leçon qui pose problème
                    ExplorerDeepLink.openLessonId.value = lessonId
                    viewModel.closeSession(false)
                    selectTab(3)
                }
            )
        } else if (screen == "reports") {
            BackHandler { myReportsOpen = false }
            MyReportsScreen(onBack = { myReportsOpen = false })
        } else if (screen == "faq") {
            BackHandler { faqOpen = false }
            Box(Modifier.fillMaxSize()) {
                FaqScreen(
                    onBack = { faqOpen = false },
                    onContactSupport = contactSupport,
                    onReportIssue = reportIssue
                )
                ReportSheetHost(reportLayer)
                ReportSnackbarHost(reportLayer, Modifier.align(Alignment.BottomCenter))
            }
        } else if (screen == "progress") {
            BackHandler { progressOpen = false }
            ProgressHistoryScreen(
                levelId = levelId,
                retentionScore = state.retentionScore,
                onBack = { progressOpen = false },
                masteredCount = state.masteredCount,
                masteredCards = state.masteredCards,
                masteredNotions = state.masteredNotions,
                readiness = state.readiness,
                examLabel = state.examLabel
            )
        } else {
            BackHandler(enabled = tab != 0) {
                tab = if (tabHistory.isNotEmpty()) tabHistory.removeAt(tabHistory.lastIndex) else 0
                if (tab == 0) tabHistory.clear()
            }

            val showTour = tourPending
            val tourTargets = remember { TourTargets() }
            CompositionLocalProvider(LocalTourTargets provides tourTargets) {
            Box(Modifier.fillMaxSize()) {
            Scaffold(
                // Pendant la visite, l'Accueil derrière est ignoré par les lecteurs d'écran
                modifier = if (showTour) Modifier.clearAndSetSemantics {} else Modifier,
                containerColor = KalynoBackground,
                snackbarHost = { ReportSnackbarHost(reportLayer) },
                bottomBar = {
                    // Barre masquée : on réserve quand même la zone système du bas
                    Box(contentAlignment = Alignment.BottomCenter) {
                        Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
                        AnimatedVisibility(
                            visible = !readerChrome.hidesBottomBar,
                            enter = slideInVertically { it } + expandVertically() + fadeIn(),
                            exit = slideOutVertically { it } + shrinkVertically() + fadeOut()
                        ) {
                            KalynoBottomBar(
                                items = TABS.mapIndexed { index, tabItem ->
                                    // Badge du Dojo : cartes à réviser + nouvelles cartes
                                    BottomBarItem(tabItem.icon, tabItem.label, badge = if (index == 1) state.dojoCardsAvailable else 0)
                                },
                                selected = tab,
                                onSelect = selectTab
                            )
                        }
                    }
                }
            ) { padding ->
                ReportSheetHost(reportLayer)
                PullToRefreshBox(
                    isRefreshing = pulling,
                    onRefresh = onPull,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        // Lecteur ouvert : les zones système sont déjà réservées ci-dessus, pas deux fois
                        .then(if (readerChrome.readerOpen) Modifier.consumeWindowInsets(padding) else Modifier)
                ) {
                    CompositionLocalProvider(LocalReaderChrome provides readerChrome) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { tabTransition(initialState, targetState) },
                        label = "tabContent"
                    ) { current ->
                    when (current) {
                        0 -> AccueilScreen(
                            state = state,
                            onStartMission = viewModel::startMission,
                            onReviewUrgent = viewModel::startUrgentReview,
                            onRetry = viewModel::retry,
                            onResumeLastLesson = { lesson ->
                                // Ouvre l'onglet Explorer directement sur la leçon à reprendre
                                ExplorerDeepLink.openLessonId.value = lesson.lessonId
                                selectTab(3)
                            },
                            nickname = nickname,
                            onOpenExplorer = { selectTab(3) },
                            onShuffleQuote = viewModel::shuffleQuote,
                            onToggleFavoriteQuote = viewModel::toggleFavorite,
                            onSessionMinutes = viewModel::setSessionMinutes,
                            onOpenProgress = { progressOpen = true },
                            onShieldEventSeen = viewModel::consumeShieldEvent
                        )
                        1 -> DojoScreen(
                            levelId = levelId,
                            state = state,
                            onStartMission = viewModel::startMission,
                            onReviewUrgent = viewModel::startUrgentReview,
                            onRetry = viewModel::retry,
                            onSessionMinutes = viewModel::setSessionMinutes
                        )
                        // Clé = classe : l'écran repart de zéro quand la classe change (aucun état d'une autre classe)
                        2 -> key(levelId) { ci.kalyno.app.ui.concours.ExercisesTab(levelId) }
                        3 -> ExplorerScreen(
                            levelId = levelId,
                            onStartChapter = viewModel::startCustomSession
                        )
                        else -> {
                            val context = LocalContext.current
                            ProfileScreen(
                                levelId = levelId,
                                nickname = nickname,
                                streak = state.streak,
                                streakGoals = state.streakGoals,
                                userEmail = if (signedIn) (accountLabel ?: "Compte connecté") else null,
                                onNicknameChange = onNicknameChange,
                                onChangeLevel = onChangeLevel,
                                onLoginClick = onLoginClick,
                                onLogoutClick = onLogoutClick,
                                onOpenHelp = { context.openLinkOrSoon(ProfileLinks.HELP_URL) },
                                onContactSupport = contactSupport,
                                onReportIssue = reportIssue,
                                onOpenMyReports = { myReportsOpen = true },
                                unreadReplies = unreadReplies,
                                onOpenTerms = { context.openLinkOrSoon(ProfileLinks.TERMS_URL) },
                                onOpenPrivacy = { context.openLinkOrSoon(ProfileLinks.PRIVACY_URL) },
                                retentionScore = state.retentionScore,
                                masteredCount = state.masteredCount,
                                onOpenProgress = { progressOpen = true },
                                onReplayTour = {
                                    onTourChange(true)
                                    selectTab(0)
                                }
                            )
                        }
                    }
                    }
                    }
                }
            }
            if (showTour) {
                val context = LocalContext.current
                val prefs = remember { AppPrefs(context) }
                AppTour(
                    targets = tourTargets,
                    initialPage = prefs.tourPage,
                    onPageChange = { prefs.tourPage = it },
                    onShowTab = selectTab,
                    onFinish = {
                        selectTab(0)
                        onTourChange(false)
                    }
                )
            }
            }
            }
        }
    }
}

/** Transition entre onglets, dans le sens de la navigation. */
private fun tabTransition(from: Int, to: Int): ContentTransform =
    kalynoPageTransition(if (to > from) 1 else -1)
