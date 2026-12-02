from pathlib import Path

CHEMIN = Path("app/src/main/java/ci/kalyno/app/ui/explorer/FigureViews.kt")
s = CHEMIN.read_text(encoding="utf-8")

if "VectorFigure(" in s:
    raise SystemExit("Étape 3 déjà appliquée : rien à faire.")

def remplacer(texte, ancien, nouveau, nom):
    if texte.count(ancien) != 1:
        raise SystemExit(f"STOP ({nom}) : code attendu introuvable ou en double. Rien n'a été modifié.")
    return texte.replace(ancien, nouveau)

# 1) Imports
s = remplacer(s, "import android.graphics.Bitmap\n",
"""import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONObject
""", "imports android")
s = remplacer(s, "import androidx.compose.foundation.Image\n",
"""import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
""", "imports foundation")
s = remplacer(s, "import androidx.compose.ui.graphics.asImageBitmap\n",
"""import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
""", "imports compose")

# 2) FigureStack : image OU tracé vectoriel (les repères [[figure:id]] passent aussi par ici)
s = remplacer(s, "        figures.forEach { FigureImage(it) }\n",
              "        figures.forEach { if (it.isVector) VectorFigure(it) else FigureImage(it) }\n", "FigureStack")

# 3) Dessin des figures vectorielles
s = remplacer(s, "private sealed class FigureResult {", '''// ---------------------------------------------------------------- Figures vectorielles (tracés du PDF)

private class VectorPath(val path: Path, val stroke: Boolean, val fill: Boolean)
private class VectorText(val x: Float, val y: Float, val s: String, val size: Float)

/** Tracé prêt à dessiner. [pad] = marge ajoutée autour du tracé pour les lettres posées hors des lignes (sommets étiquetés). */
private class VectorDrawing(
    val w: Float,
    val h: Float,
    val pad: Float,
    val paths: List<VectorPath>,
    val texts: List<VectorText>
) {
    val aspectRatio: Float get() = (w + 2f * pad) / (h + 2f * pad)
}

/**
 * Lit le JSON `{v:1, w, h, shapes:[{t:"path", d:[["M",x,y],["L",x,y],["C",...],["Z"]], stroke, fill}], texts:[{x,y,s,size}], pad}`.
 * Renvoie null si le tracé est illisible : on n'affiche alors rien plutôt qu'une case cassée.
 */
private fun parseVectorDrawing(json: String?): VectorDrawing? {
    if (json.isNullOrBlank()) return null
    return try {
        val root = JSONObject(json)
        val w = root.optDouble("w", 0.0).toFloat()
        val h = root.optDouble("h", 0.0).toFloat()
        if (w <= 0f || h <= 0f) return null
        val shapes = root.optJSONArray("shapes") ?: return null
        val paths = ArrayList<VectorPath>()
        for (i in 0 until shapes.length()) {
            val shape = shapes.optJSONObject(i) ?: continue
            if (shape.optString("t") != "path") continue
            val segments = shape.optJSONArray("d") ?: continue
            val path = Path()
            for (j in 0 until segments.length()) {
                val seg = segments.optJSONArray(j) ?: continue
                fun n(k: Int) = seg.optDouble(k).toFloat()
                when (seg.optString(0)) {
                    "M" -> path.moveTo(n(1), n(2))
                    "L" -> path.lineTo(n(1), n(2))
                    "C" -> path.cubicTo(n(1), n(2), n(3), n(4), n(5), n(6))
                    "Z" -> path.close()
                }
            }
            paths += VectorPath(path, shape.optBoolean("stroke", true), shape.optBoolean("fill", false))
        }
        if (paths.isEmpty()) return null
        val texts = ArrayList<VectorText>()
        val rawTexts = root.optJSONArray("texts")
        if (rawTexts != null) for (i in 0 until rawTexts.length()) {
            val t = rawTexts.optJSONObject(i) ?: continue
            val label = t.optString("s")
            if (label.isBlank()) continue
            texts += VectorText(t.optDouble("x").toFloat(), t.optDouble("y").toFloat(), label, t.optDouble("size", 11.0).toFloat())
        }
        VectorDrawing(w, h, root.optDouble("pad", 0.0).toFloat().coerceAtLeast(0f), paths, texts)
    } catch (e: Exception) {
        null
    }
}

/** Figure vectorielle du cours : mêmes cadre et fond blanc fixe que les images (les PDF sont noir sur blanc). */
@Composable
private fun VectorFigure(figure: LearningFigure) {
    val drawing = remember(figure.id, figure.vectorSpec) { parseVectorDrawing(figure.vectorSpec) } ?: return
    val description = figure.description ?: "Figure du cours"
    val shape = RoundedCornerShape(14.dp)
    val ink = Color(0xFF111827)
    val letters = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(17, 24, 39)
            typeface = Typeface.SERIF
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color.White)
                .border(1.dp, KalynoOutline, shape)
                .aspectRatio(drawing.aspectRatio.coerceIn(0.5f, 3f))
                .semantics { contentDescription = description }
        ) {
            val k = size.width / (drawing.w + 2f * drawing.pad)
            withTransform({
                scale(k, k, pivot = Offset.Zero)
                translate(drawing.pad, drawing.pad)
            }) {
                drawing.paths.forEach { vp ->
                    if (vp.fill) drawPath(vp.path, Color(0x22000000))
                    if (vp.stroke) drawPath(
                        vp.path,
                        ink,
                        style = Stroke(width = 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                drawIntoCanvas { canvas ->
                    drawing.texts.forEach { t ->
                        letters.textSize = t.size
                        canvas.nativeCanvas.drawText(t.s, t.x, t.y, letters)
                    }
                }
            }
        }
        figure.description?.let {
            Text(text = it, color = KalynoMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

private sealed class FigureResult {''', "VectorFigure")

CHEMIN.write_text(s, encoding="utf-8")
print("Étape 3 appliquée : les figures vectorielles se dessinent (tracés + lettres).")
