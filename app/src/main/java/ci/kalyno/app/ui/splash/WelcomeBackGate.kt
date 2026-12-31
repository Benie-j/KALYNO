package ci.kalyno.app.ui.splash

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.R
import ci.kalyno.app.data.AppPrefs
import ci.kalyno.app.data.ContentProgress
import ci.kalyno.app.data.ContentSync
import ci.kalyno.app.data.auth.AuthStore
import ci.kalyno.app.data.net.ConnectivityMonitor
import ci.kalyno.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private const val MIN_SHOWN_MS = 900L
private const val CHECK_MAX_MS = 5_000L
private const val DOWNLOAD_MAX_MS = 20_000L
private const val ERROR_SHOWN_MS = 2_000L

/** Une seule fois par lancement : pas au simple retour depuis l'arrière-plan. */
private var passed = false

/** Élève déjà inscrit : cherche les nouveautés et les télécharge avant d'ouvrir les onglets. */
@Composable
fun WelcomeBackGate(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    var open by remember {
        mutableStateOf(passed || AppPrefs(context).level == null || !AuthStore(context).isSignedIn())
            .also { if (it.value) passed = true }
    }
    var error by remember { mutableStateOf("") }

    if (!open) {
        LaunchedEffect(Unit) {
            val job = ContentSync.start(context)
            var done = false
            val waiter = launch { job?.join(); done = true }
            delay(MIN_SHOWN_MS)
            var elapsed = MIN_SHOWN_MS
            // Réseau lent : on ouvre quand même, le téléchargement continue en arrière-plan
            while (!done && ConnectivityMonitor.isOnline(context)) {
                val limit = if (ContentProgress.value.value > 0f) DOWNLOAD_MAX_MS else CHECK_MAX_MS
                if (elapsed >= limit) break
                delay(100)
                elapsed += 100
            }
            waiter.cancel() // arrête seulement l'attente, pas le téléchargement
            // Problème de connexion : on le dit brièvement, puis on ouvre
            val online = ConnectivityMonitor.isOnline(context)
            if (!online || !done) {
                error = if (online) "Connexion lente" else "Erreur réseau. Vérifie ta connexion."
                delay(ERROR_SHOWN_MS)
            }
            passed = true
            open = true
        }
    }

    Crossfade(targetState = open, animationSpec = tween(450), label = "reouverture") {
        if (it) content() else WelcomeBackScreen(error)
    }
}

@Composable
private fun WelcomeBackScreen(error: String) {
    val dots = listOf(KalynoBlue, KalynoLightBlue, KalynoGreen)
    val angle by rememberInfiniteTransition(label = "orbite").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "angle"
    )

    Column(
        modifier = Modifier.fillMaxSize().background(KalynoBackground).safeDrawingPadding(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val orbit = 54.dp.toPx()
                dots.forEachIndexed { i, color ->
                    val a = Math.toRadians((angle + i * 120f).toDouble())
                    drawCircle(
                        color = color,
                        radius = (8 - i).dp.toPx(),
                        center = center + Offset((cos(a) * orbit).toFloat(), (sin(a) * orbit).toFloat())
                    )
                }
            }
            Image(painterResource(R.drawable.ic_kalyno_book), contentDescription = null, Modifier.size(72.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("KALYNO", color = KalynoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        // Vide tant que tout va bien ; la ligne reste réservée pour que rien ne saute
        Text(error, color = KalynoMuted, fontSize = 14.sp)
    }
}
