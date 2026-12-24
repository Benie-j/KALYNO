package ci.kalyno.app.ui.dojo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import ci.kalyno.app.data.ai.toDetailText
import ci.kalyno.app.ui.ai.AiHelpButton
import ci.kalyno.app.ui.ai.GradingStatus
import ci.kalyno.app.data.StreakStore
import ci.kalyno.app.data.dashboard.ReviewSession
import ci.kalyno.app.data.dojo.CellResult
import ci.kalyno.app.data.dojo.ExerciseKind
import ci.kalyno.app.data.dojo.TableAttempt
import ci.kalyno.app.data.dojo.TableGrade
import ci.kalyno.app.data.dojo.TableOutcome
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.MathText
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.CelebrationChip
import ci.kalyno.app.ui.components.KalynoCelebration
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.StreakBadge
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.components.shineSweep
import ci.kalyno.app.ui.quiz.FeedbackTone
import ci.kalyno.app.data.dojo.FeynmanParser
import ci.kalyno.app.ui.quiz.KalynoChoiceCard
import ci.kalyno.app.ui.quiz.KalynoQuestionCard
import ci.kalyno.app.ui.quiz.QuizColors
import ci.kalyno.app.ui.quiz.QuizFeedbackPanel
import ci.kalyno.app.ui.quiz.QuizStickyFooter
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoYellow
import ci.kalyno.app.data.dojo.StruggleHelp
import ci.kalyno.app.ui.components.OfflineBanner
import ci.kalyno.app.ui.components.rememberIsOnline
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerBorder
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoText
import kotlinx.coroutines.launch
import ci.kalyno.app.ui.report.ReportFlagButton
import ci.kalyno.app.ui.report.ReportLayer
import ci.kalyno.app.ui.report.ReportTarget
import ci.kalyno.app.ui.report.rememberReportLayerState

// ===========================================================================
// SESSION DU DOJO : exercices objectifs (QCM / saisie libre), correction après validation,
// note FSRS calculée automatiquement. Remplace l'ancienne auto-évaluation.
// ===========================================================================

@Composable
fun DojoSessionScreen(
    session: ReviewSession,
    levelId: String?,
    onClose: (completed: Boolean) -> Unit,
    onOpenLesson: (lessonId: String) -> Unit = {}
) {
    val vm: DojoViewModel = viewModel(key = "dojo-${session.id}")
    remember(session.id) { vm.start(session, levelId) }

    val state by vm.state.collectAsStateWithLifecycle()
    val haptic = rememberHaptic()
    val context = LocalContext.current
    val dayStreak = remember { StreakStore(context.applicationContext).current() }
    val streakAfter = remember { StreakStore(context.applicationContext).projectedAfterCompletion() }
    val scope = rememberCoroutineScope()
    var calculatorOpen by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val report = rememberReportLayerState()

    // On attend l'écriture des notes dans Room avant de rendre la main au tableau de bord
    fun close(completed: Boolean) {
        if (closing) return
        closing = true
        scope.launch {
            vm.flush()
            onClose(completed)
        }
    }

    BackHandler { close(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .safeDrawingPadding()
    ) {
        if (!state.finished) {
            TopBar(
                done = state.index + if (state.result != null) 1 else 0,
                index = state.index,
                total = state.total,
                dayStreak = dayStreak,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                calculatorSuggested = state.exercise?.calculatorSuggested == true,
                onReport = {
                    state.exercise?.let { ex ->
                        report.open(
                            ReportTarget.dojoExercise(
                                cardId = ex.item.cardId,
                                subjectName = ex.item.subjectName,
                                lessonTitle = ex.lessonTitle ?: ex.item.chapterTitle,
                                question = ex.displayQuestion
                            )
                        )
                    }
                },
                onClose = {
                    haptic()
                    close(false)
                },
                onCalculator = {
                    haptic()
                    vm.markCalculatorUsed()
                    calculatorOpen = true
                }
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val exercise = state.exercise
            if (state.finished && state.lockedOut) {
                LockedPane(onClose = { close(false) })
            } else if (state.finished) {
                FinishedPane(
                    total = state.total,
                    correct = state.correctCount,
                    streakBefore = dayStreak,
                    streakAfter = streakAfter,
                    onDone = { close(true) }
                )
            } else if (exercise != null) {
                key(state.index, exercise.item.cardId) {
                    ExercisePane(state = state, exercise = exercise, vm = vm, onOpenLesson = onOpenLesson)
                }
            }
            ReportLayer(report)
        }
    }

    if (calculatorOpen) {
        ScientificCalculatorDialog(
            model = vm.calculator,
            canUseResult = state.exercise?.kind == ExerciseKind.FREE_TEXT && state.result == null,
            onUseResult = {
                vm.onTyped(it)
                calculatorOpen = false
            },
            onDismiss = { calculatorOpen = false }
        )
    }
}

// ---------------------------------------------------------------------------
// Barre du haut : fermer, progression, compteur, calculatrice, flamme
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(
    done: Int,
    index: Int,
    total: Int,
    dayStreak: Int,
    modifier: Modifier = Modifier,
    calculatorSuggested: Boolean,
    onReport: () -> Unit,
    onClose: () -> Unit,
    onCalculator: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (total == 0) 0f else done.toFloat() / total,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "dojoProgress"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(KalynoBlueSoft)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(KalynoBlue)
                    .shineSweep(periodMillis = 3000)
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = KalynoMuted, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${index + 1} / $total",
                color = KalynoText,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.weight(1f))
            ReportFlagButton(onClick = onReport)
            Spacer(Modifier.width(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (calculatorSuggested) KalynoAmberSoft else KalynoBlueSoft)
                    .clickable(onClick = onCalculator)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    Icons.Rounded.Calculate,
                    contentDescription = null,
                    tint = if (calculatorSuggested) KalynoAmberDeep else KalynoBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Calculatrice",
                    color = if (calculatorSuggested) KalynoAmberDeep else KalynoBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(8.dp))
            StreakBadge(count = dayStreak)
        }
    }
}

