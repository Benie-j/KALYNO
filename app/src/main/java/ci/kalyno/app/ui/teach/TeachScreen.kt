package ci.kalyno.app.ui.teach

import ci.kalyno.app.ui.theme.KalynoCardBrush
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ci.kalyno.app.data.teach.TeachDebrief
import ci.kalyno.app.data.teach.TeachLesson
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText

/** « Explique à KALYNO » : plein écran par-dessus la leçon. Ferme tout (voix comprise) quand on en sort. */
@Composable
fun TeachScreen(lesson: TeachLesson, onClose: () -> Unit, vm: TeachViewModel = viewModel()) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var micDenied by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.start(lesson) else micDenied = true
    }
    fun begin() {
        micDenied = false
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (ok) vm.start(lesson) else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun close() {
        vm.reset()
        onClose()
    }

    // L'écran reste allumé pendant la conversation
    val view = LocalView.current
    val live = ui.phase is TeachPhase.Live || ui.phase is TeachPhase.Connecting
    DisposableEffect(live) {
        view.keepScreenOn = live
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { close() }

    Box(
        Modifier
            .fillMaxSize()
            .background(KalynoCardBrush)
            .statusBarsPadding()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Explique à KALYNO", color = KalynoText, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Fermer", color = KalynoBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { close() }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(lesson.title, color = KalynoMuted, fontSize = 13.sp, maxLines = 2)
            Spacer(Modifier.height(16.dp))

            when (val phase = ui.phase) {
                TeachPhase.Intro -> IntroPane(micDenied, onStart = ::begin)
                TeachPhase.Connecting -> StatusPane("KALYNO arrive…", "Connexion en cours")
                TeachPhase.Live -> LivePane(ui, onFinish = vm::finish)
                TeachPhase.Debriefing -> StatusPane("Je prépare ton bilan…", "Quelques secondes")
                is TeachPhase.Result -> ResultPane(phase.debrief, onRetry = { vm.reset() }, onClose = ::close)
                is TeachPhase.Failed -> FailedPane(
                    message = phase.message,
                    primaryLabel = when {
                        phase.canRetryDebrief -> "RÉESSAYER LE BILAN"
                        phase.retryable -> "RÉESSAYER"
                        else -> "FERMER"
                    },
                    onPrimary = when {
                        phase.canRetryDebrief -> vm::retryDebrief
                        phase.retryable -> ::begin
                        else -> ::close
                    }
                )
            }
        }
    }
}

@Composable
private fun IntroPane(micDenied: Boolean, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Si tu sais l'expliquer, tu l'as compris.", color = KalynoText, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "KALYNO joue un camarade qui n'a pas compris cette leçon. Il va te poser des questions et tu lui expliques avec tes mots, à voix haute. À la fin, tu as un bilan de ce qui est clair et de ce qu'il faut relire.",
            color = KalynoMuted, fontSize = 15.sp, lineHeight = 22.sp
        )
        Tip("Mets des écouteurs si tu peux : KALYNO t'entendra mieux.")
        Tip("Parle comme à un ami. Tu n'as pas besoin de réciter le cours.")
        Tip("La conversation dure 3 à 4 minutes, 5 minutes au maximum.")
        if (micDenied) {
            Text(
                "Le micro est nécessaire pour parler à KALYNO. Autorise-le dans les réglages du téléphone, puis réessaie.",
                color = KalynoAmberDeep, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        KalynoPrimaryButton(label = "COMMENCER", onClick = onStart)
    }
}

@Composable
private fun Tip(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KalynoBlueSoft).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = KalynoText, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun StatusPane(title: String, subtitle: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Orb(active = true, speaking = false)
        Spacer(Modifier.height(24.dp))
        Text(title, color = KalynoText, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(subtitle, color = KalynoMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LivePane(ui: TeachUiState, onFinish: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Orb(active = true, speaking = ui.kofiSpeaking)
        Spacer(Modifier.height(16.dp))
        Text(
            if (ui.kofiSpeaking) "KALYNO parle" else "KALYNO t'écoute, explique-lui",
            color = KalynoBlue, fontSize = 15.sp, fontWeight = FontWeight.Bold
        )
        Text(formatTime(ui.seconds), color = KalynoMuted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ui.kofiLine.isNotBlank()) Caption("KALYNO", ui.kofiLine, KalynoBlueSoft, KalynoText)
            if (ui.studentLine.isNotBlank()) Caption("Toi", ui.studentLine, KalynoCorrectSoft, KalynoCorrectText)
        }
        Spacer(Modifier.height(12.dp))
        KalynoPrimaryButton(label = "J'AI FINI · VOIR MON BILAN", onClick = onFinish)
    }
}

@Composable
private fun Caption(who: String, text: String, bg: Color, fg: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(14.dp)) {
        Text(who.uppercase(), color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(text, color = KalynoText, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun Orb(active: Boolean, speaking: Boolean) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (speaking) 700 else 1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val color = KalynoBlue
    Canvas(Modifier.size(150.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val base = size.minDimension * 0.26f
        val amp = if (active) size.minDimension * (if (speaking) 0.18f else 0.08f) else 0f
        drawCircle(color.copy(alpha = 0.10f), radius = base + amp * 1.6f * pulse, center = c)
        drawCircle(color.copy(alpha = 0.20f), radius = base + amp * pulse, center = c)
        drawCircle(color, radius = base, center = c)
    }
}

@Composable
private fun ResultPane(d: TeachDebrief, onRetry: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KalynoBlueSoft).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("${d.clarityScore} / 100", color = KalynoBlue, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Clarté de ton explication", color = KalynoMuted, fontSize = 13.sp)
        }
        if (d.summary.isNotBlank()) Text(d.summary, color = KalynoText, fontSize = 15.sp, lineHeight = 22.sp)
        if (d.notions.isNotEmpty()) {
            Section("Notions", KalynoText)
            d.notions.forEach { n ->
                val (label, fg, bg) = when (n.status) {
                    "maitrisee" -> Triple("Maîtrisée", KalynoCorrectText, KalynoCorrectSoft)
                    "partielle" -> Triple("À préciser", KalynoAmberDeep, KalynoAmberSoft)
                    else -> Triple("Pas abordée", KalynoMuted, KalynoBlueSoft)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, KalynoOutline, RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(n.name, color = KalynoText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        BulletSection("Bien expliqué", d.strengths)
        BulletSection("À préciser", d.gaps)
        BulletSection("À relire", d.toReview)
        Spacer(Modifier.height(4.dp))
        KalynoPrimaryButton(label = "REFAIRE UNE SESSION", onClick = onRetry)
        KalynoPrimaryButton(label = "FERMER", onClick = onClose, container = KalynoBlueSoft, content = KalynoBlue)
    }
}

@Composable
private fun Section(title: String, color: Color) {
    Text(title.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun BulletSection(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Section(title, KalynoMuted)
    items.forEach { Text("•  $it", color = KalynoText, fontSize = 13.sp, lineHeight = 18.sp) }
}

@Composable
private fun FailedPane(message: String, primaryLabel: String, onPrimary: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = KalynoText, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        KalynoPrimaryButton(label = primaryLabel, onClick = onPrimary)
    }
}

private fun formatTime(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
