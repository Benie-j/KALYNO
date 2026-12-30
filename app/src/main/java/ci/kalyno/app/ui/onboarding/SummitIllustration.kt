package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val ROAD = "M70 292C190 300 256 262 180 240C116 221 164 188 222 176C290 160 232 122 275 74"

/** Au lever du jour, une adulte quitte la ville et monte vers le sommet. Repère : 380 × 300. */
@Composable
fun SummitIllustration(modifier: Modifier = Modifier) {
    val climb = remember { Animatable(0f) }
    LaunchedEffect(Unit) { climb.animateTo(1f, tween(10_000, easing = LinearEasing)) }
    val loop = rememberInfiniteTransition(label = "summit")
    val wave by loop.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1_600, easing = LinearEasing)), label = "wave"
    )
    val road = remember { svg(ROAD) }
    val measure = remember { PathMeasure().apply { setPath(road, false) } }

    Canvas(modifier.clip(RoundedCornerShape(16.dp))) {
        val k = size.width / 380f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            translate(top = -20f) {
                box(0f, 0f, 380f, 320f, 0f, 0xFCE9CC)
                box(0f, 0f, 380f, 92f, 0f, 0xF8DDB5)
                box(0f, 0f, 380f, 44f, 0f, 0xEFCBA6)
                val sun = 112f + 40f * (1f - (climb.value * 2f).coerceAtMost(1f))
                dot(96f, sun, 58f, 0xFBD38D, 0.5f)
                dot(96f, sun, 42f, 0xFBBF55)
                dot(96f, sun, 28f, 0xF59E0B)
                translate(left = sin(wave / 2f) * 3f) {
                    fill("M26 66q5-17 24-13q11-17 30-4q20-1 19 17z", 0xFFF8EC)
                    fill("M300 52q4-13 18-10q9-11 22-2q14 0 13 12z", 0xFFF8EC)
                }
                fill("M0 196L52 132L86 160L140 104L204 178L250 140L380 200V320H0Z", 0xB9DCD4)
                fill("M118 232L276 66L380 200V320H118Z", 0x3F8F86)
                fill("M276 66L380 200V320H300L292 170Z", 0x2F7A72)
                fill("M276 66L250 93L263 91L272 103L284 90L298 95Z", 0xFFFFFF)
                fill("M0 238Q70 190 160 236T380 226V320H0Z", 0x13877C)
                fill("M8 262V232h14v30zM26 262V216h18v46zM48 262v-24h12v24zM64 262v-36l9-8l9 8v36z", 0x0B4F4A)
                fill("M31 223h3v4h-3zM37 223h3v4h-3zM31 233h3v4h-3zM12 239h3v4h-3zM69 233h3v4h-3z", 0xFDE3A7)
                fill("M0 262Q120 244 210 270T380 258V320H0Z", 0x0F6B62)
                drawPath(road, hex(0xFDF1DC), style = androidx.compose.ui.graphics.drawscope.Stroke(7f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                line("M180 240v-26M222 176v-26M276 70V26", 0x0F172A, 2f)
                // Les balises s'allument au passage
                fill("M181 214h18l-5 6l5 6h-18z", if (climb.value > 0.32f) 0xF59E0B else 0xFDF1DC)
                fill("M223 150h18l-5 6l5 6h-18z", if (climb.value > 0.62f) 0xF59E0B else 0xFDF1DC)
                val s = tenth(sin(wave) * 5f)
                fill("M277 27q14 ${-s} 30 4q-15 4-30 17z", 0xF59E0B)

                // La marcheuse suit le chemin
                val at = measure.getPosition(measure.length * 0.93f * climb.value)
                val step = if (climb.value < 1f) tenth(sin(wave * 2f)) else 1f
                translate(at.x, at.y) {
                    box(-12f, -2f, 24f, 6f, 3f, 0x0B3B37, 0.35f)
                    line("M0-21L${tenth(-5 * step)} -11L${tenth(-10 * step)} -1M0-21L${tenth(5 * step)} -11L${tenth(7 * step)} 0", 0x0F172A, 5f)
                    box(-13f, -42f, 10f, 17f, 4f, 0xB45309)
                    fill("M-6-41Q2-46 8-39L5-20H-6Z", 0xF59E0B)
                    line("M3-37L10-29L17-31", 0x7C4A2D, 3.5f)
                    dot(3f, -50f, 7f, 0x7C4A2D)
                    fill("M-4-50q0-10 10-8q6 2 4 7q-8-3-10 4z", 0x0F172A)
                    dot(-4f, -54f, 4f, 0x0F172A)
                }
                fill("M330 300l16-44l16 44zM352 316l15-38l15 38zM4 320l14-36l14 36z", 0x083F3A)
            }
        }
    }
}