// ---------------------------------------------------------------------------
// Un exercice : question -> validation -> correction (jamais avant la validation)
// La rétroaction vit dans un footer fixe : aucun scroll nécessaire pour la voir.
// ---------------------------------------------------------------------------

@Composable
private fun ExercisePane(state: DojoUiState, exercise: DojoExercise, vm: DojoViewModel, onOpenLesson: (lessonId: String) -> Unit) {
    val scope = rememberCoroutineScope()
    val result = state.result
    val isLast = state.index + 1 >= state.total

    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(320)) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = enter.value
                    translationX = (1f - enter.value) * 48.dp.toPx()
                }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 12.dp)
        ) {
            if (!rememberIsOnline()) {
                OfflineBanner()
                Spacer(Modifier.height(10.dp))
            }
            QuestionCard(state = state, exercise = exercise, vm = vm)
            if (result == null && state.canSkip && !state.grading.busy) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Passer, j'y reviens plus tard",
                    color = KalynoBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(KalynoBlueSoft)
                        .clickable(onClick = vm::skip)
                        .padding(vertical = 14.dp)
                )
            }
        }

        QuizStickyFooter(
            validated = result != null,
            actionLabel = when {
                result == null && state.grading.busy -> "CORRECTION EN COURS…"
                result == null -> "VALIDER MA RÉPONSE"
                isLast -> "VOIR MON BILAN"
                else -> "CONTINUER"
            },
            actionEnabled = result != null || state.canSubmit,
            onAction = { if (result == null) vm.submit() else vm.next() },
            feedback = if (result != null) {
                {
                    DojoFeedback(
                        exercise = exercise,
                        result = result,
                        onOpenLesson = { id ->
                            // La notion résiste : on rend la main (notes enregistrées) puis on ouvre la leçon
                            scope.launch {
                                vm.flush()
                                onOpenLesson(id)
                            }
                        }
                    )
                }
            } else null
        )
    }
}

