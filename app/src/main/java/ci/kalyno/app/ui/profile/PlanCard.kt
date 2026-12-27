package ci.kalyno.app.ui.profile

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.cloud.CloudSync
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Carte « Ma formule » : lecture seule, les droits sont décidés par le serveur. */
@Composable
fun PlanCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showPlans by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val state by produceState<Result<JSONObject>?>(initialValue = null, attempt) {
        value = null
        value = fetchAiStatus(context)
    }
    val status = state?.getOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(KalynoSurface)
            .border(1.dp, KalynoOutline, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("MA FORMULE", color = KalynoMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (status == null) {
            if (state == null) {
                Text("Chargement…", color = KalynoMuted, fontSize = 13.sp)
            } else {
                Text("Impossible de lire ta formule.", color = KalynoMuted, fontSize = 13.sp)
                TextButton(onClick = { attempt++ }) { Text("Réessayer", color = KalynoBlue) }
            }
        } else {
            val budget = status.optDouble("budget", 0.0)
            val remaining = status.optDouble("remaining", 0.0)
            val ratio = if (budget > 0) (remaining / budget).toFloat().coerceIn(0f, 1f) else 0f
            val voiceLimit = status.optInt("voice_limit")
            val voiceLeft = (voiceLimit - status.optInt("voice_used")).coerceAtLeast(0)

            Text(status.optString("name"), color = KalynoText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text("Crédit IA restant : ${(ratio * 100).toInt()} %", color = KalynoText, fontSize = 13.sp)
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth(),
                color = KalynoBlue,
                trackColor = KalynoOutline
            )
            Text(
                if (voiceLimit == 0) "Séances vocales : non incluses"
                else "Séances vocales restantes : $voiceLeft sur $voiceLimit",
                color = KalynoText, fontSize = 13.sp
            )
            Text("Renouvellement le ${status.optString("renews_on")}", color = KalynoMuted, fontSize = 12.sp)
            TextButton(onClick = { showPlans = true }) {
                Text("Voir les formules", color = KalynoBlue, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

    val plans = status?.optJSONArray("plans")
    if (showPlans && plans != null) {
        AlertDialog(
            onDismissRequest = { showPlans = false },
            title = { Text("Les formules KALYNO") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (i in 0 until plans.length()) {
                        val plan = plans.getJSONObject(i)
                        val price = plan.optInt("price")
                        val voice = plan.optInt("voice")
                        Column {
                            Text(plan.optString("name"), fontWeight = FontWeight.ExtraBold)
                            Text(if (price == 0) "Gratuit" else "$price F CFA pour 30 jours", fontSize = 13.sp)
                            Text(
                                if (voice == 0) "Sans séance vocale" else "$voice séances vocales par mois",
                                fontSize = 13.sp, color = KalynoMuted
                            )
                        }
                    }
                    Text("L'abonnement dans l'appli arrive bientôt.", fontSize = 12.sp, color = KalynoMuted)
                }
            },
            confirmButton = { TextButton(onClick = { showPlans = false }) { Text("Fermer") } }
        )
    }
}

private suspend fun fetchAiStatus(context: Context): Result<JSONObject> = withContext(Dispatchers.IO) {
    runCatching {
        val token = CloudSync(context).validAccessToken() ?: error("non connecté")
        val connection = URL("${SupabaseConfig.BASE_URL}/rest/v1/rpc/my_ai_status").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("{}".toByteArray()) }
            check(connection.responseCode in 200..299) { "http ${connection.responseCode}" }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
