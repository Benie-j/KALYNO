package ci.kalyno.app.ui.explorer

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Velocity
import androidx.core.view.WindowCompat
import ci.kalyno.app.data.auth.findActivity
import ci.kalyno.app.ui.main.LocalReaderChrome
import ci.kalyno.app.ui.theme.KalynoThemeState
import ci.kalyno.app.ui.theme.ReadingTheme
import kotlinx.coroutines.delay
import kotlin.math.abs
import ci.kalyno.app.ui.theme.KalynoCardBrush
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoIconEmptyState
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.icons.iconAssetFor
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.teach.TeachScreen
import ci.kalyno.app.ui.teach.toTeachLesson
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoTealDark
import ci.kalyno.app.ui.theme.KalynoText
import kotlinx.coroutines.launch
import ci.kalyno.app.ui.report.ReportFlagButton
import ci.kalyno.app.ui.report.ReportLayer
import ci.kalyno.app.ui.report.ReportTarget
import ci.kalyno.app.ui.report.rememberReportLayerState

/** Une cible de la barre de navigation rapide : un libellé et l'index de la page visée dans le lecteur. */
/** Délai sans commande avant que l'en-tête et les boutons s'effacent. */
private const val CHROME_IDLE_MS = 5_000L
private const val CHROME_ANIM_MS = 350
private const val BLOCKS_PER_PAGE = 1

private data class JumpTarget(val index: Int, val label: String)

/** Une page du lecteur : un bloc (précédé de l'en-tête de sa séance s'il ouvre une séance), le complément, ou le vide. */
private sealed interface LessonPage {
    val key: String

    data class Block(
        val block: LessonBlock,
        val header: SessionGroup?,
        /** Blocs suivants affichés sur la même page. */
        val more: List<LessonBlock> = emptyList()
    ) : LessonPage {
        val all: List<LessonBlock> get() = listOf(block) + more

        override val key: String get() = block.id
    }

    data object Complement : LessonPage {
        override val key: String get() = "complement"
    }

    data object Empty : LessonPage {
        override val key: String get() = "empty"
    }
}

/**
 * Écran de leçon dynamique, lu un bloc à la fois.
 *
 * Chaque capsule configurée par l'admin (introduction, texte, règle d'or, astuce, piège) occupe une page :
 * l'élève passe au bloc suivant avec le bouton « Suivant » ou en glissant le doigt, et revient en arrière de la
 * même façon. Un bloc plus haut que l'écran défile à l'intérieur de sa page. La barre de raccourcis
 * ([LessonJumpBar]) saute directement à une séance ou à un bloc titré.
 */
@Composable
fun LessonScreen(
    chapter: ExplorerChapter,
    /** Vrai une fois que l'élève a appuyé sur « Terminer » (état lu dans Room). */
    isCompleted: Boolean,
    onComplete: () -> Unit,
    onBack: () -> Unit,
    onStartQuestions: () -> Unit,
    /** Non nul : affiche UNE séance (ses blocs seuls) ; `isCompleted` / `onComplete` concernent alors cette séance. */
    sessionId: String? = null,
    questionCount: Int = chapter.questionCount,
    /** Appelé quand l'élève arrive au dernier bloc d'une leçon / séance déjà terminée : la relecture compte pour la série. */
    onReviewed: () -> Unit = {}
) {
    // Le quiz « Teste-toi » s'ouvre par-dessus tout l'écran : la leçon est entièrement cachée pendant qu'on répond.
    var quiz by remember { mutableStateOf<QuizRequest?>(null) }
    val quizScores = remember { mutableStateMapOf<String, Int>() }
    // « Explique à KALYNO » : conversation vocale par-dessus la leçon, proposée une fois la leçon terminée.
    var teaching by remember { mutableStateOf(false) }
    val teachContext = LocalContext.current
    val teachLesson = remember(chapter, sessionId) {
        chapter.toTeachLesson(sessionId, ci.kalyno.app.data.AppPrefs(teachContext).level)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LessonReader(
            chapter = chapter,
            isCompleted = isCompleted,
            onComplete = onComplete,
            onBack = onBack,
            onStartQuestions = onStartQuestions,
            sessionId = sessionId,
            questionCount = questionCount,
            onReviewed = onReviewed,
            quizScores = quizScores,
            onStartQuiz = { quiz = it },
            onTeach = if (teachLesson != null) ({ teaching = true }) else null,
            covered = quiz != null || (teaching && teachLesson != null)
        )
        if (teaching && teachLesson != null) {
            TeachScreen(lesson = teachLesson, onClose = { teaching = false })
        }
        quiz?.let { request ->
            LessonQuizScreen(
                request = request,
                onResult = { quizScores[request.key] = it },
                onClose = { quiz = null }
            )
        }
    }
}

