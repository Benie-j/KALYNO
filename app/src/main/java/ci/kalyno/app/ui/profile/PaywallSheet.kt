package ci.kalyno.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*
import ci.kalyno.app.data.pay.PayApi
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Encre = Color(0xFF14213D)
private val Soleil = Color(0xFFF77F00)

private fun money(v: Int) = "%,d".format(v).replace(',', ' ').replace('.', ' ')

/** Feuille d'offres. Noms, prix et crédit viennent du serveur. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallSheet(
    plans: JSONArray,
    currentName: String,
    onDismiss: () -> Unit,
    title: String = "Va plus loin avec KALYNO",
    subtitle: String = "Plus de corrections, plus d'explications, plus d'oral.",
    dismissLabel: String = "Plus tard"
) {
    val items = (0 until plans.length()).map { plans.getJSONObject(it) }
    if (items.isEmpty()) return
    var selected by remember {
        // Présélection : la première formule au-dessus de la formule actuelle.
        val current = items.indexOfFirst { it.optString("name") == currentName }
        mutableStateOf((current + 1).coerceIn(0, items.lastIndex))
    }
    val plan = items[selected]
    val price = plan.optInt("price")
    val isCurrent = plan.optString("name") == currentName
    val short = { p: JSONObject -> p.optString("name").removePrefix("KALYNO ") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KalynoBackground
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(title, color = KalynoText, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = KalynoMuted, fontSize = 14.sp)

                // Une ligne par critère ; on touche le nom d'une formule pour la choisir.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KalynoSurface)
                        .border(1.dp, KalynoOutline, RoundedCornerShape(20.dp)).padding(horizontal = 10.dp)
                ) {
                    CompareRow("", items, selected) { i, p ->
                        Text(
                            short(p), color = if (i == selected) Soleil else KalynoText, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                                .selectable(selected = i == selected, role = Role.RadioButton) { selected = i }
                                .padding(vertical = 8.dp)
                        )
                    }
                    CompareRow("Prix, 30 jours", items, selected) { _, p -> Cell("${money(p.optInt("price"))} F", true) }
                    CompareRow("Leçons et QCM", items, selected) { _, _ ->
                        Icon(Icons.Rounded.Check, contentDescription = "Inclus", tint = Soleil, modifier = Modifier.size(20.dp))
                    }
                    CompareRow("Crédit IA", items, selected) { _, p -> Cell("${money(p.optInt("budget"))} F") }
                    // Estimations : environ 83 F la séance orale, 0,13 F la réponse corrigée.
                    CompareRow("Séances orales, environ", items, selected) { _, p -> Cell("${p.optInt("budget") / 83}") }
                    CompareRow("ou réponses corrigées, environ", items, selected) { _, p ->
                        Cell(money((p.optInt("budget") / 0.13).toInt() / 1000 * 1000))
                    }
                    CompareRow("Crédit épuisé", items, selected, last = true) { _, p ->
                        Cell(if (p.optInt("price") == 0) "Attendre le mois suivant" else "Attendre la fin des 30 jours")
                    }
                }
                Text(
                    "Oral et écrit puisent dans le même crédit. La durée d'une séance change sa consommation.",
                    color = KalynoMuted, fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            val context = LocalContext.current
            val uri = LocalUriHandler.current
            val scope = rememberCoroutineScope()
            var method by remember { mutableStateOf("wave") }
            var busy by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf<String?>(null) }
            // Au retour de l'application de paiement, le serveur vérifie chez Jèko.
            LifecycleResumeEffect(Unit) {
                val job = scope.launch {
                    PayApi.call(context, JSONObject().put("action", "check")).onSuccess {
                        if (it.optBoolean("paid")) message = "Paiement reçu. Ta formule est active."
                    }
                }
                onPauseOrDispose { job.cancel() }
            }
            val payable = price > 0 && !isCurrent
            if (payable) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("wave" to "Wave", "orange" to "Orange", "mtn" to "MTN", "moov" to "Moov", "djamo" to "Djamo")
                    .forEach { (code, label) ->
                        FilterChip(selected = method == code, onClick = { method = code }, label = { Text(label) })
                    }
            }
            message?.let {
                Text(it, color = KalynoText, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        val body = JSONObject().put("action", "create")
                            .put("plan", plan.optString("name")).put("method", method)
                        PayApi.call(context, body)
                            .onSuccess { uri.openUri(it.getString("url")) }
                            .onFailure { message = it.message }
                        busy = false
                    }
                },
                enabled = payable && !busy,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text(
                    when {
                        isCurrent -> "Ta formule actuelle"
                        price == 0 -> "Formule gratuite"
                        busy -> "Ouverture du paiement…"
                        else -> "Payer ${money(price)} F"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(dismissLabel, color = KalynoMuted)
            }
        }
    }
}

@Composable
private fun CompareRow(
    label: String,
    items: List<JSONObject>,
    selected: Int,
    last: Boolean = false,
    cell: @Composable (Int, JSONObject) -> Unit
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = KalynoText, fontSize = 12.sp, lineHeight = 15.sp, modifier = Modifier.weight(1.3f).padding(vertical = 10.dp))
        items.forEachIndexed { i, p ->
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (i == selected) Soleil.copy(alpha = 0.10f) else Color.Transparent)
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) { cell(i, p) }
        }
    }
    if (!last) HorizontalDivider(color = KalynoOutline)
}

@Composable
private fun Cell(text: String, strong: Boolean = false) {
    Text(
        text, color = KalynoText, fontSize = if (strong) 15.sp else 12.sp, lineHeight = 17.sp,
        fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.Normal, textAlign = TextAlign.Center
    )
}
