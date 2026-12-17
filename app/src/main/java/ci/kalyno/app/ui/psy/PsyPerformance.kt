package ci.kalyno.app.ui.psy

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import androidx.compose.ui.graphics.Color
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp

private class Performance(val categories: List<JSONObject>, val history: List<JSONObject>)

@Composable
internal fun PsyPerformance(api: PsyApi, levelId: String) {
    var data by remember { mutableStateOf<Performance?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        failed = false
        runCatching {
            api.flush()
            val mine = "level_id=eq.$levelId&user_id=eq.${api.userId()}"
            Performance(
                api.list("psy_performance_v?$mine&order=category_title"),
                api.list("psy_attempts?$mine&order=finished_at.desc&limit=20")
            )
        }.onSuccess { data = it }.onFailure { failed = true }
    }

    Text("Mes performances", fontSize = 24.sp, fontWeight = FontWeight.Bold)
    val d = data
    when {
        failed -> Button(onClick = { retry++ }) { Text("Chargement impossible, réessayer") }
        d == null -> CircularProgressIndicator()
        d.history.isEmpty() -> Text("Termine un premier test pour voir ta progression.")
        else -> {
            val total = d.categories.sumOf { it.getInt("attempts") }
            val average = d.categories.sumOf { it.getInt("average_pct") * it.getInt("attempts") } / total.coerceAtLeast(1)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Tests passés", "${rememberCountUp(total)}", Modifier.weight(1f).entrance(0))
                Stat("Moyenne", "${rememberCountUp(average)} %", Modifier.weight(1f).entrance(1))
            }
            d.categories.forEachIndexed { n, c ->
                val pct = rememberCountUp(c.getInt("average_pct"))
                KalynoCard(Modifier.fillMaxWidth().entrance(n + 2), background = Color(0xFF22325A), borderColor = Color(0xFF34477A)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(c.getString("category_title"), fontWeight = FontWeight.Bold)
                        KalynoProgressBar(c.getInt("average_pct") / 100f, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary, track = MaterialTheme.colorScheme.outline)
                        Text("Moyenne $pct %, record ${c.getInt("best_pct")} %, ${c.getInt("attempts")} essai(s)", fontSize = 13.sp)
                    }
                }
            }
            Text("Derniers résultats", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            d.history.forEachIndexed { n, h ->
                val date = h.getString("finished_at").take(10).split("-").reversed().joinToString("/")
                KalynoCard(Modifier.fillMaxWidth().entrance(n + 2), contentPadding = 14.dp, background = Color(0xFF22325A), borderColor = Color(0xFF34477A)) {
                    Text(h.getString("test_title"), fontWeight = FontWeight.SemiBold)
                    Text("$date, ${h.getDouble("score")} sur ${h.getDouble("max_score")}", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    KalynoCard(modifier, background = Color(0xFF534AB7), borderColor = Color(0xFF534AB7)) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 13.sp)
    }
}
