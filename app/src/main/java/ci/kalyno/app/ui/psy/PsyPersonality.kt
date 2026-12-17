package ci.kalyno.app.ui.psy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberHaptic
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Questionnaire de personnalité : échelle de réponses, aucune bonne ou mauvaise réponse, ni chrono, ni note.
 * Les réponses sont envoyées à psy_personality_responses ; le bilan n'existe que si les questions portent une dimension.
 */
@Composable
internal fun PersonalityRunner(api: PsyApi, levelId: String, test: JSONObject, onPage: (Int) -> Unit) {
    val context = LocalContext.current.applicationContext
    val testId = test.getString("id")
    val drafts = remember { PsyDraftStore(context, api.userId()) }
    val haptic = rememberHaptic()

    var questions by remember { mutableStateOf<List<PersonalityQuestion>?>(null) }
    var failure by remember { mutableStateOf<PsyFailure?>(null) }
    var incomplete by remember { mutableStateOf(false) }
    var loadTry by remember { mutableIntStateOf(0) }
    var answers by remember { mutableStateOf<List<Int>>(emptyList()) }
    var started by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var attemptId by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var saveTry by remember { mutableIntStateOf(0) }
    /** "" = envoi en cours, "ok" = enregistré, sinon message d'échec. */
    var saveState by remember { mutableStateOf("") }

    LaunchedEffect(loadTry) {
        failure = null
        incomplete = false
        runCatching { api.list("psy_questions?test_id=eq.$testId&order=position,id") }
            .onSuccess { rows ->
                val parsed = rows.map { PsyQuestions.personality(it) }
                if (parsed.isEmpty() || parsed.any { it == null }) {
                    incomplete = true
                } else {
                    val list = parsed.filterNotNull()
                    answers = PsyScoring.restoreAnswers(drafts.load(testId), list)
                    questions = list
                }
            }
            .onFailure { failure = classifyFailure(it) }
    }

    failure?.let { problem ->
        Text(failureMessage(problem), color = Ink)
        KalynoPrimaryButton("Réessayer", onClick = { loadTry++ }, container = Petrol, content = OnPetrol)
        return
    }
    if (incomplete) {
        Text(test.getString("title"), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Ink)
        Tile(modifier = Modifier.fillMaxWidth()) {
            Text("Ce questionnaire n'est pas encore prêt", fontWeight = FontWeight.SemiBold, color = Ink)
            Text("Ses questions n'ont pas toutes une échelle de réponses. Il sera disponible dès qu'il sera complété.", color = Dim)
        }
        return
    }
    val list = questions
    if (list == null) {
        CircularProgressIndicator()
        return
    }

    val total = list.size
    val answered = answers.count { it >= 0 }

    if (finished) {
        Text("Questionnaire terminé", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        LaunchedEffect(attemptId, saveTry) {
            saveState = ""
            saveState = runCatching {
                api.savePersonality(
                    JSONObject()
                        .put("client_attempt_id", attemptId).put("test_id", testId)
                        .put("level_id", levelId).put("test_title", test.getString("title"))
                        .put("answers", JSONArray(answers))
                )
            }.fold({ "ok" }, { "Réponses gardées sur le téléphone, envoi à réessayer." })
        }
        val profile = PsyScoring.profile(list, answers)
        if (profile != null) {
            Text("Ton bilan descriptif", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
            profile.dimensions.forEachIndexed { n, d ->
                Column(Modifier.entrance(n)) {
                    Tile(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink)
                            KalynoPill(PsyScoring.intensityLabel(d.ratio), container = PetrolSoft, content = Petrol)
                        }
                        KalynoProgressBar(d.ratio, Modifier.fillMaxWidth(), color = Petrol, track = Line)
                    }
                }
            }
            Text(
                "Ce bilan décrit tes tendances du moment. Il n'y a ni bonne ni mauvaise réponse, et aucun résultat de réussite ou d'échec.",
                color = Dim, fontSize = 13.sp
            )
        } else {
            Tile(modifier = Modifier.fillMaxWidth()) {
                Text("Merci d'avoir répondu", fontWeight = FontWeight.SemiBold, color = Ink)
                Text("Ce questionnaire ne fournit pas de bilan : ses questions ne sont pas rattachées à des dimensions. Aucune note n'est calculée.", color = Dim)
            }
        }
        when (saveState) {
            "" -> Text("Enregistrement de tes réponses…", color = Dim, fontSize = 13.sp)
            "ok" -> Text("Tes réponses sont enregistrées sur ton compte.", color = Dim, fontSize = 13.sp)
            else -> {
                Text(saveState, color = Dim, fontSize = 13.sp)
                TextButton(onClick = { saveTry++ }) { Text("Réessayer l'envoi") }
            }
        }
        KalynoPrimaryButton("Revoir mes réponses", onClick = { attemptId = UUID.randomUUID().toString(); finished = false; started = true; index = 0; onPage(0) }, container = Petrol, content = OnPetrol)
        OutlinedButton(
            onClick = {
                drafts.clear(testId)
                attemptId = UUID.randomUUID().toString()
                answers = List(total) { -1 }
                finished = false; started = false; index = 0; onPage(0)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Recommencer") }
        return
    }

    if (!started) {
        Text(test.getString("title"), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KalynoPill("Questionnaire de personnalité", container = PetrolSoft, content = Petrol)
            KalynoPill("$total énoncés", container = PetrolSoft, content = Petrol)
        }
        Tile(modifier = Modifier.fillMaxWidth()) {
            test.text("instructions")?.let { Text(it, color = Ink) }
            Text("Il n'y a ni bonne ni mauvaise réponse et pas de chronomètre : réponds spontanément, comme tu agis d'habitude.", color = Dim)
            Text("Tes réponses sont enregistrées sur ton compte quand tu termines, et gardées sur ce téléphone en attendant.", color = Dim)
        }
        KalynoPrimaryButton(
            if (answered > 0) "Reprendre ($answered/$total)" else "Commencer",
            onClick = { index = answers.indexOfFirst { it < 0 }.coerceAtLeast(0); started = true; onPage(index) },
            container = Petrol, content = OnPetrol
        )
        return
    }

    val question = list[index]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Énoncé ${index + 1} sur $total", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink)
        Text("$answered répondu(s)", fontSize = 13.sp, color = Dim)
    }
    KalynoProgressBar(answered.toFloat() / total, Modifier.fillMaxWidth(), color = Petrol, track = Line)
    Text(question.prompt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
    question.scale.forEachIndexed { i, option ->
        val picked = answers.getOrElse(index) { -1 } == i
        Tile(
            color = if (picked) PetrolSoft else Card,
            modifier = Modifier.fillMaxWidth(),
            border = if (picked) Petrol else Line,
            onClick = {
                haptic()
                answers = answers.toMutableList().also { it[index] = i }
                drafts.save(testId, answers)
            }
        ) {
            Text(option.label, fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium, color = Ink)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { index--; onPage(index) }, enabled = index > 0, modifier = Modifier.weight(1f)) { Text("Précédent") }
        val last = index == total - 1
        Button(
            onClick = { if (last) { finished = true; onPage(-1) } else { index++; onPage(index) } },
            enabled = if (last) answered == total else answers.getOrElse(index) { -1 } >= 0,
            modifier = Modifier.weight(1f)
        ) { Text(if (last) "Terminer" else "Suivant") }
    }
    if (index == total - 1 && answered < total) Text("${total - answered} énoncé(s) sans réponse", color = Dim)
}
