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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.theme.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningFigure
import ci.kalyno.app.data.dashboard.SupabaseHttp
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.MathText
import ci.kalyno.app.ui.exercises.GeneratedExercisesScreen
import ci.kalyno.app.ui.explorer.FigureStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Rubrique Exercices : les exercices habituels et les examens blancs publiés par l'admin. */
@Composable
fun ExercisesTab(levelId: String?) {
    var onglet by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = onglet) {
            listOf("Exercices", "Examen blanc").forEachIndexed { i, t ->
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
            message = "Aucun examen blanc publié pour le moment."
        }.onFailure { message = "Impossible de charger les sujets. Vérifie ta connexion." }
    }

    val sujet = liste.firstOrNull { it.getString("id") == ouvert }
    if (sujet != null) {
        BackHandler { ouvert = null }
        key(sujet.getString("id")) { Epreuve(sujet) { ouvert = null } }
    } else LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Examens blancs", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = KalynoText)
            Text("Entraîne-toi dans les conditions de l’examen.", fontSize = 14.sp, color = KalynoMuted)
        }
        if (liste.isEmpty()) item {
            Text(message, color = KalynoMuted)
            TextButton(onClick = { message = "Chargement…"; essai++ }) { Text("Actualiser") }
        }
        itemsIndexed(liste) { _, s ->
            val prefs = context.getSharedPreferences("concours_${s.getString("id")}", Context.MODE_PRIVATE)
            val action = when {
                prefs.getBoolean("rendu", false) -> "Voir ma copie"
                prefs.getLong("debut", 0L) > 0 -> "Reprendre"
                else -> "Ouvrir le sujet"
            }
            KalynoCard(Modifier.fillMaxWidth(), onClick = { ouvert = s.getString("id") }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KalynoPill("${s.getInt("duration_minutes")} min")
                    Text(s.getString("title"), fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = KalynoText)
                    Text("${s.getJSONArray("questions").length()} questions", fontSize = 13.sp, color = KalynoMuted)
                    Text("$action  →", fontWeight = FontWeight.Bold, color = KalynoBlue)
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

    // Copie restée entièrement vide : l'examen peut être repris à zéro.
    fun vide() = reponses.values.all { r -> r.all { it in "[]\"," || it.isWhitespace() } }
    fun recommencer() {
        prefs.edit().clear().apply()
        questions.indices.forEach { reponses[it] = ""; auto[it] = 0f }
        debut = 0L
        rendu = false
    }

    LaunchedEffect(debut, rendu) {
        while (debut > 0 && !rendu) {
            maintenant = System.currentTimeMillis()
            if (maintenant >= debut + duree) rendre()
            delay(1000)
        }
    }

    val total = questions.sumOf { it.getDouble("points") }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.fillMaxWidth().background(KalynoSurface).padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = onQuit, contentPadding = PaddingValues(0.dp)) { Text("←  Tous les sujets") }
            Text(sujet.getString("title"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = KalynoText)
            if (debut > 0 && !rendu) {
                val s = ((debut + duree - maintenant) / 1000).coerceAtLeast(0)
                val faites = reponses.values.count { r -> r.any { it !in "[]\"," } }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold, color = if (s < 600) KalynoDanger else KalynoBlue)
                    Text("$faites / ${questions.size} répondues", fontSize = 13.sp, color = KalynoMuted)
                }
                KalynoProgressBar(faites / questions.size.coerceAtLeast(1).toFloat(), Modifier.fillMaxWidth())
            }
            if (rendu) {
                val note = questions.indices.sumOf { i ->
                    val q = questions[i]
                    val attendu = grille(q.optJSONArray("expected"))
                    when {
                        attendu.isNotEmpty() -> corrigerTableau(attendu, grille(reponses[i]!!))
                            .points(q.getDouble("points"))
                        q.getString("type") == "redige" -> auto[i]!!.toDouble()
                        juste(q, reponses[i]!!) -> q.getDouble("points")
                        else -> 0.0
                    }
                }
                Text("Note : ${nombre(note)} / ${nombre(total)}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = KalynoGreen)
            }
        }
        if (debut == 0L) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                KalynoCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Avant de commencer", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = KalynoText)
                        Text("Durée : ${sujet.getInt("duration_minutes")} min", color = KalynoText)
                        Text("Barème : ${nombre(total)} points", color = KalynoText)
                        Text("Le chrono continue même si tu quittes l’écran.", color = KalynoMuted)
                    }
                }
                KalynoPrimaryButton("Commencer l’épreuve", {
                    maintenant = System.currentTimeMillis()
                    debut = maintenant
                    prefs.edit().putLong("debut", debut).apply()
                })
            }
            return@Column
        }
        if (rendu && vide()) Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            KalynoPrimaryButton("Recommencer l’examen", { recommencer() })
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(questions) { i, q ->
                val exercice = q.optString("exercise")
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (i == 0 || exercice != questions[i - 1].optString("exercise")) {
                        Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 16.dp),
                            Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(exercice.substringBefore(" ("), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = KalynoBlue)
                            if ("(" in exercice) KalynoPill(exercice.substringAfter("(").removeSuffix(")"))
                        }
                        val enonce = q.optString("statement")
                        val figure = q.optJSONObject("figure")
                        if (enonce.isNotBlank() || figure != null) Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KalynoBlueSoft).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (enonce.isNotBlank()) Texte(enonce)
                            figure?.let { FigureStack(listOf(LearningFigure(id = "cb_${id}_$i", vectorSpec = it.toString()))) }
                        }
                    }
                    Question(q, reponses[i]!!, rendu, auto[i]!!, { repondre(i, it) }) { p ->
                        auto[i] = p
                        prefs.edit().putFloat("p$i", p).apply()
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

private fun nombre(x: Double) = x.toString().removeSuffix(".0").replace('.', ',')

@Composable
private fun Question(
    q: JSONObject, reponse: String, rendu: Boolean, auto: Float,
    onReponse: (String) -> Unit, onAuto: (Float) -> Unit
) {
    val type = q.getString("type")
    val forme = RoundedCornerShape(14.dp)
    KalynoCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            KalynoPill("${nombre(q.getDouble("points"))} pt")
            Texte(q.getString("prompt"))
            if (type == "qcm") {
                val choix = q.getJSONArray("choices")
                repeat(choix.length()) { j ->
                    val c = choix.getString(j)
                    val choisi = reponse == c
                    Box {
                        Row(
                            Modifier.fillMaxWidth().clip(forme)
                                .background(if (choisi) KalynoBlueSoft else KalynoSurface)
                                .border(BorderStroke(if (choisi) 2.dp else 1.dp, if (choisi) KalynoBlue else KalynoOutline), forme)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = choisi, onClick = null, modifier = Modifier.padding(8.dp))
                            Box(Modifier.weight(1f)) { Texte(c) }
                        }
                        // Capte le toucher au-dessus des formules.
                        Box(Modifier.matchParentSize().clip(forme).clickable(enabled = !rendu) { onReponse(c) })
                    }
                }
            } else if (q.optBoolean("table")) TableauReponse(reponse, rendu, grille(q.optJSONArray("expected")), onReponse)
            else OutlinedTextField(
                value = reponse,
                onValueChange = onReponse,
                readOnly = rendu,
                shape = forme,
                label = { Text(if (type == "redige") "Ta résolution" else "Ta réponse") },
                minLines = if (type == "redige") 4 else 1,
                modifier = Modifier.fillMaxWidth()
            )
            val attendu = grille(q.optJSONArray("expected"))
            // Question laissée vide : ni note détaillée ni corrigé.
            val repondu = reponse.any { it !in "[]\"," && !it.isWhitespace() }
            if (rendu && !repondu) {
                Text("Aucune réponse : corrigé masqué", fontSize = 13.sp, color = KalynoMuted)
            } else if (rendu && attendu.isNotEmpty()) {
                val max = q.getDouble("points")
                val note = corrigerTableau(attendu, grille(reponse)).points(max)
                Text("${nombre(note)} / ${nombre(max)} pt", fontWeight = FontWeight.Bold,
                    color = if (note == max) KalynoGreen else KalynoDanger)
                Text("Tableau corrigé", fontWeight = FontWeight.Bold, color = KalynoGreen)
                // Première case : on n'affiche que le libellé principal.
                TableauReponse(
                    JSONArray(attendu.map { l -> JSONArray(listOf(l[0].substringBefore("|")) + l.drop(1)) }).toString(),
                    true, emptyList()
                ) {}
                if (q.optString("correction").isNotBlank()) Texte(q.getString("correction"))
            } else if (rendu) {
                val corrige = listOf(q.optString("answer").substringBefore("|"), q.optString("correction"))
                    .filter { it.isNotBlank() }.joinToString("\n")
                val bon = juste(q, reponse)
                if (type != "redige") Text(if (bon) "✓ Juste" else "✗ Faux", fontWeight = FontWeight.Bold,
                    color = if (bon) KalynoGreen else KalynoDanger)
                if (corrige.isNotBlank()) Column(
                    Modifier.fillMaxWidth().clip(forme).background(KalynoCorrectSoft).padding(12.dp)
                ) {
                    Text("Corrigé", fontWeight = FontWeight.Bold, color = KalynoGreen)
                    Texte(corrige)
                }
                if (type == "redige") {
                    Text("Note-toi :", fontSize = 13.sp, color = KalynoMuted)
                    val max = q.getDouble("points").toFloat()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0f, max / 2, max).forEach { p ->
                            FilterChip(selected = auto == p, onClick = { onAuto(p) }, label = { Text("${nombre(p.toDouble())} pt") })
                        }
                    }
                }
            }
        }
    }
}

