package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import ci.kalyno.app.ui.theme.*
import kotlin.math.PI
import kotlin.math.sin

/**
 * « La montée vers la réussite » : un point gravit quatre marches jusqu'au drapeau.
 * Sans personnage ni décor scolaire : parle autant à l'élève qu'à l'adulte qui passe un concours.
 */
@Composable
fun SummitIllustration(modifier: Modifier = Modifier) {
    val loop = rememberInfiniteTransition(label = "summit")
    // 0..3 : les trois sauts ; 3..4,5 : on savoure l'arrivée
    val t by loop.animateFloat(
        0f, 4.5f, infiniteRepeatable(tween(4_500, easing = LinearEasing)), label = "climb"
    )
    val wave by loop.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "flag"
    )
    val teal = KalynoBlue
    val soft = KalynoBlueSoft
    val ink = KalynoText

    Canvas(modifier) {
        val unit = minOf(size.height, size.width / 1.7f)
        val left = (size.width - unit * 1.7f) / 2f
        val ground = unit * 0.94f
        val stepW = unit * 0.34f
        val gap = unit * 0.05f
        fun stepX(i: Int) = left + unit * 0.10f + i * (stepW + gap)
        fun stepTop(i: Int) = ground - unit * (0.14f + 0.14f * i)

        drawCircle(soft, unit * 0.46f, Offset(left + unit * 1.05f, unit * 0.50f))
        for (i in 0..3) {
            drawRoundRect(
                teal.copy(alpha = 0.35f + 0.2f * i),
                Offset(stepX(i), stepTop(i)), Size(stepW, ground - stepTop(i)),
                CornerRadius(unit * 0.04f)
            )
        }

        // Drapeau au sommet
        val poleX = stepX(3) + stepW * 0.72f
        val poleTop = stepTop(3) - unit * 0.32f
        drawLine(ink, Offset(poleX, stepTop(3)), Offset(poleX, poleTop), unit * 0.018f, StrokeCap.Round)
        val sway = sin(wave) * unit * 0.025f
        val flag = Path().apply {
            moveTo(poleX, poleTop)
            quadraticBezierTo(poleX + unit * 0.11f, poleTop - sway, poleX + unit * 0.22f, poleTop + unit * 0.05f + sway)
            quadraticBezierTo(poleX + unit * 0.11f, poleTop + unit * 0.10f - sway, poleX, poleTop + unit * 0.12f)
            close()
        }
        drawPath(flag, ink)

        // Le point (« toi ») saute de marche en marche
        val r = unit * 0.06f
        val hop = t.coerceAtMost(3f)
        val from = hop.toInt().coerceAtMost(2)
        val p = ((hop - from) / 0.7f).coerceIn(0f, 1f) // saut, puis courte pause
        val x0 = stepX(from) + stepW * 0.38f
        val x1 = stepX(from + 1) + stepW * 0.38f
        val x = x0 + (x1 - x0) * p
        val y = stepTop(from) + (stepTop(from + 1) - stepTop(from)) * p - r -
            sin(p * PI.toFloat()) * unit * 0.16f
        // Fondu au redémarrage de la boucle
        val alpha = minOf(t / 0.25f, (4.5f - t) / 0.25f, 1f).coerceIn(0f, 1f)
        drawCircle(ink.copy(alpha = alpha), r, Offset(x, y))
    }
}
