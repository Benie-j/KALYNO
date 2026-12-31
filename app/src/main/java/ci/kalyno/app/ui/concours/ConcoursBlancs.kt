package ci.kalyno.app.ui.concours

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.dashboard.SupabaseHttp
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.MathText
import ci.kalyno.app.ui.exercises.GeneratedExercisesScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Rubrique Exercices : les exercices habituels et les concours blancs publiés par l'admin. */
@Composable
fun ExercisesTab(levelId: String?) {
    var onglet by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = onglet) {
            listOf("Exercices", "Concours blanc").forEachIndexed { i, t ->
                Tab(selected = onglet == i, onClick = { onglet = i }, text = { Text(t) })
            }
        }
        if (onglet == 0) GeneratedExercisesScreen(levelId = levelId) else ConcoursList(levelId)
    }
}

private fun JSONArray.objets() = List(length()) { getJSONObject(it) }

@Composable
private fun Texte(t: String) = MathText(t, MaterialTheme.colorScheme.onBackground, 16.sp, 23.sp)

@Composable
private fun ConcoursList(levelId: String?) {
    val context = LocalContext.current
    val cache = remember { context.getSharedPreferences("concours_blancs", Context.MODE_PRIVATE) }
    val cle = "liste_$levelId"
    var liste by remember { mutableStateOf(JSONArray(cache.getString(cle, "[]")).objets()) }
    var message by remember { mutableStateOf("Chargement…") }
    var essai by remember { mutableStateOf(0) }
    var ouvert by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(essai) {
        runCatching {
            withContext(Dispatchers.IO) {
                val filtre = levelId?.let { "&or=(level_id.is.null,level_id.eq.${URLEncoder.encode(it, "UTF-8")})" }
                    ?: "&level_id=is.null"
                SupabaseHttp.get("concours_blancs?select=*&published=is.true&order=created_at.desc$filtre")
            }
        }.onSuccess {
            cache.edit().putString(cle, it).apply()
            liste = JSONArray(it).objets()
            message = "Aucun concours blanc publié pour le moment."
        }.onFailure { message = "Impossible de charger les sujets. Vérifie ta connexion." }
    }

    val sujet = liste.firstOrNull { it.getString("id") == ouvert }
    if (sujet != null) {
        BackHandler { ouvert = null }
        key(sujet.getString("id")) { Epreuve(sujet) { ouvert = null } }
    } else Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (liste.isEmpty()) {
            Text(message)
            TextButton(onClick = { message = "Chargement…"; essai++ }) { Text("Actualiser") }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(liste) { _, s ->
                KalynoCard(Modifier.fillMaxWidth(), onClick = { ouvert = s.getString("id") }) {
                    Text(s.getString("title"), fontWeight = FontWeight.Bold)
                    Text("${s.getInt("duration_minutes")} min, ${s.getJSONArray("questions").length()} questions")
                }
            }
        }
    }
}

private fun normaliser(s: String) = s.lowercase().replace(" ", "").replace(',', '.').replace('−', '-')

private fun juste(q: JSONObject, r: String) =
    r.isNotBlank() && q.optString("answer").split("|").any { normaliser(it) == normaliser(r) }

