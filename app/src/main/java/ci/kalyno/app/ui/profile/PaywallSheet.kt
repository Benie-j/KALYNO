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
    subtitle: String = "Plus de corrections, plus d'explications, plus d'oral."
) {
    val items = (0 until plans.length()).map { plans.getJSONObject(it) }
    if (items.isEmpty()) return
    val free = items.first().optInt("budget")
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
                Text(title, color = KalynoText, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = KalynoMuted, fontSize = 14.sp)

                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEachIndexed { i, p ->
                        val active = i == selected
                        val value = p.optInt("price")
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) Encre else KalynoSurface)
                                .border(if (active) 2.dp else 1.dp, if (active) Soleil else KalynoOutline, RoundedCornerShape(20.dp))
                                .selectable(selected = active, role = Role.RadioButton) { selected = i }
                                .padding(vertical = 16.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val ink = if (active) Color.White else KalynoText
                            Text(short(p), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(if (value == 0) "0 F" else "${money(value)} F", color = if (active) Soleil else ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Text(if (value == 0) "gratuit" else "30 jours", color = ink.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                    }
                }

                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KalynoSurface)
                        .border(1.dp, KalynoOutline, RoundedCornerShape(24.dp)).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val budget = plan.optInt("budget")
                    Text(
                        when (plan.optString("tier")) {
                            "access" -> "On te corrige et on t'explique"
                            "pro" -> "Le maximum pour préparer ton examen"
                            else -> "Tu révises"
                        },
                        color = KalynoText, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
                    )
                    Benefit("Leçons, QCM et tableaux du Dojo sans toucher au crédit")
                    Benefit(
                        if (free > 0 && budget > free) "${budget / free} fois plus de crédit IA que le gratuit"
                        else "Crédit IA de départ chaque mois"
                    )
                    Benefit("Le crédit sert aux corrections des réponses rédigées, au tuteur et à l'oral")
                }
                if (price > 0) Text(
                    "Soit environ ${(price + 29) / 30} F par jour.",
                    color = KalynoMuted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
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
                Text("Plus tard", color = KalynoMuted)
            }
        }
    }
}

@Composable
private fun Benefit(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.Check, contentDescription = "Inclus", tint = Soleil, modifier = Modifier.size(20.dp))
        Text(text, color = KalynoText, fontSize = 14.sp)
    }
}
