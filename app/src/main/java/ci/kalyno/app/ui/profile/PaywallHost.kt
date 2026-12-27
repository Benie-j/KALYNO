package ci.kalyno.app.ui.profile

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ci.kalyno.app.data.ai.PaywallEvents
import org.json.JSONObject

/** Ouvre la feuille des formules par-dessus n'importe quel écran. */
@Composable
fun PaywallHost() {
    val title by PaywallEvents.title.collectAsStateWithLifecycle()
    val current = title ?: return
    val context = LocalContext.current
    val status by produceState<JSONObject?>(initialValue = null, current) {
        value = fetchAiStatus(context).getOrNull()
    }
    val data = status ?: return
    val plans = data.optJSONArray("plans") ?: return
    PaywallSheet(
        plans = plans,
        currentName = data.optString("name"),
        onDismiss = { PaywallEvents.title.value = null },
        title = current,
        subtitle = if (current == PaywallEvents.WELCOME) "Ton compte est prêt. Voici ce que chaque formule t'apporte."
            else "Ton crédit revient le ${data.optString("renews_on")}.",
        dismissLabel = if (current == PaywallEvents.WELCOME) "Continuer gratuitement" else "Plus tard"
    )
}
