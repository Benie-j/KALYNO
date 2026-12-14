package ci.kalyno.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.dashboard.SessionBudget
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft

private val Ink = Color(0xFF14213D)

/**
 * « Combien de temps as-tu ? » : 5, 10 ou 20 minutes. Une session courte et certaine vaut mieux qu'une longue
 * qu'on repousse. [onDark] : version pour un fond sombre (carte héros) ; sinon pour une carte claire.
 */
@Composable
fun SessionLengthPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false
) {
    val haptic = rememberHaptic()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SessionBudget.OPTIONS.forEach { minutes ->
            val active = minutes == selected
            val background = when {
                onDark && active -> Color.White
                onDark -> Color.White.copy(alpha = 0.18f)
                active -> KalynoBlue
                else -> KalynoBlueSoft
            }
            val content = when {
                onDark && active -> Ink
                onDark -> Color.White
                active -> Color.White
                else -> KalynoBlue
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(background)
                    .semantics { role = Role.RadioButton }
                    .clickable {
                        haptic()
                        onSelect(minutes)
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$minutes min",
                    color = content,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