/** Lecteur de leçon : les blocs, page par page, avec leur en-tête et leur navigation. */
@Composable
private fun LessonReader(
    chapter: ExplorerChapter,
    isCompleted: Boolean,
    onComplete: () -> Unit,
    onBack: () -> Unit,
    onStartQuestions: () -> Unit,
    sessionId: String?,
    questionCount: Int,
    onReviewed: () -> Unit,
    quizScores: Map<String, Int>,
    onStartQuiz: (QuizRequest) -> Unit,
    onTeach: (() -> Unit)? = null,
    /** Vrai quand le quiz ou « Explique à KALYNO » recouvre le lecteur. */
    covered: Boolean = false
) {
    val report = rememberReportLayerState()
    val scope = rememberCoroutineScope()
    // Séances chronologiques (Séance 1, 2…) puis leurs blocs ; les anciennes leçons restent une simple pile de blocs.
    val rows = remember(chapter, sessionId) { if (sessionId == null) buildLessonRows(chapter) else buildSessionRows(chapter, sessionId) }
    val hasComplement = sessionId == null && !chapter.complement.isNullOrBlank()
    val revealed = remember(chapter.id) { HashSet<String>() }

    // Une page par bloc ; l'en-tête d'une séance est affiché au-dessus de son premier bloc.
    val pages = remember(rows, hasComplement) {
        buildList<LessonPage> {
            var pendingHeader: SessionGroup? = null
            for (row in rows) {
                when (row) {
                    is LessonRow.Header -> pendingHeader = row.group
                    is LessonRow.Block -> {
                        // Jusqu'à 3 blocs par page ; une nouvelle séance ouvre toujours une page
                        val last = lastOrNull() as? LessonPage.Block
                        if (pendingHeader == null && last != null && last.all.size < BLOCKS_PER_PAGE) {
                            set(lastIndex, last.copy(more = last.more + row.block))
                        } else {
                            add(LessonPage.Block(row.block, pendingHeader))
                        }
                        pendingHeader = null
                    }
                }
            }
            if (hasComplement) add(LessonPage.Complement)
            if (isEmpty()) add(LessonPage.Empty)
        }
    }
    // Reprise : on rouvre la leçon au dernier bloc lu. Une leçon déjà terminée se relit depuis le début.
    val context = LocalContext.current
    val positionStore = remember { LessonPositionStore(context) }
    val lessonKey = remember(chapter.id, sessionId) { LessonPositionStore.keyFor(chapter.id, sessionId) }
    val startPage = remember {
        if (isCompleted) 0 else positionStore.lastPageKey(lessonKey)?.let { saved -> pages.indexOfFirst { it.key == saved } }?.coerceAtLeast(0) ?: 0
    }
    // Réglages de lecture de l'élève : ils s'appliquent au contenu de la leçon (pas aux commandes).
    val readingPrefs = remember { LessonReadingPrefs(context) }
    var textScale by remember { mutableStateOf(readingPrefs.scale) }
    var lineSpacing by remember { mutableStateOf(readingPrefs.lineSpacing) }
    var readingTheme by remember { mutableStateOf(readingPrefs.theme ?: ReadingTheme.LIGHT) }
    val baseDensity = LocalDensity.current
    val lessonDensity = remember(baseDensity, textScale) { Density(baseDensity.density, baseDensity.fontScale * textScale) }
    // Questions qui portent sur toute la leçon (rattachées à l'introduction) : proposées à la fin, une fois le cours lu.
    val reviewCards = remember(pages) {
        pages.filterIsInstance<LessonPage.Block>().flatMap { page -> page.all.flatMap { it.reviewCards } }.take(REVIEW_MAX_QUESTIONS)
    }
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { pages.size })
    val completedNow by rememberUpdatedState(isCompleted)
    LaunchedEffect(pagerState, pages, lessonKey) {
        snapshotFlow { pagerState.currentPage }.collect { index ->
            if (!completedNow) pages.getOrNull(index)?.let { positionStore.save(lessonKey, it.key) }
        }
    }
    LaunchedEffect(isCompleted, lessonKey) { if (isCompleted) positionStore.clear(lessonKey) }

    // Raccourcis : une puce par séance, ou (sans séance) une puce par bloc titré ; la page 0 est « Début ».
    val jumpTargets = remember(pages) {
        val hasSessions = sessionId == null && pages.any { it is LessonPage.Block && it.header != null }
        buildList {
            add(JumpTarget(0, "Début"))
            pages.forEachIndexed { i, page ->
                if (i == 0 || page !is LessonPage.Block) return@forEachIndexed
                if (hasSessions) {
                    page.header?.let { add(JumpTarget(i, "Séance ${it.number}")) }
                } else {
                    val label = page.block.title?.trim()
                    if (!label.isNullOrEmpty()) add(JumpTarget(i, label))
                }
            }
        }
    }

    // Progression de lecture (fine barre sous l'en-tête) : page courante sur nombre de pages.
    val readProgress by animateFloatAsState(
        targetValue = (pagerState.currentPage + 1f) / pages.size.coerceAtLeast(1),
        label = "lessonProgress"
    )

    // Puce active : la dernière cible dont la page est déjà atteinte ou dépassée.
    val activeTargetIndex by remember(jumpTargets) {
        derivedStateOf {
            val current = pagerState.currentPage
            jumpTargets.indexOfLast { it.index <= current }.coerceAtLeast(0)
        }
    }

    // ----- Lecture immersive -----
    var chromeVisible by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    // Change à chaque commande utilisée : le délai avant masquage repart de zéro
    var interaction by remember { mutableIntStateOf(0) }
    val hideChrome = {
        chromeVisible = false
        settingsOpen = false
    }
    // Avec un lecteur d'écran, les commandes ne disparaissent jamais toutes seules
    val screenReader = remember {
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true
    }
    LaunchedEffect(chromeVisible, settingsOpen, interaction, pagerState.currentPage, covered) {
        if (chromeVisible && !settingsOpen && !covered && !screenReader) {
            delay(CHROME_IDLE_MS)
            chromeVisible = false
        }
    }
    // Un geste de lecture (défiler vers la suite, changer de page au doigt) efface les commandes
    val threshold = with(baseDensity) { 24.dp.toPx() }
    val hideOnReading = remember(threshold, screenReader) {
        object : NestedScrollConnection {
            var forward = 0f
            var sideways = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && !screenReader) {
                    forward = (forward - available.y).coerceAtLeast(0f)
                    sideways += available.x
                    if (forward > threshold || abs(sideways) > threshold) {
                        hideChrome()
                        forward = 0f
                        sideways = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                forward = 0f
                sideways = 0f
                return Velocity.Zero
            }
        }
    }

    // Barre inférieure de l'application : disponible avec les commandes
    val readerChrome = LocalReaderChrome.current
    val readerToken = remember { Any() }
    SideEffect { readerChrome.update(readerToken, hideBottomBar = !chromeVisible && !covered) }
    DisposableEffect(readerToken) { onDispose { readerChrome.release(readerToken) } }

    // Thème de lecture : appliqué tant que le lecteur est affiché
    SideEffect { KalynoThemeState.applyReading(readerToken, readingTheme) }
    DisposableEffect(readerToken) { onDispose { KalynoThemeState.releaseReading(readerToken) } }
    ReadingSystemBars()

    var headerHeight by remember { mutableIntStateOf(0) }
    var footerHeight by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .statusBarsPadding()
            .clipToBounds()
    ) {
        // ----- Un bloc par page -----
        CompositionLocalProvider(
            LocalDensity provides lessonDensity,
            LocalLessonLineSpacing provides lineSpacing.factor
        ) {
            HorizontalPager(
                state = pagerState,
                key = { index -> pages[index].key },
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(hideOnReading)
                    // Toucher une zone neutre : les boutons, figures et questions consomment leur propre appui
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (settingsOpen) settingsOpen = false else chromeVisible = !chromeVisible
                        }
                    }
            ) { index ->
                val page = pages[index]
                val isLast = index == pages.lastIndex
                val scroll = rememberScrollState()
                // La place réservée à l'en-tête ne change qu'en haut de page : le texte lu ne saute jamais.
                var roomForHeader by remember { mutableStateOf(chromeVisible) }
                val atTop by remember { derivedStateOf { scroll.value == 0 } }
                LaunchedEffect(atTop, chromeVisible) { if (atTop) roomForHeader = chromeVisible }
                val room by animateFloatAsState(if (roomForHeader) 1f else 0f, label = "headerRoom")
                val headerDp = with(baseDensity) { headerHeight.toDp() }
                val footerDp = with(baseDensity) { footerHeight.toDp() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .navigationBarsPadding()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 16.dp + (headerDp - 8.dp).coerceAtLeast(0.dp) * room,
                            bottom = 24.dp + footerDp
                        )
                ) {
                    if (index == 0) {
                        LessonHero(chapter)
                        Spacer(Modifier.height(20.dp))
                    }
                    when (page) {
                        is LessonPage.Block -> {
                            page.header?.let { SessionHeader(it, modifier = Modifier.padding(bottom = 10.dp)) }
                            page.all.forEachIndexed { i, block ->
                            if (i > 0) Spacer(Modifier.height(16.dp))
                            RevealOnAppear(id = block.id, index = i, revealed = revealed, bottomSpace = 0.dp) {
                                LessonBlockView(block)
                            }
                            if (block.checkCards.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                                val request = QuizRequest(block.checkCards.first().id, "TESTE-TOI", block.checkCards)
                                MiniCheckCard(
                                    cards = request.cards,
                                    lastScore = quizScores[request.key],
                                    onStart = { onStartQuiz(request) }
                                )
                            }
                            }
                        }
                        LessonPage.Complement -> RevealOnAppear(id = page.key, index = 0, revealed = revealed, bottomSpace = 0.dp) {
                            LessonComplementCard(complement = chapter.complement.orEmpty())
                        }
                        LessonPage.Empty -> RevealOnAppear(id = page.key, index = 0, revealed = revealed, bottomSpace = 0.dp) {
                            KalynoIconEmptyState(
                                icon = "pen-line",
                                title = "Leçon en préparation",
                                text = "Le contenu de cette leçon apparaîtra ici dès sa publication."
                            )
                        }
                    }

                    // Validation explicite après le dernier bloc : tant que l'élève n'appuie pas, la leçon reste non terminée
                    if (isLast && page !is LessonPage.Empty) {
                        if (reviewCards.isNotEmpty()) {
                            Spacer(Modifier.height(24.dp))
                            val request = QuizRequest(reviewCards.first().id, "TESTE-TOI · RÉVISION", reviewCards)
                            MiniCheckCard(
                                cards = request.cards,
                                title = request.title,
                                scope = "pour réviser toute la leçon",
                                lastScore = quizScores[request.key],
                                onStart = { onStartQuiz(request) }
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        LessonFinishBar(
                            isCompleted = isCompleted,
                            onComplete = onComplete,
                            onReviewed = onReviewed,
                            unitLabel = if (sessionId == null) "leçon" else "séance"
                        )
                        // Une fois la leçon terminée : l'élève peut l'expliquer à voix haute à KALYNO
                        if (isCompleted && onTeach != null) {
                            Spacer(Modifier.height(16.dp))
                            KalynoPrimaryButton(
                                label = "EXPLIQUER CETTE ${if (sessionId == null) "LEÇON" else "SÉANCE"} À KALYNO",
                                onClick = onTeach,
                                container = KalynoBlueSoft,
                                content = KalynoBlue
                            )
                        }
                        // Les questions ne se débloquent qu'une fois la leçon terminée
                        if (questionCount > 0 && isCompleted) {
                            Spacer(Modifier.height(16.dp))
                            KalynoPrimaryButton(
                                label = "DÉMARRER LES $questionCount QUESTIONS",
                                onClick = onStartQuestions
                            )
                        }
                    }
                }
            }
        }

        // Progression de lecture : reste visible quand les commandes sont masquées
        if (!chromeVisible) ReadProgressLine(readProgress, Modifier.align(Alignment.TopCenter))

        AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(CHROME_ANIM_MS)) + slideInVertically(tween(CHROME_ANIM_MS)) { -it },
            exit = fadeOut(tween(CHROME_ANIM_MS)) + slideOutVertically(tween(CHROME_ANIM_MS)) { -it }
        ) {
            Column(Modifier.fillMaxWidth().background(KalynoBackground).pointerInput(Unit) { detectTapGestures { } }) {
                Column(Modifier.onSizeChanged { headerHeight = it.height }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExplorerBackButton(onClick = onBack)
                        Spacer(Modifier.width(12.dp))
                        KalynoSvgIcon(name = iconAssetFor(chapter.subjectIconKey), size = 18.dp, tint = KalynoBlue)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            // Le grand bandeau n'est que sur la première page : ensuite, le titre de la leçon en petit le remplace.
                            text = if (pagerState.currentPage == 0) chapter.subjectName else chapter.title,
                            color = KalynoBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextSizeButton(
                            scale = textScale,
                            onClick = { settingsOpen = !settingsOpen }
                        )
                        Spacer(Modifier.width(8.dp))
                        ReportFlagButton(
                            onClick = {
                                report.open(
                                    ReportTarget.lesson(
                                        lessonId = chapter.id,
                                        lessonTitle = chapter.title,
                                        subjectName = chapter.subjectName
                                    )
                                )
                            }
                        )
                    }
                    ReadProgressLine(readProgress)

                    if (jumpTargets.size > 1) {
                        LessonJumpBar(
                            targets = jumpTargets,
                            activeIndex = activeTargetIndex,
                            onSelect = { targetIndex ->
                                interaction++
                                scope.launch { pagerState.animateScrollToPage(targetIndex) }
                            }
                        )
                    }
                }
                if (settingsOpen) {
                    ReadingSettingsPanel(
                        scale = textScale,
                        spacing = lineSpacing,
                        theme = readingTheme ?: if (KalynoThemeState.isDark) ReadingTheme.DARK else ReadingTheme.LIGHT,
                        onScale = {
                            textScale = it
                            readingPrefs.scale = it
                        },
                        onSpacing = {
                            lineSpacing = it
                            readingPrefs.lineSpacing = it
                        },
                        onTheme = {
                            readingTheme = it
                            readingPrefs.theme = it
                        }
                    )
                }
            }
        }

        if (pages.size > 1) {
            AnimatedVisibility(
                visible = chromeVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(CHROME_ANIM_MS)) + slideInVertically(tween(CHROME_ANIM_MS)) { it },
                exit = fadeOut(tween(CHROME_ANIM_MS)) + slideOutVertically(tween(CHROME_ANIM_MS)) { it }
            ) {
                Box(Modifier.onSizeChanged { footerHeight = it.height }) {
                    LessonPagerBar(
                        current = pagerState.currentPage,
                        total = pages.size,
                        onPrevious = {
                            interaction++
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        onNext = {
                            interaction++
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    )
                }
            }
        }
        ReportLayer(report)
    }
}

