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
 * Transition unique entre les pages : fondu doux et très léger glissement.
 * [direction] : 1 pour avancer, -1 pour revenir.
 */
fun kalynoPageTransition(direction: Int = 1): ContentTransform =
    (fadeIn(tween(280, delayMillis = 60, easing = LinearOutSlowInEasing)) +
        slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 20 * direction }) togetherWith
        (fadeOut(tween(120)) +
            slideOutHorizontally(tween(340, easing = FastOutSlowInEasing)) { -it / 30 * direction })