@Composable
private fun QuestionCard(state: DojoUiState, exercise: DojoExercise, vm: DojoViewModel) {
    val item = exercise.item
    val result = state.result
    val locked = result != null
    val haptic = rememberHaptic()

    val lessonLabel = listOfNotNull(
        item.subjectName.takeIf { it.isNotBlank() },
        item.chapterTitle.takeIf { it.isNotBlank() }
    ).distinct().joinToString(" · ").ifBlank { state.title.orEmpty() }

    KalynoQuestionCard(
        question = exercise.displayQuestion,
        lessonLabel = lessonLabel,
        typeLabel = when {
            exercise.kind == ExerciseKind.TABLE -> "Tableau à compléter"
            exercise.promotedToFreeInput -> "Saisie libre · niveau débloqué"
            exercise.kind == ExerciseKind.SINGLE_CHOICE -> "Une bonne réponse"
            exercise.kind == ExerciseKind.MULTIPLE_CHOICE -> "Plusieurs réponses"
            else -> "Saisie libre"
        },
        // Indice : seulement à la demande (la carte reviendra alors plus tôt)
        hint = item.hint,
        hintVisible = state.hintShown,
        onRequestHint = if (!locked) ({ vm.showHint() }) else null
    ) {
        DojoAnswerArea(
            state = state,
            exercise = exercise,
            onToggleChoice = vm::toggleChoice,
            onTyped = vm::onTyped,
            onSubmit = vm::submit,
            onHaptic = haptic,
            onTableCell = vm::onTableCell
        )
        // Correction IA : chargement, ou erreur avec « Réessayer » (la réponse reste saisie)
        GradingStatus(grading = state.grading, onRetry = vm::submit)
        // Tableau : pas d'aide IA (elle recevrait le JSON de la carte et les réponses attendues)
        if (exercise.kind != ExerciseKind.TABLE) {
            AiHelpButton(
                context = vm.helpContext(
                    exercise = exercise,
                    studentAnswer = if (exercise.requiresFreeInput) state.typed.trim()
                    else state.selected.sorted().mapNotNull { item.choices.getOrNull(it) }.joinToString(" ; "),
                    locked = locked
                ),
                vmKey = "dojo-${item.cardId}"
            )
        }
    }
}

/** Conservé pour le Défi : même carte de suggestion que le Dojo. */
@Composable
internal fun ChoiceRow(
    letter: String,
    text: String,
    multiple: Boolean,
    selected: Boolean,
    locked: Boolean,
    isCorrect: Boolean,
    onClick: () -> Unit
) {
    KalynoChoiceCard(
        letter = letter,
        text = text,
        selected = selected,
        locked = locked,
        isCorrect = isCorrect,
        multiple = multiple,
        onClick = onClick
    )
}

// ---------------------------------------------------------------------------
// Correction : message, planification FSRS, bonne réponse, explication de l'admin
// ---------------------------------------------------------------------------

