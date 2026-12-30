package ci.kalyno.app.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** Pose une pièce : elle descend à sa place à partir de l'instant [at]. */
private fun DrawScope.drop(t: Float, at: Float, piece: DrawScope.() -> Unit) {
    val p = ((t - at) / 0.6f).coerceIn(0f, 1f)
    if (p == 0f) return
    // Léger rebond à l'arrivée
    val q = p - 1f
    val eased = 1f + 2.4f * q * q * q + 1.4f * q * q
    translate(top = -30f * (1f - eased)) { piece() }
}

/** L'espace de travail qui se construit en 8 secondes. Repère : 380 × 300. */
@Composable
fun WorkspaceBuilding(seconds: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(16.dp))) {
        val t = seconds
        val k = size.width / 380f
        scale(k, k, pivot = Offset.Zero) {
            box(0f, 0f, 380f, 300f, 0f, 0xE6F2EF)
            line("M20 60H360M20 120H360M20 180H360M70 20V240M150 20V240M230 20V240M310 20V240", 0x0F766E, 1f, 0.15f)
            box(0f, 262f, 380f, 38f, 0f, 0xCFE5E0)
            drop(t, 0.3f) {
                line("M62 238V286M318 238V286", 0x0F172A, 7f)
                box(36f, 226f, 308f, 13f, 4f, 0xB45309)
            }
            drop(t, 1.3f) { box(36f, 96f, 124f, 7f, 3f, 0xB45309) }
            drop(t, 2.1f) {
                box(48f, 50f, 17f, 46f, 3f, 0x0F766E)
                box(68f, 58f, 15f, 38f, 3f, 0xF59E0B)
                box(86f, 46f, 19f, 50f, 3f, 0x0F172A)
                fill("M112 96l14-42l15 5l-14 42z", 0x4F9E94)
            }
            drop(t, 3.1f) {
                box(114f, 132f, 152f, 86f, 8f, 0x0F172A)
                box(122f, 140f, 136f, 70f, 3f, 0xFFFFFF)
                fill("M96 218h188l-8 9H104z", 0x334155)
            }
            // Les barres de progression se remplissent sur l'écran
            listOf(104f, 76f, 92f).forEachIndexed { i, w ->
                val p = ((t - 4f - i * 0.5f) / 1.1f).coerceIn(0f, 1f)
                if (p > 0f) box(132f, 152f + i * 18f, w * p, 8f, 4f, if (i == 1) 0xF59E0B else 0x0F766E)
            }
            drop(t, 5.4f) {
                box(236f, 36f, 104f, 82f, 8f, 0xFFFFFF)
                line("M236 56h104", 0x0F766E, 2f)
                fill("M248 66h18v16h-18zM279 66h18v16h-18zM310 66h18v16h-18zM248 92h18v16h-18zM279 92h18v16h-18zM310 92h18v16h-18z", 0xCFE5E0)
            }
            listOf(251, 282, 313).forEachIndexed { i, x ->
                if (t > 6f + i * 0.3f) line("M$x 74l4 4l8-8", 0x0F766E, 3f)
            }
            if (t > 7.4f) fill("M306 162L270 226H356L324 162Z", 0xFBD38D, 0.6f)
            drop(t, 6.6f) {
                line("M322 226L338 188L316 158", 0x0F172A, 5f)
                fill("M300 165q2-24 30-14z", 0xF59E0B)
                box(308f, 221f, 30f, 6f, 3f, 0x0F172A)
            }
            drop(t, 7f) {
                box(58f, 204f, 24f, 22f, 4f, 0x0F766E)
                line("M82 209q12 1 0 12", 0x0F766E, 4f)
                line("M65 198q-6-8 1-14M75 198q-6-8 1-14", 0x64748B, 2f)
            }
        }
    }
}
