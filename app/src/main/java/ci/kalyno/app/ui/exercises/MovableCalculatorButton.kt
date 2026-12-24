package ci.kalyno.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoBlue
import kotlin.math.roundToInt

/**
 * Bouton flottant de la calculatrice : reste en place quand la page défile et se fait glisser au doigt.
 * [x] et [y] sont des parts (0..1) de l'espace libre : le bouton reste visible quand le clavier s'ouvre.
 */
@Composable
internal fun MovableCalculatorButton(
    x: Float,
    y: Float,
    onMove: (Float, Float) -> Unit,
    onClick: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(8.dp)
    ) {
        val size = 56.dp
        val freeX = with(LocalDensity.current) { (maxWidth - size).toPx() }.coerceAtLeast(1f)
        val freeY = with(LocalDensity.current) { (maxHeight - size).toPx() }.coerceAtLeast(1f)
        val position by rememberUpdatedState(x to y)
        val move by rememberUpdatedState(onMove)

        Box(
            modifier = Modifier
                .offset { IntOffset((position.first * freeX).roundToInt(), (position.second * freeY).roundToInt()) }
                .size(size)
                .shadow(8.dp, CircleShape)
                .background(KalynoBlue, CircleShape)
                .pointerInput(freeX, freeY) {
                    var currentX = 0f
                    var currentY = 0f
                    detectDragGestures(
                        onDragStart = {
                            currentX = position.first
                            currentY = position.second
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            currentX = (currentX + amount.x / freeX).coerceIn(0f, 1f)
                            currentY = (currentY + amount.y / freeY).coerceIn(0f, 1f)
                            move(currentX, currentY)
                        }
                    )
                }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            KalynoSvgIcon(name = "calculator", size = 28.dp, tint = Color.White, contentDescription = "Calculatrice")
        }
    }
}
