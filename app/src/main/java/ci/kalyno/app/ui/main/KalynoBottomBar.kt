package ci.kalyno.app.ui.main

import ci.kalyno.app.ui.theme.KalynoCardBrush
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.onboarding.tourTarget
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoShadow

/** [badge] : compteur sur l'icône ; 0 = aucun badge, au-delà de 99 = « 99+ ». */
data class BottomBarItem(val icon: String, val label: String, val badge: Int = 0)

/**
 * Barre de navigation flottante : capsule blanche détachée du bas de l'écran.
 * L'onglet actif s'élargit en douceur, révèle son libellé et rebondit ; les autres restent
 * réduits à leur icône pour laisser respirer les six destinations.
 */
@Composable
fun KalynoBottomBar(
    items: List<BottomBarItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 12.dp,
                    shape = shape,
                    ambientColor = KalynoShadow,
                    spotColor = KalynoShadow
                )
                .clip(shape)
                .background(KalynoCardBrush)
                .border(1.dp, KalynoOutline, shape)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selected
                val weight by animateFloatAsState(
                    targetValue = if (isSelected) 2.6f else 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    label = "barWeight"
                )
                BarItem(
                    item = item,
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSelect(index)
                        }
                    },
                    modifier = Modifier.weight(weight).tourTarget("tab$index")
                )
            }
        }
    }
}

@Composable
private fun BarItem(
    item: BottomBarItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "barPress"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "barIconScale"
    )
    val container by animateColorAsState(
        targetValue = if (selected) KalynoBlueSoft else Color.Transparent,
        animationSpec = tween(durationMillis = 260),
        label = "barContainer"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) KalynoBlue else KalynoMuted,
        animationSpec = tween(durationMillis = 260),
        label = "barTint"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(22.dp))
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = if (item.badge > 0) "${item.label}, ${item.badge} disponibles" else item.label
            },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
            ) {
                Box {
                    KalynoSvgIcon(name = item.icon, size = 22.dp, tint = tint)
                    if (item.badge > 0) CountBadge(
                        count = item.badge,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-7).dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(220, delayMillis = 80)) + expandHorizontally(tween(300)),
                exit = fadeOut(tween(90)) + shrinkHorizontally(tween(220))
            ) {
                Row {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = item.label,
                        color = KalynoBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

/** Pastille de compteur (rouge, texte blanc) ; « 99+ » au-delà de 99. */
@Composable
internal fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
            .clip(CircleShape)
            .background(Color(0xFFE5484D))
            .border(1.5.dp, KalynoSurface, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}
