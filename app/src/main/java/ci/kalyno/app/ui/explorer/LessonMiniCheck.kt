package ci.kalyno.app.ui.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningCapsule
import ci.kalyno.app.data.LearningCard
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText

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
 * « Teste-toi » : une ou deux questions du bloc qui vient d'être lu, repliées par défaut pour ne pas allonger la page.
 * C'est un simple autotest : les réponses ne sont pas enregistrées, donc elles ne touchent ni la série ni la
 * répétition espacée du Dojo.
 */
@Composable
fun BlockMiniCheck(
    cards: List<LearningCard>,
    modifier: Modifier = Modifier,
    title: String = "TESTE-TOI",
    scope: String = "sur ce bloc"
) {
    if (cards.isEmpty()) return
    val haptic = rememberHaptic()
    var open by rememberSaveable(cards.first().id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoSurface)
            .border(1.dp, KalynoOutline, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptic()
                    open = !open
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
            }
            Text(text = if (open) "−" else "+", color = KalynoBlue, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (open) {
            Column(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                cards.forEach { card -> MiniQuestion(card) }
            }
        }
    }
}

@Composable
private fun MiniQuestion(card: LearningCard) {
    val haptic = rememberHaptic()
    var selected by rememberSaveable(card.id) { mutableStateOf<Int?>(null) }
    val correct = card.correctIndex ?: -1
    val answered = selected != null
    val choiceShape = RoundedCornerShape(14.dp)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RichText(
            html = card.front,
            color = KalynoText,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            allowKatex = false
        )
        card.choices.forEachIndexed { index, choice ->
            val isCorrect = index == correct
            val isChosen = index == selected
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
                        selected = index
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                RichText(html = choice, color = ink, fontSize = 15.sp, lineHeight = 22.sp, allowKatex = false)
            }
        }
        selected?.let { chosen ->
            val good = chosen == correct
            Text(
                text = if (good) "Bonne réponse !" else "Pas tout à fait : la bonne réponse est en vert.",
                color = if (good) KalynoCorrectText else KalynoDanger,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            card.explanation?.takeIf { it.isNotBlank() }?.let {
                RichText(html = it, color = KalynoMuted, fontSize = 14.sp, lineHeight = 21.sp, allowKatex = false)
            }
        }
    }
}