/** Tableau libre : le candidat choisit lui-même lignes, colonnes et en-têtes. Enregistré en JSON. */
@Composable
private fun TableauReponse(
    valeur: String, rendu: Boolean, attendu: Grille, onChange: (String) -> Unit
) {
    val grille = grille(valeur).ifEmpty { List(3) { List(4) { "" } } }
    val correction = if (rendu && attendu.isNotEmpty()) corrigerTableau(attendu, grille) else null
    val colonnes = grille[0].size
    fun envoyer(g: List<List<String>>) = onChange(JSONArray(g.map { JSONArray(it) }).toString())

    Column(Modifier.horizontalScroll(rememberScrollState())) {
        grille.forEachIndexed { r, ligne ->
            Row {
                ligne.forEachIndexed { c, cellule ->
                    BasicTextField(
                        value = cellule,
                        onValueChange = { v ->
                            envoyer(grille.mapIndexed { i, l -> l.mapIndexed { j, x -> if (i == r && j == c) v else x } })
                        },
                        readOnly = rendu,
                        singleLine = true,
                        textStyle = TextStyle(color = KalynoText, fontSize = 15.sp,
                            fontWeight = if (c == 0) FontWeight.Bold else FontWeight.Normal),
                        cursorBrush = SolidColor(KalynoBlue),
                        modifier = Modifier.width(if (c == 0) 112.dp else 68.dp)
                            .background(when {
                                correction?.justes?.contains(r to c) == true -> KalynoCorrectSoft
                                correction?.fausses?.contains(r to c) == true -> KalynoDangerSoft
                                c == 0 -> KalynoBlueSoft
                                else -> KalynoSurface
                            })
                            .border(1.dp, KalynoOutline)
                            .padding(horizontal = 8.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
    if (!rendu) {
        Row {
            TextButton(onClick = { envoyer(grille + listOf(List(colonnes) { "" })) }) { Text("+ Ligne") }
            TextButton(onClick = { envoyer(grille.map { it + "" }) }) { Text("+ Colonne") }
        }
        // On ne retire que des cases vides, pour ne rien effacer par erreur.
        Row {
            TextButton(
                enabled = grille.size > 1 && grille.last().all { it.isBlank() },
                onClick = { envoyer(grille.dropLast(1)) }
            ) { Text("− Ligne") }
            TextButton(
                enabled = colonnes > 1 && grille.all { it.last().isBlank() },
                onClick = { envoyer(grille.map { it.dropLast(1) }) }
            ) { Text("− Colonne") }
        }
    }
}

private fun grille(a: JSONArray?): Grille = if (a == null) emptyList() else runCatching {
    List(a.length()) { i -> a.getJSONArray(i).let { l -> List(l.length()) { l.getString(it) } } }
}.getOrDefault(emptyList())

private fun grille(json: String): Grille = grille(runCatching { JSONArray(json) }.getOrNull())
