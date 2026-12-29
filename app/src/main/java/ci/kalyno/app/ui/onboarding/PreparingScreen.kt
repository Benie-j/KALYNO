package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*
import kotlinx.coroutines.delay

/** 3 étapes × (mouvement + pause) = 8,1 s. */
private const val MOVE_MS = 900
private const val HOLD_MS = 1_800L

/** Courte mise en scène entre l'inscription et l'espace : un livre par étape, puis la toque. */
@Composable
fun PreparingScreen(classLabel: String?, onDone: () -> Unit) {
    val messages = listOf(
        "On note ta classe" + (classLabel?.let { " : $it" } ?: ""),
        "On range tes matières",
        "On ouvre ton espace"
    )
    val progress = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    var step by remember { mutableStateOf(0) }
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(Unit) {
        bar.animateTo(1f, tween((MOVE_MS + HOLD_MS.toInt()) * messages.size, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        for (i in messages.indices) {
            step = i
            progress.animateTo(i + 1f, tween(MOVE_MS, easing = FastOutSlowInEasing))
            delay(HOLD_MS)
        }
        done()
    }

    val teal = KalynoBlue
    val soft = KalynoBlueSoft
    val ink = KalynoText
    val line = KalynoOutline

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(220.dp)) {
            val w = size.width
            val h = size.height
            drawCircle(soft, radius = w * 0.48f)
            // Étagère
            drawRoundRect(line, Offset(w * 0.16f, h * 0.78f), Size(w * 0.68f, h * 0.03f), CornerRadius(8f))

            // Trois livres qui tombent à leur place, l'un après l'autre
            val colors = listOf(teal, ink, teal.copy(alpha = 0.6f))
            val widths = listOf(0.56f, 0.48f, 0.52f)
            for (i in 0..2) {
                val t = (progress.value - i).coerceIn(0f, 1f)
                if (t == 0f) continue
                val bw = w * widths[i]
                val bh = h * 0.10f
                val target = h * 0.78f - bh * (i + 1)
                val y = target - (1f - t) * h * 0.20f
                val x = (w - bw) / 2f
                drawRoundRect(colors[i].copy(alpha = colors[i].alpha * t), Offset(x, y), Size(bw, bh), CornerRadius(10f))
                drawRoundRect(soft.copy(alpha = t), Offset(x + bw * 0.12f, y), Size(bw * 0.05f, bh))
            }

            // La toque se pose pendant la dernière étape
            val cap = (progress.value - 2.4f).coerceIn(0f, 0.6f) / 0.6f
            if (cap > 0f) {
                val cy = h * 0.40f - (1f - cap) * h * 0.18f
                val cx = w / 2f
                val top = Path().apply {
                    moveTo(cx, cy - h * 0.08f)
                    lineTo(cx + w * 0.22f, cy)
                    lineTo(cx, cy + h * 0.08f)
                    lineTo(cx - w * 0.22f, cy)
                    close()
                }
                drawRoundRect(ink.copy(alpha = cap), Offset(cx - w * 0.10f, cy), Size(w * 0.20f, h * 0.08f), CornerRadius(12f))
                drawPath(top, ink.copy(alpha = cap))
                drawLine(teal.copy(alpha = cap), Offset(cx, cy), Offset(cx + w * 0.18f, cy + h * 0.12f), strokeWidth = w * 0.015f)
                drawCircle(teal.copy(alpha = cap), radius = w * 0.025f, center = Offset(cx + w * 0.18f, cy + h * 0.13f))
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            "On prépare ton espace",
            color = KalynoText, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(messages[step], color = KalynoMuted, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        // Montre que l'écran avance, même entre deux mouvements
        Box(Modifier.width(180.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).background(teal))
        }
    }
}
