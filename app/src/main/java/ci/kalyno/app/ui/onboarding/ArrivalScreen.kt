package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*

/** Dernier écran avant l'espace : la carte est complète et reçoit son tampon. */
@Composable
fun ArrivalScreen(pseudo: String, classLabel: String?, challengeResult: String?, onEnter: () -> Unit) {
    // La préparation laisse aussi le temps de retrouver un compte existant
    var prepared by rememberSaveable { mutableStateOf(false) }
    if (!prepared) {
        PreparingScreen(classLabel = classLabel, onDone = { prepared = true })
        return
    }
    val stamp = remember { Animatable(1.6f) }
    LaunchedEffect(Unit) { stamp.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .stepEnter()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingHeader(step = 4)
        Spacer(Modifier.height(32.dp))
        Text(
            "Bienvenue chez toi, $pseudo.",
            color = KalynoText, fontSize = 24.sp, lineHeight = 30.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        CandidateCard(classLabel = classLabel, pseudo = pseudo, challengeResult = challengeResult)
        Spacer(Modifier.height(24.dp))
        Text(
            "INSCRIT ✓",
            color = KalynoBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp,
            modifier = Modifier
                .scale(stamp.value)
                .rotate(-8f)
                .border(3.dp, KalynoBlue, RoundedCornerShape(10.dp))
                .padding(horizontal = 18.dp, vertical = 8.dp)
        )
        Spacer(Modifier.height(40.dp))
        Button(
            onClick = onEnter,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = KalynoBlue, contentColor = Color.White)
        ) {
            Text("Entrer dans mon espace", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
