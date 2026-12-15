package ci.kalyno.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.srs.WeeklyReport
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.share.QuoteShareActions
import ci.kalyno.app.ui.share.WeeklyCardData
import ci.kalyno.app.ui.share.WeeklyCardRenderer
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetry
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SunBar = Color(0xFFF77F00)
private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
private val DAY_FORMAT = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.FRENCH)
private val SHORT_DAY_FORMAT = DateTimeFormatter.ofPattern("d", Locale.FRENCH)

private fun plural(n: Int, one: String, many: String) = "$n ${if (n <= 1) one else many}"

/** « Meilleur jour », comparaison, notes, matières… la semaine en entier. Affichée dans le détail de la série. */
@Composable
internal fun WeeklyDetailsSection(
    report: WeeklyReport,
    nickname: String,
    streak: Int,
    readinessPercent: Int?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionTitle("MA SEMAINE EN DÉTAIL")

        if (report.reviews == 0) {
            Text(
                text = "Aucune révision ces 7 derniers jours. Dès ta prochaine session, ta semaine apparaît ici, jour par jour.",
                color = KalynoMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            return@Column
        }

        // ----- Les quatre chiffres -----
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Tile("${report.daysStudied}/7", "jours", Modifier.weight(1f))
            Tile("${report.reviews}", if (report.reviews > 1) "cartes" else "carte", Modifier.weight(1f))
            Tile("${report.successPercent} %", "réussite", Modifier.weight(1f))
            Tile("≈ ${report.estimatedMinutes}", "min", Modifier.weight(1f))
        }
        Text(
            text = "Le temps est une estimation (environ 50 secondes par carte), pas un chronomètre.",
            color = KalynoMuted,
            fontSize = 11.sp
        )

        // ----- Comparaison avec la semaine d'avant -----
        val diff = report.reviews - report.previousReviews
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KalynoBackground).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = "Par rapport à la semaine d'avant", color = KalynoText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                text = when {
                    report.previousReviews == 0 -> "Pas de révision la semaine précédente : c'est un nouveau départ."
                    diff > 0 -> "+${plural(diff, "carte", "cartes")} (${report.previousReviews} → ${report.reviews})."
                    diff < 0 -> "−${plural(-diff, "carte", "cartes")} (${report.previousReviews} → ${report.reviews})."
                    else -> "Exactement le même rythme (${report.reviews} cartes)."
                },
                color = if (report.previousReviews > 0 && diff < 0) KalynoRetry else KalynoCorrect,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            if (report.previousReviews > 0) {
                Text(
                    text = "Jours étudiés : ${report.daysStudied} contre ${report.previousDaysStudied}. " +
                        "Réussite : ${report.successPercent} % contre ${report.previousSuccessPercent} %.",
                    color = KalynoMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }

        // ----- Jour par jour : histogramme -----
        SectionTitle("JOUR PAR JOUR")
        val maxReviews = (report.dayReviews.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(
            modifier = Modifier.fillMaxWidth().height(116.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            report.dayReviews.forEachIndexed { index, count ->
                val best = index == report.bestDayIndex
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(
                        text = if (count > 0) "$count" else "",
                        color = if (best) SunBar else KalynoMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height((6 + 58 * count / maxReviews).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (best) SunBar else if (count > 0) KalynoYellow else KalynoOutline.copy(alpha = 0.6f))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(text = report.dayInitials[index], color = KalynoText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    if (report.dates.size == report.dayReviews.size) {
                        Text(text = report.dates[index].format(SHORT_DAY_FORMAT), color = KalynoMuted, fontSize = 10.sp)
                    }
                }
            }
        }
        report.bestDayIndex?.let { best ->
            if (report.dates.size == report.dayReviews.size) {
                Text(
                    text = "Meilleur jour : ${report.dates[best].format(DAY_FORMAT)} (${plural(report.dayReviews[best], "carte", "cartes")}).",
                    color = SunBar,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (report.dates.size == report.dayReviews.size) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in report.dates.indices.reversed()) {
                    val count = report.dayReviews[index]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = report.dates[index].format(DAY_FORMAT).replaceFirstChar { it.uppercase() },
                            color = if (count > 0) KalynoText else KalynoMuted,
                            fontSize = 13.sp,
                            fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (count > 0) "${plural(count, "carte", "cartes")} · ${report.daySuccessPercent[index] ?: 0} %" else "Pas de révision",
                            color = KalynoMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // ----- Comment tu as répondu -----
        SectionTitle("COMMENT TU AS RÉPONDU")
        val labels = listOf("Oublié" to KalynoDanger, "Hésité" to KalynoRetry, "Su" to KalynoBlue, "Trop facile" to KalynoCorrect)
        labels.forEachIndexed { index, (label, color) ->
            val count = report.ratingCounts.getOrElse(index) { 0 }
            Share(label, "$count", count / report.reviews.toFloat(), color)
        }

        // ----- Matière par matière -----
        if (report.subjects.isNotEmpty()) {
            SectionTitle("MATIÈRE PAR MATIÈRE")
            val topReviews = report.subjects.first().reviews.coerceAtLeast(1)
            report.subjects.forEach { subject ->
                Share(
                    label = subject.name,
                    value = "${plural(subject.reviews, "carte", "cartes")} · ${subject.successPercent} %",
                    fraction = subject.reviews / topReviews.toFloat(),
                    color = KalynoBlue
                )
            }
        }

        // ----- Envoyer le bilan à ses parents -----
        KalynoPrimaryButton(
            label = if (busy) "Préparation de l'image…" else "Partager mon bilan",
            onClick = {
                if (busy) return@KalynoPrimaryButton
                busy = true
                scope.launch {
                    try {
                        val data = WeeklyCardData(nickname, report, streak, readinessPercent)
                        val bitmap = withContext(Dispatchers.Default) { WeeklyCardRenderer.render(data) }
                        val file = withContext(Dispatchers.IO) { QuoteShareActions.writeCache(context, bitmap, "kalyno_bilan") }
                        val uri = QuoteShareActions.uriFor(context, file)
                        val caption = WeeklyCardRenderer.caption(data)
                        if (!QuoteShareActions.shareImage(context, uri, WHATSAPP_PACKAGES, caption)) {
                            QuoteShareActions.chooser(context, uri, "Partager mon bilan", caption)
                        }
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            height = 48.dp
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, color = KalynoMuted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(KalynoBackground).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, color = KalynoText, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(text = label, color = KalynoMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Share(label: String, value: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, color = KalynoText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(text = value, color = KalynoMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        KalynoProgressBar(progress = fraction.coerceIn(0f, 1f), height = 6.dp, color = color, track = KalynoBlueSoft)
    }
}
