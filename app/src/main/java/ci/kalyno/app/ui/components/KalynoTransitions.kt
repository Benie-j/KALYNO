package ci.kalyno.app.ui.components

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Transition unique entre les pages : fondu doux et très léger glissement.
 * [direction] : 1 pour avancer, -1 pour revenir.
 */
fun kalynoPageTransition(direction: Int = 1): ContentTransform =
    (fadeIn(tween(280, delayMillis = 60, easing = LinearOutSlowInEasing)) +
        slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 20 * direction }) togetherWith
        (fadeOut(tween(120)) +
            slideOutHorizontally(tween(340, easing = FastOutSlowInEasing)) { -it / 30 * direction })

/** Apparition douce d'un écran : rejouée à chaque changement de [screen], sans recréer le contenu. */
@Composable
fun KalynoScreenFade(screen: String, content: @Composable () -> Unit) {
    val progress = remember(screen) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(320, easing = LinearOutSlowInEasing)) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = progress.value
                translationY = (1f - progress.value) * 12.dp.toPx()
            }
    ) { content() }
}
