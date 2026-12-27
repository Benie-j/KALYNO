package ci.kalyno.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*
import org.json.JSONArray

private val Encre = Color(0xFF14213D)
private val Soleil = Color(0xFFF77F00)

/** Feuille d'offres. Noms et prix viennent du serveur. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallSheet(
    plans: JSONArray,
    currentName: String,
    onDismiss: () -> Unit,
    title: String = "Révise sans t'arrêter",
    subtitle: String = "Choisis le crédit IA qui suit ton rythme."
) {
    val items = (0 until plans.length()).map { plans.getJSONObject(it) }
    var selected by remember {
        mutableStateOf(items.indexOfFirst { it.optInt("price") > 0 && it.optString("name") != currentName })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = KalynoBackground
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Encre).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Soleil))
                    Text(title, color = Color.White, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold)
                    Text(subtitle, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                }
                items.forEachIndexed { i, plan ->
                    val price = plan.optInt("price")
                    val current = plan.optString("name") == currentName
                    val active = i == selected
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(KalynoSurface)
                            .border(if (active) 2.dp else 1.dp, if (active) Soleil else KalynoOutline, RoundedCornerShape(24.dp))
                            .selectable(selected = active, enabled = !current, role = Role.RadioButton) { selected = i }
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(plan.optString("name"), color = KalynoText, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Text(if (current) "Ta formule actuelle" else "Voix comprise dans le crédit IA", color = KalynoMuted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (price == 0) "Gratuit" else "$price F", color = KalynoText, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            if (price > 0) Text("pour 30 jours", color = KalynoMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            // Le paiement n'est pas encore branché : bouton désactivé.
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Paiement bientôt disponible") }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Plus tard", color = KalynoMuted)
            }
        }
    }
}
