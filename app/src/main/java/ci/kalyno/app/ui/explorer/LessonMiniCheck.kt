package ci.kalyno.app.ui.explorer

import ci.kalyno.app.ui.theme.KalynoCardBrush
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningCapsule
import ci.kalyno.app.data.LearningCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import kotlin.random.Random

/** Nombre maximal de questions proposées à la fin d'un bloc. */
const val MINI_CHECK_MAX_QUESTIONS = 2

/**
 * Cartes d'un bloc utilisables pour la mini-vérification : des QCM à une seule bonne réponse, avec au moins deux choix
 * et une bonne réponse qui existe. Les autres types de cartes (cloze, flashcard) restent réservés au Dojo.
 */
fun LearningCapsule.miniCheckCards(max: Int = MINI_CHECK_MAX_QUESTIONS): List<LearningCard> = eligibleQcm().take(max)

private fun LearningCapsule.eligibleQcm(): List<LearningCard> = cards.filter { card ->
    val answer = card.correctIndex
    card.kind.trim().equals("qcm", ignoreCase = true) &&
        card.choices.size >= 2 &&
        answer != null && answer in card.choices.indices
}

/** Nombre de questions de révision proposées en fin de leçon. */
const val REVIEW_MAX_QUESTIONS = 3

/**
 * Questions de révision de toute la leçon : les QCM rattachés au bloc d'introduction (« Résumé du cours »). Elles
 * portent sur l'ensemble du cours, donc on les propose à la fin, une fois la leçon lue, et non au début. On les
 * prend réparties sur toute la liste plutôt que les premières, pour couvrir des parties différentes du cours.
 */
fun LearningCapsule.reviewCards(max: Int = REVIEW_MAX_QUESTIONS): List<LearningCard> {
    val all = eligibleQcm()
    if (max <= 1 || all.size <= max) return all.take(max)
    return (0 until max).map { all[it * (all.size - 1) / (max - 1)] }.distinct()
}

/**
 * Ordre d'affichage des choix d'une question : toujours le même pour une carte donnée (il ne change pas quand l'élève
 * quitte et rouvre le quiz), mais indépendant de l'ordre enregistré, pour que la bonne réponse ne soit pas toujours
 * à la même place. Renvoie, pour chaque position affichée, l'indice du choix d'origine.
 */
fun quizChoiceOrder(cardId: String, size: Int): List<Int> = (0 until size).shuffled(Random(cardId.hashCode()))

/** Phrase affichée avec le score, selon la part de bonnes réponses. */
fun quizMessage(score: Int, total: Int): String = when {
    total > 0 && score == total -> "Parfait ! Tu maîtrises ce passage."
    total > 0 && score * 2 >= total -> "Bien joué. Relis les points manqués pour consolider."
    else -> "Pas encore. Reprends le cours, puis réessaie."
}

/** Une série de questions posée dans l'écran de quiz. [key] identifie la série, pour retenir son dernier score. */
data class QuizRequest(val key: String, val title: String, val cards: List<LearningCard>)

/**
 * Carte « Teste-toi » placée sous un bloc (ou à la fin de la leçon) : elle ne montre aucune question. Un appui ouvre
 * l'écran de quiz [LessonQuizScreen], qui recouvre entièrement la leçon : l'élève ne peut pas relire le cours en
 * répondant.
 */
