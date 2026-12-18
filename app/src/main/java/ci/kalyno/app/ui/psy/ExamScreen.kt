package ci.kalyno.app.ui.psy

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import kotlinx.coroutines.delay

/** Tout ce dont l'écran a besoin : accès à Supabase, stockage local du compte actif, lecture du test. */
private class ExamEnv(context: Context) {
    val api = PsyApi(context)
    val storage = ExamPrefsStorage(context, api.userId().ifBlank { "local" })
    val repo = ExamRepository(api, storage) { System.currentTimeMillis() }
}

@Composable
private fun rememberExamEnv(): ExamEnv {
    val context = LocalContext.current.applicationContext
    return remember { ExamEnv(context) }
}

/**
 * Ligne d'accueil : n'apparaît que si la base propose un test (ou si un test est déjà commencé sur l'appareil).
 * Tant que le test est en brouillon, seuls les administrateurs le voient.
 */
@Composable
internal fun ConsistencyExamEntry(onClick: () -> Unit) {
    val env = rememberExamEnv()
    var session by remember { mutableStateOf<ExamSession?>(null) }
    LaunchedEffect(Unit) { session = runCatching { env.repo.open() }.getOrNull() }
    val s = session ?: return
    val state = remember(s) { s.tick() } // soumet automatiquement si l'échéance est passée pendant l'absence
    val definition = s.definition
    val detail = when {
        state == null -> "${definition.durationMinutes} min · ${definition.statements.size} affirmations Vrai/Faux"
        state.isSubmitted -> "Terminé · voir mon résultat"
        else -> "En cours · reprendre"
    }
    Text("TEST DE COHÉRENCE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
    Entry("clock", definition.title, detail, onClick)
}

@Composable
private fun AnswerButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.clip(shape)
            .background(if (selected) Petrol else Card)
            .border(1.dp, if (selected) Petrol else Line, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontWeight = FontWeight.SemiBold, color = if (selected) OnPetrol else Ink) }
}

/** Écran du test : charge la définition depuis la base (ou la copie locale), puis introduction, passation chronométrée et résultat. */
@Composable
internal fun ConsistencyExamScreen(onPage: (Int) -> Unit) {
    val env = rememberExamEnv()
    var attempt by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<ExamSession?>(null) }
    LaunchedEffect(attempt) {
        loaded = false
        session = runCatching { env.repo.open() }.getOrNull()
        loaded = true
    }
    val s = session
    when {
        !loaded -> Text("Chargement du test…", color = Dim)
        s == null -> {
            Text("Test de cohérence", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("Aucun test de cohérence n'est disponible pour le moment. Vérifie ta connexion puis réessaie.", color = Dim)
            KalynoPrimaryButton("Réessayer", onClick = { attempt++ }, container = Petrol, content = OnPetrol)
        }
        else -> ExamBody(s, onPage)
    }
}

