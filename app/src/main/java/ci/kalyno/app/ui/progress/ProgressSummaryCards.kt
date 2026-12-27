package ci.kalyno.app.ui.progress

import kotlin.math.roundToInt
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

// Cartes de synthèse de la progression (héros, réussite, niveaux de maîtrise).
// Extrait de ProgressHistoryScreen.kt pour garder des fichiers lisibles ; le code n'a pas changé.
@Composable
internal fun ProgressHero(
    retentionScore: Float?,
    masteredCount: Int?,
    onBack: () -> Unit,
    onOpenNotions: () -> Unit = {}
) {
    val haptic = rememberHaptic()
    val retention = retentionScore?.coerceIn(0f, 1f)
    val percent = retention?.let { (it * 100).roundToInt() }
    val shownPercent = rememberCountUp(percent ?: 0, durationMillis = 1100)
    val shape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(KalynoBlue, KalynoTealDark)))
    ) {
        DriftingBlob(
            modifier = Modifier
                .size(210.dp)
                .align(Alignment.TopEnd)
                .offset(x = 70.dp, y = (-60).dp),
            color = Color.White.copy(alpha = 0.08f)
        )
        DriftingBlob(
            modifier = Modifier
                .size(140.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-50).dp, y = 40.dp),
            color = Color.White.copy(alpha = 0.06f),
            durationMillis = 6400
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Barre du haut : retour + titre
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable {
                            haptic()
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    KalynoSvgIcon(
                        name = "arrow-left",
                        size = 22.dp,
                        tint = Color.White,
                        contentDescription = "Retour"
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Ma progression",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.height(18.dp))

            // Anneau de rétention : se remplit et le pourcentage monte en même temps
            KalynoRing(
                progress = retention ?: 0f,
                modifier = Modifier.entrance(1),
                diameter = 176.dp,
                strokeWidth = 14.dp,
                color = Color.White,
                track = Color.White.copy(alpha = 0.2f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = if (percent == null) "—" else shownPercent.toString(),
                            color = Color.White,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (percent != null) {
                            Text(
                                text = "%",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
                            )
                        }
                    }
                    Text(
                        text = "de rétention",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .entrance(2)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                KalynoSvgIcon(name = "sparkles", size = 14.dp, tint = KalynoYellow)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = retentionVerdict(percent),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Ce que tu retiens encore, estimé par ton moteur de révision.",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            if (masteredCount != null && masteredCount > 0) {
                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .entrance(3)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            haptic()
                            onOpenNotions()
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    KalynoSvgIcon(name = "graduation-cap", size = 16.dp, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (masteredCount == 1) "1 notion commencée" else "$masteredCount notions commencées",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(6.dp))
                    KalynoSvgIcon(name = "chevron-right", size = 14.dp, tint = Color.White)
                }
            }
        }
    }
}

// ===========================================================================
// BILAN DE RÉUSSITE
// ===========================================================================

@Composable
internal fun SuccessCard(summary: ProgressSummaryUi, modifier: Modifier = Modifier) {
    val rate = (summary.successRate ?: 0f).coerceIn(0f, 1f)
    val percent = (rate * 100).toInt()
    val shownPercent = rememberCountUp(percent)
    val shownSuccesses = rememberCountUp(summary.successes)
    val shownFailures = rememberCountUp(summary.failures)

    // La barre se remplit à l'ouverture, puis suit la valeur si une tentative s'ajoute
    val fill = remember { Animatable(0f) }
    LaunchedEffect(rate) {
        fill.animateTo(rate, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }

    val message = when {
        percent >= 80 -> "Excellent rythme, continue comme ça !"
        percent >= 60 -> "Belle progression, tu es sur la bonne voie."
        percent >= 40 -> "Chaque erreur est une occasion de mieux retenir."
        else -> "Pas de panique : les échecs d'aujourd'hui sont les réussites de demain."
    }

    KalynoCard(modifier = modifier.fillMaxWidth(), contentPadding = 18.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Réussite au Dojo",
                    color = KalynoMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = shownPercent.toString(),
                        color = KalynoText,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "%",
                        color = KalynoMuted,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(start = 2.dp, bottom = 7.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutcomePill(
                    count = shownSuccesses,
                    label = "Succès",
                    container = KalynoCorrectSoft,
                    content = KalynoCorrectText
                )
                OutcomePill(
                    count = shownFailures,
                    label = "Échecs",
                    container = KalynoDangerSoft,
                    content = KalynoDanger
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape)
                .background(if (summary.failures > 0) KalynoDangerSoft else KalynoCorrectSoft)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fill.value)
                    .clip(CircleShape)
                    .background(KalynoCorrect)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${summary.total} " + if (summary.total == 1) "tentative au total" else "tentatives au total",
            color = KalynoMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(text = message, color = KalynoMuted, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun OutcomePill(count: Int, label: String, container: Color, content: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = count.toString(),
            color = content,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(text = label, color = content, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

// ===========================================================================
// NIVEAUX DE MAÎTRISE
// ===========================================================================

private data class TierStyle(
    val icon: String,
    val label: String,
    val caption: String,
    val tint: Color,
    val soft: Color
)

private fun MasteryTier.style(): TierStyle = when (this) {
    MasteryTier.EXPERTE -> TierStyle("trophy", "Experte", "Ancrée durablement", KalynoAmberDeep, KalynoAmberSoft)
    MasteryTier.AVANCEE -> TierStyle("target", "Avancée", "En pleine consolidation", KalynoBlue, KalynoBlueSoft)
    MasteryTier.SOLIDE -> TierStyle("check-circle", "Solide", "Tout juste validée", KalynoCorrectText, KalynoCorrectSoft)
}

@Composable
internal fun TierCard(cards: List<MasteredCard>, modifier: Modifier = Modifier) {
    val counts = remember(cards) { cards.groupingBy { it.tier }.eachCount() }
    val total = cards.size.coerceAtLeast(1)

    KalynoCard(modifier = modifier.fillMaxWidth(), contentPadding = 18.dp) {
        Text(
            text = "Ton niveau de maîtrise",
            color = KalynoText,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Comment tes cartes maîtrisées se répartissent.",
            color = KalynoMuted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        listOf(MasteryTier.EXPERTE, MasteryTier.AVANCEE, MasteryTier.SOLIDE).forEachIndexed { index, tier ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            val count = counts[tier] ?: 0
            TierRow(style = tier.style(), count = count, share = count.toFloat() / total)
        }
    }
}

@Composable
private fun TierRow(style: TierStyle, count: Int, share: Float) {
    val animatedShare by animateFloatAsState(
        targetValue = share.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "tierShare"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(style.soft),
            contentAlignment = Alignment.Center
        ) {
            KalynoSvgIcon(name = style.icon, size = 20.dp, tint = style.tint)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = style.label,
                    color = KalynoText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = count.toString(),
                    color = style.tint,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Text(text = style.caption, color = KalynoMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(style.soft)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedShare)
                        .clip(CircleShape)
                        .background(style.tint)
                )
            }
        }
    }
}
