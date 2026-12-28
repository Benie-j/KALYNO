package ci.kalyno.app.ui.components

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
 * Transition unique entre les pages : glissement visible accompagné d'un fondu.
 * [direction] : 1 pour avancer, -1 pour revenir.
 */
fun kalynoPageTransition(direction: Int = 1): ContentTransform =
    (fadeIn(tween(300, delayMillis = 60, easing = LinearOutSlowInEasing)) +
        slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 4 * direction }) togetherWith
        (fadeOut(tween(160)) +
            slideOutHorizontally(tween(380, easing = FastOutSlowInEasing)) { -it / 6 * direction })