/** Fine barre de progression de lecture. */
@Composable
private fun ReadProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(3.dp).background(KalynoBlueSoft)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(KalynoBlue))
    }
}

/** Réglages de lecture : taille du texte, interligne et thème. */
@Composable
private fun ReadingSettingsPanel(
    scale: Float,
    spacing: LessonLineSpacing,
    theme: ReadingTheme,
    onScale: (Float) -> Unit,
    onSpacing: (LessonLineSpacing) -> Unit,
    onTheme: (ReadingTheme) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KalynoSurface)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingRow("Texte", LessonTextSize.SCALES, scale, { LessonTextSize.label(it) }, onScale)
        SettingRow("Interligne", LessonLineSpacing.entries, spacing, { it.label }, onSpacing)
        SettingRow("Thème", ReadingTheme.entries, theme, { it.label }, onTheme)
    }
}

@Composable
private fun <T> SettingRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, color = KalynoMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val active = option == selected
                val shape = RoundedCornerShape(50)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (active) KalynoBlue else KalynoBackground)
                        .border(1.dp, if (active) KalynoBlue else KalynoOutline, shape)
                        .selectable(selected = active, role = Role.RadioButton) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(option)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = label(option),
                        color = if (active) Color.White else KalynoText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Icônes des barres système lisibles sur le thème de lecture ; l'état d'origine est rétabli à la sortie. */
