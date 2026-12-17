package ci.kalyno.app.ui.psy

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import org.json.JSONObject

/**
 * Dessine le JSON `psy_figures.spec` : {v, w, h, shapes:[{t, fill?, ...}]}.
 * rect x,y,w,h · circle cx,cy,r · ellipse cx,cy,rx,ry · line x1,y1,x2,y2 · polygon/polyline points:[[x,y]]
 * path d:[["M",x,y],["L",x,y],["C",...],["Z"]] · text x,y,s,size · group shapes, rotate, flipX, cx, cy
 */
@Composable
internal fun PsyFigure(spec: JSONObject, modifier: Modifier) {
    val w = spec.optDouble("w", 100.0).toFloat()
    val h = spec.optDouble("h", 100.0).toFloat()
    Canvas(modifier.aspectRatio(w / h).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
        val k = size.width / w
        withTransform({ scale(k, k, pivot = Offset.Zero) }) {
            val frame = spec.optJSONArray("shapes")?.optJSONObject(0)
            if (frame?.optString("t") == "rect" && frame.optInt("x") == 10 && frame.optInt("w") == 80) {
                for (line in listOf(30f, 50f, 70f)) {
                    drawLine(Color(0xFFD5D9E6), Offset(line, 10f), Offset(line, 90f), 1f)
                    drawLine(Color(0xFFD5D9E6), Offset(10f, line), Offset(90f, line), 1f)
                }
            }
            shapes(spec)
        }
    }
}

private fun DrawScope.shapes(parent: JSONObject) {
    val list = parent.optJSONArray("shapes") ?: return
    for (s in list.objects()) {
        fun n(key: String) = s.optDouble(key, 0.0).toFloat()
        val path = Path()
        when (s.optString("t")) {
            "group" -> {
                val center = Offset(n("cx"), n("cy"))
                withTransform({
                    rotate(n("rotate"), center)
                    if (s.optBoolean("flipX")) scale(-1f, 1f, center)
                }) { shapes(s) }
                continue
            }
            "text" -> {
                drawIntoCanvas {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = s.optDouble("size", 14.0).toFloat()
                    it.nativeCanvas.drawText(s.optString("s"), n("x"), n("y"), paint)
                }
                continue
            }
            "rect" -> path.addRect(Rect(n("x"), n("y"), n("x") + n("w"), n("y") + n("h")))
            "circle" -> path.addOval(Rect(Offset(n("cx"), n("cy")), n("r")))
            "ellipse" -> path.addOval(Rect(n("cx") - n("rx"), n("cy") - n("ry"), n("cx") + n("rx"), n("cy") + n("ry")))
            "line" -> {
                path.moveTo(n("x1"), n("y1"))
                path.lineTo(n("x2"), n("y2"))
            }
            "polygon", "polyline" -> {
                val points = s.optJSONArray("points") ?: continue
                for (i in 0 until points.length()) {
                    val p = points.getJSONArray(i)
                    val x = p.getDouble(0).toFloat()
                    val y = p.getDouble(1).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (s.optString("t") == "polygon") path.close()
            }
            "path" -> {
                val d = s.optJSONArray("d") ?: continue
                for (i in 0 until d.length()) {
                    val g = d.getJSONArray(i)
                    fun v(j: Int) = g.optDouble(j).toFloat()
                    when (g.optString(0)) {
                        "M" -> path.moveTo(v(1), v(2))
                        "L" -> path.lineTo(v(1), v(2))
                        "C" -> path.cubicTo(v(1), v(2), v(3), v(4), v(5), v(6))
                        "Z" -> path.close()
                    }
                }
            }
        }
        val ink = Color(0xFF14213D)
        if (s.optBoolean("fill")) drawPath(path, ink)
        drawPath(path, ink, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
