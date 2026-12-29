package ci.kalyno.app.ui.explorer

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONObject
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ci.kalyno.app.data.FigureImageLoader
import ci.kalyno.app.data.LearningFigure
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoThemeState

/** Figures d'un bloc de leçon, empilées sous le texte. N'affiche rien (pas même un espace) s'il n'y en a pas. */
@Composable
fun FigureStack(figures: List<LearningFigure>, modifier: Modifier = Modifier) {
    if (figures.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        figures.forEach { if (it.isVector) VectorFigure(it) else FigureImage(it) }
    }
}

// ---------------------------------------------------------------- Figures vectorielles (tracés du PDF)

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

/**
 * Figure vectorielle du cours : dessinée directement sur la page, avec l'encre du thème (ni cadre ni fond).
 * Sa largeur suit la taille du texte, pour que ses étiquettes restent à l'échelle des paragraphes.
 */
@Composable
private fun VectorFigure(figure: LearningFigure) {
    val drawing = remember(figure.id, figure.vectorSpec) { parseVectorDrawing(figure.vectorSpec) } ?: return
    val description = figure.description ?: "Figure du cours"
    val ink = KalynoText
    val letters = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SERIF }
    }
    val screen = LocalConfiguration.current
    val width = with(LocalDensity.current) {
        figureWidth(
            natural = ((drawing.w + 2f * drawing.pad) * FIGURE_SP_PER_POINT).sp.toDp().value,
            screenWidth = screen.screenWidthDp.toFloat()
        ).dp
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .widthIn(max = width)
                .heightIn(max = (screen.screenHeightDp * FIGURE_MAX_SCREEN_HEIGHT).dp)
                .fillMaxWidth()
                .aspectRatio(drawing.aspectRatio)
                .semantics { contentDescription = description }
        ) {
            val k = size.width / (drawing.w + 2f * drawing.pad)
            letters.color = ink.toArgb()
            withTransform({
                scale(k, k, pivot = Offset.Zero)
                translate(drawing.pad, drawing.pad)
            }) {
                drawing.paths.forEach { vp ->
                    if (vp.fill) drawPath(vp.path, ink.copy(alpha = 0.13f))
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
        figure.description?.let { FigureCaption(it) }
    }
}

@Composable
private fun FigureCaption(text: String) {
    Text(
        text = text,
        color = KalynoMuted,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontStyle = FontStyle.Italic,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

private sealed class FigureResult {
    object Loading : FigureResult()
    object Failed : FigureResult()
    class Ready(val bitmap: Bitmap) : FigureResult()
}

@Composable
private fun FigureImage(figure: LearningFigure) {
    val context = LocalContext.current.applicationContext
    var attempt by remember(figure.id) { mutableIntStateOf(0) }
    var enlarged by remember(figure.id) { mutableStateOf(false) }

    val result by produceState<FigureResult>(FigureResult.Loading, figure.id, attempt) {
        value = FigureResult.Loading
        val bitmap = FigureImageLoader.load(context, figure)
        value = if (bitmap != null) FigureResult.Ready(bitmap) else FigureResult.Failed
    }

    val description = figure.description ?: "Figure du cours"
    // Images de PDF noir sur blanc : en clair et sépia, le blanc se fond dans la page (mélange « multiply ») ;
    // en sombre on garde un papier blanc, sinon les traits noirs disparaîtraient.
    val dark = KalynoThemeState.isDark
    val backdrop = LocalFigureBackdrop.current ?: KalynoBackground
    val blend = if (dark) null else ColorFilter.tint(backdrop, BlendMode.Multiply)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * FIGURE_MAX_SCREEN_HEIGHT).dp
    val placeholder = Modifier
        .fillMaxWidth()
        .aspectRatio((figure.aspectRatio ?: 1.6f).coerceAtLeast(0.5f))

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (val state = result) {
            is FigureResult.Ready -> {
                // Une petite image n'est pas étirée au-delà de ce qui reste net.
                val sharpWidth = with(LocalDensity.current) { (state.bitmap.width * 2f).toDp() }
                Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = description,
                    contentScale = ContentScale.Fit,
                    colorFilter = blend,
                    modifier = Modifier
                        .widthIn(max = sharpWidth)
                        .heightIn(max = maxHeight)
                        .fillMaxWidth()
                        .aspectRatio(state.bitmap.width.toFloat() / state.bitmap.height)
                        .then(if (dark) Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White) else Modifier)
                        .clickable { enlarged = true }
                )
            }

            FigureResult.Loading -> Box(modifier = placeholder, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }

            FigureResult.Failed -> Box(
                modifier = placeholder.clickable { attempt++ },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Figure indisponible. Touche pour réessayer.",
                    color = KalynoMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        figure.description?.let { FigureCaption(it) }
    }

    val ready = result as? FigureResult.Ready
    if (enlarged && ready != null) {
        Dialog(
            onDismissRequest = { enlarged = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { enlarged = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = ready.bitmap.asImageBitmap(),
                    contentDescription = description,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                )
            }
        }
    }
}