@Composable
private fun Epreuve(sujet: JSONObject, onQuit: () -> Unit) {
    val context = LocalContext.current
    val id = sujet.getString("id")
    val prefs = remember { context.getSharedPreferences("concours_$id", Context.MODE_PRIVATE) }
    val questions = remember { sujet.getJSONArray("questions").objets() }
    val duree = sujet.getInt("duration_minutes") * 60_000L
    var debut by remember { mutableStateOf(prefs.getLong("debut", 0L)) }
    var rendu by remember { mutableStateOf(prefs.getBoolean("rendu", false)) }
    var maintenant by remember { mutableStateOf(System.currentTimeMillis()) }
    var confirmer by remember { mutableStateOf(false) }
    val reponses = remember { mutableStateMapOf<Int, String>().apply { questions.indices.forEach { put(it, prefs.getString("r$it", "")!!) } } }
    val auto = remember { mutableStateMapOf<Int, Float>().apply { questions.indices.forEach { put(it, prefs.getFloat("p$it", 0f)) } } }

    fun rendre() { rendu = true; prefs.edit().putBoolean("rendu", true).apply() }
    fun repondre(i: Int, v: String) { reponses[i] = v; prefs.edit().putString("r$i", v).apply() }

    LaunchedEffect(debut, rendu) {
        while (debut > 0 && !rendu) {
            maintenant = System.currentTimeMillis()
            if (maintenant >= debut + duree) rendre()
            delay(1000)
        }
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        TextButton(onClick = onQuit) { Text("Tous les sujets") }
        Text(sujet.getString("title"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (debut == 0L) {
            Text("Durée : ${sujet.getInt("duration_minutes")} min. Le chrono continue même si tu quittes l’écran.", Modifier.padding(vertical = 12.dp))
            KalynoPrimaryButton("Commencer l’épreuve", {
                maintenant = System.currentTimeMillis()
                debut = maintenant
                prefs.edit().putLong("debut", debut).apply()
            })
            return@Column
        }
        if (rendu) {
            val note = questions.indices.sumOf { i ->
                val q = questions[i]
                when {
                    q.getString("type") == "redige" -> auto[i]!!.toDouble()
                    juste(q, reponses[i]!!) -> q.getDouble("points")
                    else -> 0.0
                }
            }
            val total = questions.sumOf { it.getDouble("points") }
            Text("Note : $note / $total", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        } else {
            val s = ((debut + duree - maintenant) / 1000).coerceAtLeast(0)
            Text("Temps restant : %d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(questions) { i, q ->
                val exercice = q.optString("exercise")
                if (i == 0 || exercice != questions[i - 1].optString("exercise")) {
                    Text(exercice, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (q.optString("statement").isNotBlank()) Texte(q.getString("statement"))
                }
                KalynoCard(Modifier.fillMaxWidth()) {
                    Texte(q.getString("prompt"))
                    Text("${q.getDouble("points")} pt", fontSize = 12.sp)
                    val type = q.getString("type")
                    if (type == "qcm") {
                        val choix = q.getJSONArray("choices")
                        repeat(choix.length()) { j ->
                            val c = choix.getString(j)
                            Row {
                                RadioButton(selected = reponses[i] == c, enabled = !rendu, onClick = { repondre(i, c) })
                                Box(Modifier.weight(1f).padding(top = 12.dp)) { Texte(c) }
                            }
                        }
                    } else OutlinedTextField(
                        value = reponses[i]!!,
                        onValueChange = { repondre(i, it) },
                        readOnly = rendu,
                        label = { Text(if (type == "redige") "Ta résolution" else "Ta réponse") },
                        minLines = if (type == "redige") 5 else 1,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (rendu) {
                        Text("Corrigé", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                        Texte(listOf(q.optString("answer").substringBefore("|"), q.optString("correction")).filter { it.isNotBlank() }.joinToString("\n"))
                        if (type == "redige") {
                            val max = q.getDouble("points").toFloat()
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0f, max / 2, max).forEach { p ->
                                    FilterChip(selected = auto[i] == p, onClick = { auto[i] = p; prefs.edit().putFloat("p$i", p).apply() }, label = { Text("$p pt") })
                                }
                            }
                        } else Text(if (juste(q, reponses[i]!!)) "Juste" else "Faux")
                    }
                }
            }
            if (!rendu) item { KalynoPrimaryButton("Rendre ma copie", { confirmer = true }) }
        }
    }
    if (confirmer) AlertDialog(
        onDismissRequest = { confirmer = false },
        title = { Text("Rendre ta copie ?") },
        text = { Text("Tes réponses ne pourront plus être modifiées.") },
        confirmButton = { TextButton(onClick = { confirmer = false; rendre() }) { Text("Rendre") } },
        dismissButton = { TextButton(onClick = { confirmer = false }) { Text("Continuer") } }
    )
}