@Composable
private fun DojoFeedback(exercise: DojoExercise, result: DojoResult, onOpenLesson: (String) -> Unit) {
    val item = exercise.item
    // La bonne réponse : affichée en cas d'erreur, et toujours pour la saisie libre
    val showAnswer = exercise.kind != ExerciseKind.TABLE && (!result.correct || exercise.kind == ExerciseKind.FREE_TEXT)
    val tableGrade = result.table

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (result.offline) {
        Text(
            text = "Correction hors-ligne : ta réponse est comparée aux mots-clés du cours, c'est moins souple que la correction en ligne.",
            color = KalynoMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
    QuizFeedbackPanel(
        tone = when {
            result.correct -> FeedbackTone.Correct
            result.partial -> FeedbackTone.Partial
            else -> FeedbackTone.Wrong
        },
        message = if (tableGrade != null) tableHeadline(tableGrade, result.message) else result.message,
        detail = when {
            tableGrade != null -> tableDetail(tableGrade)
            result.ai != null -> result.ai.toDetailText()
            result.partial -> "Tu n'as pas coché toutes les bonnes réponses."
            !result.correct && exercise.kind == ExerciseKind.FREE_TEXT -> "Retiens le mot-clé : il résume l'idée en un mot."
            else -> null
        },
        meta = result.nextReviewDays?.let { days ->
            if (days <= 0) "Cette carte revient aujourd'hui" else "Prochaine révision : " + if (days == 1) "demain" else "dans $days jours"
        },
        correctAnswer = if (showAnswer) (exercise.acceptedAnswers.firstOrNull() ?: item.answer) else null,
        alsoAccepted = exercise.acceptedAnswers.drop(1),
        explanationSteps = explanationSteps(item.explanation),
        feynman = remember(item.explanation) { FeynmanParser.parse(item.explanation) }
    )
    val lessonId = exercise.lessonId
    if (lessonId != null && StruggleHelp.shouldOffer(exercise.lapses, wrongNow = !result.correct)) {
        StruggleCard(onOpenLesson = { onOpenLesson(lessonId) })
    }
    }
}

/** Une carte qui résiste : relire le passage de la leçon aide plus que la revoir encore. */
@Composable
private fun StruggleCard(onOpenLesson: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoAmberSoft)
            .border(1.dp, KalynoYellow.copy(alpha = 0.45f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Cette carte te résiste",
            color = KalynoAmberDeep,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Tu l'as ratée plusieurs fois. Relis le passage de la leçon, puis reviens : tu la retiendras mieux.",
            color = KalynoAmberDeep,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        KalynoPrimaryButton(label = "Revoir le passage", onClick = onOpenLesson, height = 48.dp)
    }
}

/** Titre de la correction d'un tableau : bonne, partielle ou mauvaise, avec le score global. */
internal fun tableHeadline(grade: TableGrade, message: String): String = when (grade.outcome) {
    TableOutcome.GOOD -> "$message · ${grade.correct}/${grade.total} (${grade.percent} %)"
    TableOutcome.PARTIAL -> "Réponse partielle · ${grade.correct}/${grade.total} (${grade.percent} %)"
    TableOutcome.BAD -> "Réponse incorrecte · ${grade.correct}/${grade.total} (${grade.percent} %)"
}

/** Détail cellule par cellule : seules les cellules fausses ou non renseignées sont citées (les bonnes réponses sont dans le tableau). */
internal fun tableDetail(grade: TableGrade): String? {
    val lines = grade.cells.mapNotNull { (key, cell) ->
        when (cell) {
            CellResult.WRONG -> "${TableAttempt.positionLabel(key)} : incorrecte"
            CellResult.EMPTY -> "${TableAttempt.positionLabel(key)} : non renseignée"
            CellResult.CORRECT -> null
        }
    }
    return if (lines.isEmpty()) null else lines.joinToString("\n")
}

// ---------------------------------------------------------------------------
// Bilan de session
// ---------------------------------------------------------------------------

@Composable
private fun FinishedPane(
    total: Int,
    correct: Int,
    streakBefore: Int,
    streakAfter: Int,
    onDone: () -> Unit
) {
    val good = total > 0 && correct * 100 >= total * 60
    val message = remember { if (good) DojoMessages.congrats() else DojoMessages.encourage() }

    KalynoCelebration(
        good = good,
        title = "Session terminée !",
        subtitle = "$correct / $total bonnes réponses",
        message = message,
        score = if (total > 0) correct.toFloat() / total else 0f,
        scoreCaption = "RÉUSSITE",
        streakBefore = streakBefore,
        streakAfter = streakAfter,
        buttonLabel = "TERMINER",
        onDone = onDone
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CelebrationChip("justes", correct, QuizColors.CorrectBg, QuizColors.CorrectText, Modifier.weight(1f))
            CelebrationChip("à revoir", total - correct, QuizColors.WrongBg, QuizColors.WrongText, Modifier.weight(1f))
        }
    }
}

/** Découpe l'explication de l'admin en étapes (une par ligne, sinon une par phrase). */
internal fun explanationSteps(explanation: String?): List<String> {
    if (explanation.isNullOrBlank()) return emptyList()
    val lines = explanation.lines()
        .map { it.trim().trimStart('-', '•', '*').trim() }
        .filter { it.isNotEmpty() }
    if (lines.size > 1) return lines
    val sentences = explanation.trim()
        .split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    return if (sentences.size > 1) sentences else listOf(explanation.trim())
}

/** Affiché si aucune carte de la session n'appartient à une leçon terminée : on renvoie vers l'Explorer. */
@Composable
private fun LockedPane(onClose: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Leçon à terminer d'abord",
            color = KalynoText,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Les exercices du Dojo se débloquent quand tu appuies sur « Terminer » à la fin d'une leçon.",
            color = KalynoMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(20.dp))
        KalynoPrimaryButton(label = "COMPRIS", onClick = onClose)
    }
}