@Composable
fun MiniCheckCard(
    cards: List<LearningCard>,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "TESTE-TOI",
    scope: String = "sur ce bloc",
    lastScore: Int? = null
) {
    if (cards.isEmpty()) return
    val haptic = rememberHaptic()
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
            .clickable {
                haptic()
                onStart()
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, color = KalynoBlue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(
                text = if (cards.size == 1) "1 question $scope" else "${cards.size} questions $scope",
                color = KalynoText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            lastScore?.let {
                Text(
                    text = "Dernier score : $it / ${cards.size}",
                    color = if (it == cards.size) KalynoCorrectText else KalynoMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(KalynoBlue)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (lastScore == null) "Commencer" else "Refaire",
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * Quiz en plein écran, posé par-dessus la leçon : une question à la fois, correction immédiate, puis le score.
 * La leçon n'est pas visible tant que le quiz est ouvert ; le retour du téléphone ferme le quiz.
 * [onResult] reçoit le score quand l'élève arrive à l'écran de résultat ; [onClose] ramène à la leçon.
 */
@Composable
fun LessonQuizScreen(request: QuizRequest, onResult: (Int) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var attempt by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            // Absorbe les appuis : rien de la leçon, en dessous, ne doit réagir pendant le quiz.
            .pointerInput(Unit) {}
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        key(attempt) {
            QuizRun(request = request, onResult = onResult, onClose = onClose, onRestart = { attempt++ })
        }
    }
}

@Composable
private fun ColumnScope.QuizRun(request: QuizRequest, onResult: (Int) -> Unit, onClose: () -> Unit, onRestart: () -> Unit) {
    val cards = request.cards
    val haptic = rememberHaptic()
    var index by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(finished) { if (finished) onResult(score) }

    val progress by animateFloatAsState(
        targetValue = if (finished) 1f else (index + if (selected != null) 1 else 0).toFloat() / cards.size.coerceAtLeast(1),
        label = "quizProgress"
    )

    // ----- En-tête : fermer, titre, position -----
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val closeShape = RoundedCornerShape(50)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(closeShape)
                .background(KalynoCardBrush)
                .border(1.dp, KalynoOutline, closeShape)
                .clickable {
                    haptic()
                    onClose()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "✕", color = KalynoText, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = request.title, color = KalynoBlue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, maxLines = 1)
            Text(
                text = if (finished) "Résultat" else "Question ${index + 1} sur ${cards.size}",
                color = KalynoText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
    Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(KalynoOutline)) {
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(progress).background(KalynoBlue))
    }

    if (finished) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$score / ${cards.size}",
                color = if (score == cards.size) KalynoCorrectText else KalynoBlue,
                fontSize = 56.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = quizMessage(score, cards.size),
                color = KalynoText,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KalynoPrimaryButton(label = "RETOUR À LA LEÇON", onClick = onClose)
            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(shape)
                    .border(1.dp, KalynoOutline, shape)
                    .clickable {
                        haptic()
                        onRestart()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "RECOMMENCER", color = KalynoText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
            }
        }
        return
    }

    // ----- Une question -----
    val card = cards[index]
    val order = remember(card.id) { quizChoiceOrder(card.id, card.choices.size) }
    val correctShown = order.indexOf(card.correctIndex ?: -1)
    val choiceShape = RoundedCornerShape(14.dp)

    key(index) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RichText(
                html = card.front,
                color = KalynoText,
                fontSize = 18.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.SemiBold,
                allowKatex = false
            )
            Spacer(Modifier.height(4.dp))
            order.forEachIndexed { shown, original ->
                val answered = selected != null
                val isCorrect = shown == correctShown
                val isChosen = shown == selected
                val fill = when {
                    answered && isCorrect -> KalynoCorrectSoft
                    answered && isChosen -> KalynoDangerSoft
                    else -> KalynoSurface
                }
                val line = when {
                    answered && isCorrect -> KalynoCorrectText
                    answered && isChosen -> KalynoDanger
                    else -> KalynoOutline
                }
                val ink = when {
                    answered && isCorrect -> KalynoCorrectText
                    answered && isChosen -> KalynoDanger
                    else -> KalynoText
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(choiceShape)
                        .background(fill)
                        .border(1.5.dp, line, choiceShape)
                        .clickable(enabled = !answered) {
                            haptic()
                            selected = shown
                            if (shown == correctShown) score++
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    RichText(html = card.choices[original], color = ink, fontSize = 16.sp, lineHeight = 23.sp, allowKatex = false)
                }
            }
            selected?.let { chosen ->
                val good = chosen == correctShown
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (good) "Bonne réponse !" else "Pas tout à fait : la bonne réponse est en vert.",
                    color = if (good) KalynoCorrectText else KalynoDanger,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                card.explanation?.takeIf { it.isNotBlank() }?.let {
                    RichText(html = it, color = KalynoMuted, fontSize = 15.sp, lineHeight = 22.sp, allowKatex = false)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
        KalynoPrimaryButton(
            label = if (index == cards.lastIndex) "VOIR MON RÉSULTAT" else "QUESTION SUIVANTE",
            enabled = selected != null,
            onClick = {
                if (index == cards.lastIndex) {
                    finished = true
                } else {
                    index++
                    selected = null
                }
            }
        )
    }
}
