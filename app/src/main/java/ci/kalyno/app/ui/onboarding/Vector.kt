package ci.kalyno.app.ui.onboarding

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser

/** Petits outils pour dessiner avec des tracés au format SVG. */
private val cache = HashMap<String, Path>()

/** Chaque tracé n'est lu qu'une fois (le dessin est refait à chaque image). */
internal fun svg(d: String): Path = cache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Une seule décimale : évite l'écriture « 3.0E-7 » dans un tracé. */
internal fun tenth(v: Float): Float = (v * 10).toInt() / 10f
internal fun hex(rgb: Long) = Color(0xFF000000 or rgb)
internal fun DrawScope.fill(d: String, rgb: Long, alpha: Float = 1f) = drawPath(svg(d), hex(rgb), alpha)
internal fun DrawScope.line(d: String, rgb: Long, width: Float, alpha: Float = 1f) =
    drawPath(svg(d), hex(rgb), alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
internal fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, r: Float, rgb: Long, alpha: Float = 1f) =
    drawRoundRect(hex(rgb), Offset(x, y), Size(w, h), CornerRadius(r), alpha = alpha)
internal fun DrawScope.dot(x: Float, y: Float, r: Float, rgb: Long, alpha: Float = 1f) =
    drawCircle(hex(rgb), r, Offset(x, y), alpha)
