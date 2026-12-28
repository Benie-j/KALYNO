package ci.kalyno.app.ui.progress

import ci.kalyno.app.ui.theme.KalynoCardBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.srs.ExamReadiness
import ci.kalyno.app.data.srs.ExamReadinessReport
import ci.kalyno.app.data.srs.SubjectReadiness
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.explorer.prettyTitle
import ci.kalyno.app.ui.theme.KalynoBackground
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetry
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText

private val SideMargin = 16.dp
private val Fragile = Color(0xFFF77F00)

/** Couleur du niveau : sous 60 % à consolider, 60 à 84 % en bonne voie, objectif atteint au-delà. */
internal fun readinessColor(percent: Int): Color = when {
    percent >= ExamReadiness.TARGET_PERCENT -> KalynoCorrect
    percent >= 60 -> ci.kalyno.app.ui.theme.KalynoBlue
    else -> KalynoRetry
}

private fun coefficientLabel(value: Float): String =
    if (value % 1f == 0f) "coef. ${value.toInt()}" else "coef. ${"%.1f".format(java.util.Locale.FRENCH, value)}"

private fun plural(n: Int, one: String, many: String) = "$n ${if (n <= 1) one else many}"

/**
 * « Préparation examen » en détail : le score global, où en sont les cartes, le rythme pour atteindre l'objectif,
 * puis chaque matière avec son coefficient et TOUS ses chapitres, du plus fragile au plus solide.
 */
@Composable
internal fun ExamReadinessDetailScreen(
    report: ExamReadinessReport,
    examLabel: String?,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DetailHeader(
            icon = "target",
            title = "Préparation examen",
            count = report.percent,
            countLabel = "% de chances de t'en souvenir le jour J",
            onBack = onBack
        )

        // ----- Vue d'ensemble -----
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = examLabel?.takeIf { it.isNotBlank() } ?: "Ton examen",
                    color = KalynoText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (report.daysLeft) {
                        0 -> "Aujourd'hui"
                        1 -> "Demain"
                        else -> "J-${report.daysLeft}"
                    },
                    color = readinessColor(report.percent),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            KalynoProgressBar(
                progress = report.percent / 100f,
                height = 12.dp,
                color = readinessColor(report.percent),
                track = KalynoBlueSoft
            )
            Text(
                text = "Objectif ${ExamReadiness.TARGET_PERCENT} % · programme étudié à ${report.coveragePercent} %",
                color = KalynoMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ----- Où en sont tes cartes -----
        Panel {
            Text(text = "Où en sont tes cartes", color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            SplitBar(report.solidCards, report.fragileCards, report.unseenCards)
            LegendRow(KalynoCorrect, "Solides", "sûres à ${ExamReadiness.TARGET_PERCENT} % ou plus le jour J", report.solidCards)
            LegendRow(Fragile, "À consolider", "déjà étudiées, mais qui s'effaceront", report.fragileCards)
            LegendRow(KalynoOutline, "Jamais vues", "comptent 0 % pour l'instant", report.unseenCards)
            Text(
                text = "${plural(report.totalCards, "carte", "cartes")} au programme.",
                color = KalynoMuted,
                fontSize = 12.sp
            )
        }

        // ----- Rythme conseillé -----
        Panel {
            Text(text = "Pour atteindre ${ExamReadiness.TARGET_PERCENT} %", color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                text = if (report.cardsPerDay > 0) {
                    "Travaille environ ${plural(report.cardsPerDay, "carte", "cartes")} par jour d'ici l'examen. " +
                        "Les deux derniers jours servent à consolider : ils ne sont pas comptés."
                } else {
                    "Tu es sur la bonne voie : continue tes révisions pour garder ce niveau jusqu'au jour J."
                },
                color = KalynoMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }

        // ----- Matière par matière (les plus fragiles d'abord) -----
        report.subjects.forEach { subject -> SubjectPanel(subject) }

        // ----- Méthode -----
        Panel {
            Text(text = "Comment ce score est calculé", color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                text = "Pour chaque carte, KALYNO estime la probabilité que tu t'en souviennes le jour de l'examen, " +
                    "avec la même courbe d'oubli que tes révisions. Une carte jamais étudiée compte 0 %. " +
                    "La note d'une matière est la moyenne de ses cartes ; le score global les pondère par leurs coefficients.",
                color = KalynoMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Panel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .padding(horizontal = SideMargin)
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun SplitBar(solid: Int, fragile: Int, unseen: Int) {
    val total = (solid + fragile + unseen).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(KalynoBlueSoft)
    ) {
        if (solid > 0) Box(Modifier.weight(solid.toFloat() / total).height(12.dp).background(KalynoCorrect))
        if (fragile > 0) Box(Modifier.weight(fragile.toFloat() / total).height(12.dp).background(Fragile))
        if (unseen > 0) Box(Modifier.weight(unseen.toFloat() / total).height(12.dp).background(KalynoOutline))
    }
}

@Composable
private fun LegendRow(color: Color, title: String, hint: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = KalynoText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = hint, color = KalynoMuted, fontSize = 11.sp)
        }
        Text(text = count.toString(), color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun SubjectPanel(subject: SubjectReadiness) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    color = KalynoText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${coefficientLabel(subject.coefficient)} · ${plural(subject.cards, "carte", "cartes")} · " +
                        "étudié à ${subject.coveragePercent} %",
                    color = KalynoMuted,
                    fontSize = 12.sp
                )
            }
            Text(
                text = "${subject.percent} %",
                color = readinessColor(subject.percent),
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        KalynoProgressBar(
            progress = subject.percent / 100f,
            height = 8.dp,
            color = readinessColor(subject.percent),
            track = KalynoBlueSoft
        )
        Text(
            text = "${subject.solid} solides · ${subject.fragile} à consolider · ${subject.unseen} jamais vues",
            color = KalynoMuted,
            fontSize = 12.sp
        )
        if (subject.chapters.isNotEmpty()) {
            Text(
                text = "CHAPITRES, DU PLUS FRAGILE AU PLUS SOLIDE",
                color = KalynoMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            subject.chapters.forEach { chapter ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = prettyTitle(chapter.chapter),
                            color = KalynoText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${chapter.percent} %",
                            color = readinessColor(chapter.percent),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    KalynoProgressBar(
                        progress = chapter.percent / 100f,
                        height = 5.dp,
                        color = readinessColor(chapter.percent),
                        track = KalynoBlueSoft
                    )
                    Text(
                        text = "${chapter.seen} sur ${plural(chapter.cards, "carte", "cartes")} étudiée" +
                            (if (chapter.seen > 1) "s" else ""),
                        color = KalynoMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
