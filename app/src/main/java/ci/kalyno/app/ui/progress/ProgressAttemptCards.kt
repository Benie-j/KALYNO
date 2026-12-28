package ci.kalyno.app.ui.progress

import ci.kalyno.app.ui.theme.KalynoCardBrush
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

// Cartes d'historique : tentatives, cartes apprises, semaine.
// Extrait de ProgressHistoryScreen.kt pour garder des fichiers lisibles ; le code n'a pas changé.
@Composable
internal fun AttemptCard(item: AttemptUi, modifier: Modifier = Modifier, showContext: Boolean = true) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")

    val accentSoft = if (item.success) KalynoCorrectSoft else KalynoDangerSoft
    val accentText = if (item.success) KalynoCorrectText else KalynoDanger

    KalynoCard(
        modifier = modifier.animateContentSize(),
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                // Dans l'historique classé par leçon, la leçon est déjà le titre du groupe : on montre le jour
                text = if (showContext) item.lessonTitle else item.date.ifBlank { item.time },
                color = KalynoText,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = item.time,
                color = KalynoMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusBadge(item.success)
            if (showContext && item.subjectName.isNotBlank()) {
                Text(
                    text = item.subjectName,
                    color = KalynoBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(50))
                        .background(KalynoBlueSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (item.isLegacy) {
                Text(
                    text = "Ancien",
                    color = KalynoMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(KalynoOutline.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        item.attemptLine?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                color = accentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentSoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        Text("Question", color = KalynoMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        if (expanded) {
            MathText(text = item.question, color = KalynoText, fontSize = 14.sp, lineHeight = 20.sp)
        } else {
            // Aperçu en texte simple : les formules ($…$) ne sont rendues qu'à l'ouverture de la carte
            Text(
                text = item.question.replace("$", ""),
                color = KalynoText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (expanded) {
            Spacer(Modifier.height(12.dp))
            AnswerBlock(
                label = "Ta réponse",
                text = item.studentAnswer
                    ?: "Non conservée : cette tentative date d'avant la mise à jour de l'historique.",
                background = accentSoft,
                textColor = accentText
            )
            Spacer(Modifier.height(8.dp))
            AnswerBlock(
                label = "Réponse attendue",
                text = item.referenceAnswer,
                background = KalynoBlueSoft,
                textColor = KalynoText
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (expanded) "Masquer le détail" else "Voir le détail",
                color = KalynoBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(4.dp))
            Box(Modifier.rotate(rotation)) {
                KalynoSvgIcon(name = "chevron-down", size = 14.dp, tint = KalynoBlue)
            }
        }
    }
}

@Composable
private fun StatusBadge(success: Boolean) {
    Text(
        text = if (success) "Succès" else "Échec",
        color = if (success) KalynoCorrectText else KalynoDanger,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (success) KalynoCorrectSoft else KalynoDangerSoft)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun AnswerBlock(label: String, text: String, background: Color, textColor: Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .padding(12.dp)
    ) {
        Text(label, color = KalynoMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        MathText(text = text, color = textColor, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

// ===========================================================================
// ÉTAT VIDE
// ===========================================================================

@Composable
internal fun EmptyState(modifier: Modifier = Modifier) {
    val pulse = rememberPulse(1f, 1.1f, 1100)
    KalynoCard(modifier = modifier.fillMaxWidth(), contentPadding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .clip(CircleShape)
                    .background(KalynoBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                KalynoSvgIcon(name = "rocket", size = 34.dp, tint = KalynoBlue)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Ton aventure commence ici",
                color = KalynoText,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Dès ta première séance au Dojo, chaque réponse s'ajoute ici : la leçon, la question, ta réponse et la réponse attendue.",
                color = KalynoMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ===========================================================================
// FICHES APPRISES : cartes à retourner
// ===========================================================================

/**
 * Une fiche apprise sous forme de vraie carte : recto = question, verso = réponse officielle.
 * Un toucher la retourne (rotation 3D) ; l'état de retournement est conservé à la rotation de l'écran.
 */
@Composable
internal fun FlipCard(card: LearnedCardUi) {
    val haptic = rememberHaptic()
    var flipped by rememberSaveable(card.id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
        label = "flip"
    )
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .size(width = 268.dp, height = 208.dp)
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .shadow(4.dp, shape, ambientColor = KalynoShadow, spotColor = KalynoShadow)
            .clickable {
                haptic()
                flipped = !flipped
            }
    ) {
        if (rotation <= 90f) {
            // Recto
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(KalynoCardBrush)
                    .border(1.dp, KalynoOutline, shape)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (card.subjectName.isNotBlank()) {
                        KalynoPill(
                            text = card.subjectName,
                            fontSize = 11,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    KalynoSvgIcon(name = "check-circle", size = 20.dp, tint = KalynoCorrect)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = card.question.replace("$", ""),
                    color = KalynoText,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KalynoSvgIcon(name = "shuffle", size = 14.dp, tint = KalynoMuted)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Touche pour voir la réponse",
                        color = KalynoMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // Verso (retourné pour ne pas apparaître en miroir)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(Brush.linearGradient(listOf(KalynoBlue, KalynoTealDark)))
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KalynoPill(
                            text = "RÉPONSE",
                            container = KalynoAmberSoft,
                            content = KalynoAmberDeep,
                            fontSize = 11
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Appris · ${card.learnedOn}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        MathText(
                            text = card.answer,
                            color = Color.White,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val footer = listOfNotNull(card.lessonTitle.takeIf { it.isNotBlank() }, card.effort)
                        .joinToString(" · ")
                    if (footer.isNotEmpty()) {
                        Text(
                            text = footer,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ===========================================================================
// SEMAINE AU DOJO
// ===========================================================================

@Composable
internal fun WeekCard(week: List<DayBarUi>, modifier: Modifier = Modifier) {
    if (week.isEmpty()) return
    val totalWeek = week.sumOf { it.total }
    val activeDays = week.count { it.total > 0 }
    val maxTotal = (week.maxOfOrNull { it.total } ?: 0).coerceAtLeast(1)

    val subtitle = if (totalWeek == 0) {
        "Aucune réponse cette semaine : une seule séance suffit pour te relancer."
    } else {
        val answers = if (totalWeek == 1) "1 réponse" else "$totalWeek réponses"
        val days = if (activeDays == 1) "1 jour actif" else "$activeDays jours actifs"
        "$answers · $days sur 7"
    }

    KalynoCard(modifier = modifier.fillMaxWidth(), contentPadding = 18.dp) {
        Text(
            text = "Ta semaine au Dojo",
            color = KalynoText,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(2.dp))
        Text(text = subtitle, color = KalynoMuted, fontSize = 12.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            week.forEach { day -> WeekBar(day, maxTotal, Modifier.weight(1f)) }
        }
    }
}

private val WeekBarMaxHeight = 72.dp

@Composable
private fun WeekBar(day: DayBarUi, maxTotal: Int, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(
        targetValue = day.total.toFloat() / maxTotal,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "weekBar"
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (day.total > 0) {
            Text(
                text = day.total.toString(),
                color = if (day.isToday) KalynoBlue else KalynoMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(3.dp))
            // Pile : échecs (rouge doux) au-dessus, succès (vert) en dessous
            Column(
                modifier = Modifier
                    .width(20.dp)
                    .height((WeekBarMaxHeight * fraction).coerceAtLeast(8.dp))
                    .clip(RoundedCornerShape(8.dp))
            ) {
                if (day.failures > 0) {
                    Box(
                        Modifier
                            .weight(day.failures.toFloat())
                            .fillMaxWidth()
                            .background(KalynoDanger.copy(alpha = 0.55f))
                    )
                }
                if (day.successes > 0) {
                    Box(
                        Modifier
                            .weight(day.successes.toFloat())
                            .fillMaxWidth()
                            .background(KalynoCorrect)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(KalynoOutline)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = day.label,
            color = if (day.isToday) KalynoBlue else KalynoMuted,
            fontSize = 12.sp,
            fontWeight = if (day.isToday) FontWeight.ExtraBold else FontWeight.Medium
        )
    }
}
