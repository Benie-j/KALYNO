package ci.kalyno.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.srs.ExamReadiness
import ci.kalyno.app.data.srs.ExamReadinessReport
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.explorer.prettyTitle
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetry
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText

private const val MAX_SUBJECTS_SHOWN = 4

/** Couleur du niveau de préparation : à consolider, en bonne voie, objectif atteint. */
private fun levelColor(percent: Int) = when {
    percent >= ExamReadiness.TARGET_PERCENT -> KalynoCorrect
    percent >= 60 -> KalynoBlue
    else -> KalynoRetry
}

/**
 * « Prêt à X % » : la probabilité moyenne de se souvenir le jour de l'examen (coefficients officiels),
 * avec les matières et chapitres à renforcer et le rythme conseillé pour atteindre l'objectif.
 */
@Composable
fun ExamReadinessCard(report: ExamReadinessReport, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val shown = rememberCountUp(report.percent, durationMillis = 900)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoSurface)
            .border(1.dp, KalynoOutline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Préparation à l'examen",
                color = KalynoText,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Objectif ${ExamReadiness.TARGET_PERCENT} %",
                color = KalynoMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$shown %",
                color = levelColor(report.percent),
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "prêt le jour J",
                color = KalynoMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        KalynoProgressBar(
            progress = report.percent / 100f,
            height = 10.dp,
            color = levelColor(report.percent),
            track = KalynoBlueSoft
        )
        Text(
            text = "Programme étudié à ${report.coveragePercent} %",
            color = KalynoMuted,
            fontSize = 12.sp
        )

        // Matières : les plus fragiles d'abord, ce sont celles qui rapportent le plus de points à travailler
        report.subjects.take(MAX_SUBJECTS_SHOWN).forEach { subject ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = subject.name,
                        color = KalynoText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${subject.percent} %",
                        color = levelColor(subject.percent),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                KalynoProgressBar(
                    progress = subject.percent / 100f,
                    height = 6.dp,
                    color = levelColor(subject.percent),
                    track = KalynoBlueSoft
                )
            }
        }

        if (report.weakChapters.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "À renforcer",
                    color = KalynoText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                report.weakChapters.forEach { chapter ->
                    Text(
                        text = "• ${prettyTitle(chapter.chapter)} (${chapter.subjectName}) · ${chapter.percent} %",
                        color = KalynoMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = if (report.cardsPerDay > 0) {
                "Pour atteindre ${ExamReadiness.TARGET_PERCENT} % : environ ${report.cardsPerDay} " +
                    (if (report.cardsPerDay == 1) "carte" else "cartes") + " par jour d'ici l'examen."
            } else {
                "Tu es sur la bonne voie : continue tes révisions pour garder ce niveau."
            },
            color = KalynoMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}
