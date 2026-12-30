package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*

private const val STEPS = 4

/** Glissement court à l'arrivée de chaque étape, joué une seule fois. */
@Composable
fun Modifier.stepEnter(): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(280)) }
    return graphicsLayer {
        alpha = progress.value
        translationX = (1f - progress.value) * 32.dp.toPx()
    }
}

/** En-tête commun du parcours d'entrée : retour + avancement (classe, pseudo, défi, compte). */
@Composable
fun OnboardingHeader(step: Int, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("KALYNO", color = KalynoBlue, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            if (onBack != null) TextButton(onClick = onBack) { Text("Retour", color = KalynoMuted) }
        }
        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = "Étape $step sur $STEPS" },
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(STEPS) { i ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (i < step) KalynoBlue else KalynoOutline)
                )
            }
        }
    }
}

/** La « carte de candidat » : l'élève la voit se remplir avant d'entrer dans son espace. */
@Composable
fun CandidateCard(classLabel: String?, pseudo: String?, challengeResult: String? = null) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(KalynoSurface)
            .border(1.dp, KalynoOutline, shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "CARTE DE CANDIDAT", color = KalynoBlue, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp
        )
        CardLine("Nom", pseudo)
        CardLine("Examen", classLabel)
        CardLine("Test de départ", challengeResult)
    }
}

@Composable
private fun CardLine(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = KalynoMuted, style = MaterialTheme.typography.bodyMedium)
        Text(
            value ?: "· · ·",
            color = if (value == null) KalynoMuted else KalynoText,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
