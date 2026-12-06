package ci.kalyno.app.ui.exercises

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

// Blocs d'affichage du résultat d'un exercice (correction, explications, conseils).
// Extrait de ExercisesUi.kt pour garder des fichiers lisibles ; le code n'a pas changé.
@Composable
internal fun ColumnScope.ExerciseResultBlocks(
    correction: JSONObject,
    verdict: String,
    onBack: () -> Unit,
    onNext: (() -> Unit)?
) {
    val haptic = rememberHaptic()
    val score = correction.optInt("score").coerceIn(0, 100)
    val details = correction.optJSONObject("correction")
    val analysis = details?.optJSONObject("reasoning_analysis")

    val correct = verdict in setOf("correct", "success", "passed")
    val partial = verdict in setOf("partial", "partially_correct")
    val tones = when {
        correct -> KalynoCorrect to KalynoCorrectText
        partial -> KalynoRetry to KalynoAmberDeep
        else -> KalynoPurple to KalynoPurple.copy(alpha = 0.8f)
    }
    val title = when {
        correct -> "Excellent travail !"
        partial -> "Tu progresses, continue !"
        else -> "On apprend de chaque essai."
    }
    val subtitle = when {
        correct -> "Ta réponse est validée."
        partial -> "Tu y es presque : lis l'analyse ci-dessous."
        else -> "Regarde la correction pour progresser."
    }

    // ----- Verdict -----
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .entrance(0)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(tones.first, tones.second)))
    ) {
        DriftingBlob(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 40.dp, y = (-40).dp)
                .size(150.dp),
            color = Color.White.copy(alpha = 0.10f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                KalynoPill(
                    text = "BILAN DE TON DÉFI",
                    container = Color.White.copy(alpha = 0.2f),
                    content = Color.White,
                    fontSize = 11
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            val shown = rememberCountUp(score, durationMillis = 1100)
            KalynoRing(
                progress = score / 100f,
                diameter = 92.dp,
                strokeWidth = 9.dp,
                color = Color.White,
                track = Color.White.copy(alpha = 0.25f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$shown",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "/100",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // ----- Retour de l'IA -----
    val feedback = correction.optString("feedback")
    if (feedback.isNotBlank()) {
        KalynoCard(
            modifier = Modifier.entrance(1),
            shape = RoundedCornerShape(22.dp),
            contentPadding = 16.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KalynoBlueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    KalynoSvgIcon(name = "sparkles", size = 18.dp, tint = KalynoBlue)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "LE RETOUR DE L'IA",
                    color = KalynoBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            RichText(
                html = feedback,
                color = KalynoText,
                fontSize = 16.sp,
                lineHeight = 24.sp
            )
        }
    }

    // ----- Analyse du raisonnement -----
    if (analysis != null) {
        val summary = analysis.optString("summary")
        val steps = analysis.optJSONArray("steps")
        val strengths = analysis.optJSONArray("strengths")
        val errors = analysis.optJSONArray("errors")
        val advice = analysis.optString("advice")

        if (summary.isNotBlank()) {
            InfoBox(
                title = "LECTURE DE TON RAISONNEMENT",
                icon = "brain",
                container = KalynoBlueSoft,
                accent = KalynoBlue,
                modifier = Modifier.entrance(2)
            ) {
                Text(text = summary, color = KalynoText, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }

        if (steps != null && steps.length() > 0) {
            InfoBox(
                title = "ÉTAPES DE TON RAISONNEMENT",
                icon = "layers",
                container = KalynoSurface,
                accent = KalynoBlue,
                bordered = true,
                modifier = Modifier.entrance(3)
            ) {
                for (i in 0 until steps.length()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(KalynoBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${i + 1}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = steps.optString(i),
                            color = KalynoText,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 2.dp)
                        )
                    }
                }
            }
        }

        if (strengths != null && strengths.length() > 0) {
            InfoBox(
                title = "POINTS FORTS",
                icon = "check-circle",
                container = KalynoCorrectSoft,
                accent = KalynoCorrectText,
                modifier = Modifier.entrance(4)
            ) {
                for (i in 0 until strengths.length()) {
                    BulletLine(
                        icon = "check",
                        tint = KalynoCorrect,
                        text = strengths.optString(i),
                        textColor = KalynoCorrectText
                    )
                }
            }
        }

        if (errors != null && errors.length() > 0) {
            InfoBox(
                title = "POINTS À CORRIGER",
                icon = "target",
                container = KalynoDangerSoft,
                accent = KalynoDanger,
                modifier = Modifier.entrance(5)
            ) {
                for (i in 0 until errors.length()) {
                    BulletLine(
                        icon = "x",
                        tint = KalynoDanger,
                        text = errors.optString(i),
                        textColor = KalynoDanger
                    )
                }
            }
        }

        if (advice.isNotBlank()) {
            InfoBox(
                title = "PROCHAINE ÉTAPE",
                icon = "rocket",
                container = KalynoAmberSoft,
                accent = KalynoAmberDeep,
                modifier = Modifier.entrance(6)
            ) {
                Text(text = advice, color = KalynoText, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }

    // ----- À retenir -----
    val explanation = details?.optString("explanation").orEmpty()
    if (explanation.isNotBlank()) {
        InfoBox(
            title = "À RETENIR",
            icon = "lightbulb",
            container = KalynoBlueSoft,
            accent = KalynoBlue,
            modifier = Modifier.entrance(7)
        ) {
            RichText(
                html = explanation,
                color = KalynoText,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }
    }

    // ----- Suite -----
    Column(
        modifier = Modifier.entrance(8),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onNext != null) {
            KalynoPrimaryButton(label = "DÉFI SUIVANT", onClick = onNext)
            Text(
                text = "Retour à mes exercices",
                color = KalynoBlue,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClick(shape = RoundedCornerShape(16.dp)) {
                        haptic()
                        onBack()
                    }
                    .padding(vertical = 14.dp)
            )
        } else {
            KalynoPrimaryButton(label = "RETOUR À MES EXERCICES", onClick = onBack)
        }
    }
}

@Composable
private fun InfoBox(
    title: String,
    icon: String,
    container: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .then(if (bordered) Modifier.border(1.dp, KalynoOutline, shape) else Modifier)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KalynoSvgIcon(name = icon, size = 16.dp, tint = accent)
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
        content()
    }
}

@Composable
private fun BulletLine(icon: String, tint: Color, text: String, textColor: Color) {
    Row(verticalAlignment = Alignment.Top) {
        Box(modifier = Modifier.padding(top = 3.dp)) {
            KalynoSvgIcon(name = icon, size = 14.dp, tint = tint)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
