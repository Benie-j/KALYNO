package ci.kalyno.app.ui.psy

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoMuted
import androidx.compose.ui.graphics.Color
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp

private class Performance(val categories: List<JSONObject>, val history: List<JSONObject>)

@Composable
internal fun PsyPerformance(api: PsyApi, levelId: String) {
    var data by remember { mutableStateOf<Performance?>(null) }
    var failure by remember { mutableStateOf<PsyFailure?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        failure = null
        runCatching {
            api.flush()
            val mine = "level_id=eq.$levelId&user_id=eq.${api.userId()}"
            Performance(
                api.list("psy_performance_v?$mine&order=category_title"),
                api.list("psy_attempts?$mine&order=finished_at.desc&limit=20")
            )
        }.onSuccess { data = it }.onFailure { failure = classifyFailure(it) }
    }

    Text("Mes performances", fontSize = 24.sp, fontWeight = FontWeight.Bold)
    val d = data
    when {
        failure != null -> {
            Text(failureMessage(failure!!))
            Button(onClick = { retry++ }) { Text("Réessayer") }
        }
        d == null -> CircularProgressIndicator()
        d.history.isEmpty() -> Text("Termine un premier test pour voir ta progression.")
        else -> {
            val total = d.categories.sumOf { it.getInt("attempts") }
            val average = d.categories.sumOf { it.getInt("average_pct") * it.getInt("attempts") } / total.coerceAtLeast(1)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Tests passés", "${rememberCountUp(total)}", Modifier.weight(1f).entrance(0))
                Stat("Moyenne", "${rememberCountUp(average)} %", Modifier.weight(1f).entrance(1))
            }
            if (d.categories.size >= 3) Radar(d.categories.map { it.getString("category_title") to it.getInt("average_pct") / 100f })
            d.categories.forEachIndexed { n, c ->
                val pct = rememberCountUp(c.getInt("average_pct"))
                KalynoCard(Modifier.fillMaxWidth().entrance(n + 2), background = KalynoSurface, borderColor = KalynoOutline) {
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
                KalynoCard(Modifier.fillMaxWidth().entrance(n + 2), contentPadding = 14.dp, background = KalynoSurface, borderColor = KalynoOutline) {
                    Text(h.getString("test_title"), fontWeight = FontWeight.SemiBold)
                    Text("$date, ${h.getDouble("score")} sur ${h.getDouble("max_score")}", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    KalynoCard(modifier, background = KalynoSurface, borderColor = KalynoOutline) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 13.sp)
    }
}

/** Radar des aptitudes : une branche par matière, la forme grandit à l'ouverture. */
@Composable
private fun Radar(values: List<Pair<String, Float>>) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val grow by animateFloatAsState(if (shown) 1f else 0f, tween(1100), label = "radar")
    val line = KalynoOutline
    val ink = KalynoText.toArgb()
    Canvas(Modifier.fillMaxWidth().height(280.dp)) {
        val radius = minOf(size.width, size.height) / 2 - 36.dp.toPx()
        fun at(n: Int, k: Float): Offset {
            val a = 2 * Math.PI * n / values.size - Math.PI / 2
            return Offset(center.x + (radius * k * cos(a)).toFloat(), center.y + (radius * k * sin(a)).toFloat())
        }
        fun shape(k: (Int) -> Float) = Path().apply {
            values.indices.forEach { n -> at(n, k(n)).let { if (n == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            close()
        }
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { ring -> drawPath(shape { ring }, line, style = Stroke(1.dp.toPx())) }
        val mine = shape { values[it].second.coerceIn(0.03f, 1f) * grow }
        drawPath(mine, Color(0xFFF77F00).copy(alpha = 0.3f))
        drawPath(mine, Color(0xFFF77F00), style = Stroke(3.dp.toPx()))
        val paint = android.graphics.Paint().apply {
            color = ink; textSize = 11.sp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true
        }
        values.forEachIndexed { n, v ->
            drawCircle(Color(0xFFF77F00), 4.dp.toPx(), at(n, v.second.coerceIn(0.03f, 1f) * grow))
            val label = at(n, 1f + 22.dp.toPx() / radius)
            drawContext.canvas.nativeCanvas.drawText(v.first.take(14), label.x, label.y, paint)
        }
    }
}