@Suppress("DEPRECATION")
@Composable
private fun ReadingSystemBars() {
    val view = LocalView.current
    val window = view.context.findActivity()?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNavigation = controller.isAppearanceLightNavigationBars
        val statusColor = window.statusBarColor
        val navigationColor = window.navigationBarColor
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNavigation
            window.statusBarColor = statusColor
            window.navigationBarColor = navigationColor
        }
    }
    val dark = KalynoThemeState.isDark
    val background = KalynoBackground.toArgb()
    SideEffect {
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        // Ignoré à partir d'Android 15 (contenu bord à bord), utile avant
        window.statusBarColor = background
        window.navigationBarColor = background
    }
}

/** Bouton « Aa » de l'en-tête : change la taille du texte de la leçon (Petit, Normal, Grand, Très grand). */
@Composable
private fun TextSizeButton(scale: Float, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val label = LessonTextSize.label(scale)
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .semantics { contentDescription = "Taille du texte : $label" }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = "Aa", color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        if (scale != LessonTextSize.DEFAULT) {
            Spacer(Modifier.width(6.dp))
            Text(text = label, color = KalynoBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Barre du bas : « Précédent », position « 3 / 8 » et « Suivant » (masqué au dernier bloc, où l'on termine la leçon). */
@Composable
private fun LessonPagerBar(current: Int, total: Int, onPrevious: () -> Unit, onNext: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val hasPrevious = current > 0
    val hasNext = current < total - 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(KalynoBackground)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PagerButton(
            label = "← Précédent",
            enabled = hasPrevious,
            filled = false,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onPrevious()
            }
        )
        Text(
            text = "${current + 1} / $total",
            color = KalynoMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        PagerButton(
            label = "Suivant →",
            enabled = hasNext,
            filled = true,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onNext()
            }
        )
    }
}

@Composable
private fun PagerButton(label: String, enabled: Boolean, filled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clip(shape)
            .background(if (filled) KalynoBlue else KalynoSurface)
            .run { if (!filled) border(1.dp, KalynoOutline, shape) else this }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) Color.White else KalynoText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Fin de leçon : bouton « Terminer » tant que la leçon n'est pas validée, puis confirmation.
 * La validation est volontaire (aucune détection de scroll) et irréversible côté élève.
 */
@Composable
private fun LessonFinishBar(isCompleted: Boolean, onComplete: () -> Unit, onReviewed: () -> Unit = {}, unitLabel: String = "leçon") {
    val isSession = unitLabel == "séance"
    if (isCompleted) {
        // Composé seulement quand l'élève atteint le dernier bloc du cours : relecture faite
        LaunchedEffect(Unit) { onReviewed() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(KalynoCorrectSoft)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KalynoSvgIcon(name = "check-circle", size = 20.dp, tint = KalynoCorrectText)
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isSession) "Séance terminée · ses exercices sont débloqués dans le Dojo" else "Leçon terminée · ses exercices sont débloqués dans le Dojo",
                color = KalynoCorrectText,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KalynoPrimaryButton(label = "TERMINER · J'AI LU CETTE ${unitLabel.uppercase()}", onClick = onComplete)
            Text(
                text = if (isSession) "Appuie quand tu as fini de lire pour débloquer les exercices de cette séance dans le Dojo." else "Appuie quand tu as fini de lire pour débloquer les exercices dans le Dojo.",
                color = KalynoMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * Barre de navigation rapide horizontale : une puce par section titrée de la leçon.
 * Un clic affiche la page du bloc visé et donne un micro-retour haptique.
 */
@Composable
private fun LessonJumpBar(
    targets: List<JumpTarget>,
    activeIndex: Int,
    onSelect: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(KalynoBackground)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(targets, key = { i, _ -> i }) { i, target ->
            val active = i == activeIndex
            val shape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (active) KalynoBlue else KalynoSurface)
                    .run { if (!active) border(1.dp, KalynoOutline, shape) else this }
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(target.index)
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = target.label,
                    color = if (active) Color.White else KalynoText,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/** Bloc Titre / Introduction : bannière dégradée Deep Teal, très inspirante. */
@Composable
private fun LessonHero(chapter: ExplorerChapter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(KalynoBlue, KalynoTealDark)))
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            KalynoSvgIcon(name = iconAssetFor(chapter.subjectIconKey), size = 36.dp, tint = Color.White)
        }
        Text(
            text = chapter.subjectName,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )
        Text(
            text = chapter.title,
            color = Color.White,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.ExtraBold
        )
        val meta = buildList {
            if (chapter.minutes > 0) add("clock" to "${chapter.minutes} min")
            if (chapter.sessions.isNotEmpty()) add("layers" to "${chapter.sessions.size} séances")
            else if (chapter.capsules.isNotEmpty()) add("book-open" to "${chapter.capsules.size} blocs")
            if (chapter.questionCount > 0) add("target" to "${chapter.questionCount} questions")
        }
        if (meta.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                meta.forEach { (icon, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KalynoSvgIcon(name = icon, size = 14.dp, tint = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
