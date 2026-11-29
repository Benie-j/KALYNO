package ci.kalyno.app.ui.explorer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.asImageBitmap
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
import ci.kalyno.app.ui.theme.KalynoOutline

/** Figures d'un bloc de leçon, empilées sous le texte. N'affiche rien (pas même un espace) s'il n'y en a pas. */
@Composable
fun FigureStack(figures: List<LearningFigure>, modifier: Modifier = Modifier) {
    if (figures.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        figures.forEach { FigureImage(it) }
    }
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

    val shape = RoundedCornerShape(14.dp)
    val description = figure.description ?: "Figure du cours"
    // Les figures viennent de PDF noir sur blanc : fond blanc fixe, même en mode sombre
    val frame = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(Color.White)
        .border(1.dp, KalynoOutline, shape)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (val state = result) {
            is FigureResult.Ready -> Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.FillWidth,
                modifier = frame.clickable { enlarged = true }
            )

            FigureResult.Loading -> Box(
                modifier = frame.aspectRatio((figure.aspectRatio ?: 1.6f).coerceIn(0.5f, 3f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }

            FigureResult.Failed -> Box(
                modifier = frame
                    .aspectRatio((figure.aspectRatio ?: 1.6f).coerceIn(0.5f, 3f))
                    .clickable { attempt++ },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Figure indisponible. Touche pour réessayer.",
                    color = Color(0xFF64748B),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        figure.description?.let {
            Text(text = it, color = KalynoMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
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
