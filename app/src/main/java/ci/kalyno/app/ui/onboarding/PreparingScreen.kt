package ci.kalyno.app.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import ci.kalyno.app.data.ContentProgress
import ci.kalyno.app.data.ContentSync
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*
import kotlinx.coroutines.delay

/** 3 étapes × (mouvement + pause) = 8,1 s. */
private const val MOVE_MS = 900
private const val HOLD_MS = 1_800L

/** Courte mise en scène entre l'inscription et l'espace : le bureau se construit pièce par pièce. */
@Composable
fun PreparingScreen(classLabel: String?, onDone: () -> Unit) {
    val messages = listOf(
        "On note ton choix" + (classLabel?.let { " : $it" } ?: ""),
        "On prépare ton programme",
        "On ouvre ton espace"
    )
    val progress = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    var step by remember { mutableStateOf(0) }
    val done by rememberUpdatedState(onDone)
    val context = LocalContext.current
    val download by ContentProgress.value.collectAsState()
    var loaded by remember { mutableStateOf(false) }
    var animated by remember { mutableStateOf(false) }

    // Vrai téléchargement ; réseau lent : on n'attend pas plus de 30 s, il continue en arrière-plan
    LaunchedEffect(Unit) {
        withTimeoutOrNull(30_000L) { ContentSync.start(context)?.join() }
        loaded = true
    }
    LaunchedEffect(loaded, animated) { if (loaded && animated) done() }

    LaunchedEffect(Unit) {
        bar.animateTo(1f, tween((MOVE_MS + HOLD_MS.toInt()) * messages.size, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        for (i in messages.indices) {
            step = i
            progress.animateTo(i + 1f, tween(MOVE_MS, easing = FastOutSlowInEasing))
            delay(HOLD_MS)
        }
        animated = true
    }

    val teal = KalynoBlue
    val line = KalynoOutline

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WorkspaceBuilding(
            seconds = bar.value * (MOVE_MS + HOLD_MS) * messages.size / 1_000f,
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).aspectRatio(380f / 300f)
        )

        Spacer(Modifier.height(32.dp))
        Text(
            "On prépare ton espace",
            color = KalynoText, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(messages[step], color = KalynoMuted, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        // Montre que l'écran avance, même entre deux mouvements
        Box(Modifier.width(180.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(if (loaded) bar.value else minOf(bar.value, download)).background(teal))
        }
    }
}
