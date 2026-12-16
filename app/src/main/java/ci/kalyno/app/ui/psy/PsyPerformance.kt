package ci.kalyno.app.ui.psy

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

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
            Text("$total tests passés · moyenne $average %", fontWeight = FontWeight.SemiBold)
            d.categories.forEach {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(it.getString("category_title"), fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { it.getInt("average_pct") / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("Moyenne ${it.getInt("average_pct")} % · record ${it.getInt("best_pct")} % · ${it.getInt("attempts")} essai(s)", fontSize = 13.sp)
                    }
                }
            }
            Text("Derniers résultats", fontWeight = FontWeight.Bold)
            d.history.forEach {
                val date = it.getString("finished_at").take(10).split("-").reversed().joinToString("/")
                Text("$date · ${it.getString("test_title")} · ${it.getDouble("score")} / ${it.getDouble("max_score")}")
            }
        }
    }
}