/** Passation et résultat. onPage remet le défilement en haut à chaque étape (0 intro, 1 en cours, 2 résultat). */
@Composable
private fun ExamBody(session: ExamSession, onPage: (Int) -> Unit) {
    val definition = session.definition
    val statements = definition.statements
    var state by remember(session) { mutableStateOf(session.tick()) }
    var confirm by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = state?.isSubmitted == false

    // Chaque seconde : l'heure affichée et la vérification de l'échéance (soumission automatique à zéro).
    LaunchedEffect(session, running) {
        while (running) {
            now = System.currentTimeMillis()
            state = session.tick()
            delay(1000)
        }
    }

    val current = state
    val phase = if (current == null) 0 else if (current.isSubmitted) 2 else 1
    LaunchedEffect(phase) { onPage(phase) }

    Text(definition.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)

    when {
        current == null -> {
            Tile(modifier = Modifier.fillMaxWidth()) {
                if (definition.instructions.isNotBlank()) Text(definition.instructions, color = Ink)
                Text("Comment ça marche", fontWeight = FontWeight.SemiBold, color = Ink)
                Text("• ${statements.size} affirmations, à juger Vrai ou Faux.", color = Dim)
                Text("• Tu disposes de ${definition.durationMinutes} minutes. Le chronomètre continue même si tu fermes l'application.", color = Dim)
                Text("• Tes réponses sont enregistrées à chaque choix, même sans connexion.", color = Dim)
                Text("• À zéro, le test est soumis automatiquement.", color = Dim)
                Text("• Le test est VALIDÉ si toutes les affirmations ont une réponse et que le taux de cohérence atteint ${definition.passPercent} %.", color = Dim)
            }
            KalynoPrimaryButton("Commencer le test", onClick = { state = session.start() }, container = Petrol, content = OnPetrol)
        }

        !current.isSubmitted -> {
            val answered = current.answers.count { it != null }
            val remainingMs = current.clock.remainingMs(maxOf(now, current.lastSeenMs))
            val secondsLeft = ((remainingMs + 999) / 1000).toInt()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("$answered / ${statements.size} réponses", color = Dim)
                Text(clock(secondsLeft), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = if (secondsLeft < 300) KalynoDanger else Ink)
            }
            KalynoProgressBar(progress = answered.toFloat() / statements.size, color = Petrol, track = Line)
            statements.forEachIndexed { i, st ->
                val value = current.answers[i]
                Tile(modifier = Modifier.fillMaxWidth()) {
                    Text("${i + 1}. ${st.text}", color = Ink, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnswerButton("Vrai", value == true, Modifier.weight(1f)) { state = session.answer(i, if (value == true) null else true) ?: state }
                        AnswerButton("Faux", value == false, Modifier.weight(1f)) { state = session.answer(i, if (value == false) null else false) ?: state }
                    }
                }
            }
            KalynoPrimaryButton(
                "Soumettre mon test",
                onClick = { if (answered < statements.size) confirm = true else state = session.submit() ?: state },
                container = Petrol, content = OnPetrol
            )
            if (confirm) {
                AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Test incomplet") },
                    text = { Text("Il reste ${statements.size - answered} affirmation(s) sans réponse. Un test incomplet ne peut pas être validé. Soumettre quand même ?") },
                    confirmButton = { TextButton(onClick = { confirm = false; state = session.submit() ?: state }) { Text("Soumettre") } },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Continuer") } }
                )
            }
        }

        else -> {
            val result = remember(current.submittedAtMs) { definition.grade(current.answers) }
            val ok = result.status == ExamStatus.VALIDATED
            Tile(color = if (ok) KalynoCorrectSoft else KalynoDangerSoft, border = if (ok) KalynoCorrect else KalynoDanger, modifier = Modifier.fillMaxWidth()) {
                Text(result.status.label, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = if (ok) KalynoCorrect else KalynoDanger)
                Text("Taux de cohérence : ${result.ratePercent} %", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text("Seuil de validation : ${result.passPercent} %", color = Dim)
            }
            if (current.autoSubmitted) Text("Le temps était écoulé : ton test a été soumis automatiquement.", color = Ink)
            if (!result.complete) {
                Text("Test incomplet : ${result.total - result.answered} affirmation(s) sans réponse. Un test incomplet ne peut pas être validé.", color = Ink)
            }
            if (result.evaluation.contradictions.isEmpty()) {
                Text("Aucune contradiction détectée dans tes réponses.", color = Dim)
            } else {
                Text("CONTRADICTIONS (${result.evaluation.contradictions.size})", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                result.evaluation.contradictions.forEach { c ->
                    val numbers = c.statementIds.joinToString(" et ") { id -> "n° ${statements.indexOfFirst { it.id == id } + 1}" }
                    Tile(color = KalynoDangerSoft, border = KalynoDanger, modifier = Modifier.fillMaxWidth()) {
                        Text("Affirmations $numbers", fontWeight = FontWeight.SemiBold, color = Ink)
                        Text(c.explanation, color = Ink)
                    }
                }
            }
        }
    }
}
