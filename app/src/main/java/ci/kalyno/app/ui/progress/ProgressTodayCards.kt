package ci.kalyno.app.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.dashboard.SubjectProgress
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoRetryText
import ci.kalyno.app.ui.theme.KalynoText

internal data class TodayUi(
    val dueCards: Int,
    val waiting: String?,
    val streak: Int,
    val streakDoneToday: Boolean,
    val shields: Int
)

/** Cartes à revoir maintenant, série et boucliers. */
@Composable
internal fun TodayCard(today: TodayUi, onReview: () -> Unit, modifier: Modifier = Modifier) {
    KalynoCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = when (today.dueCards) {
                0 -> "Aucune carte à revoir pour le moment"
                1 -> "1 carte à revoir maintenant"
                else -> "${today.dueCards} cartes à revoir maintenant"
            },
            color = KalynoText,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold
        )
        if (today.waiting != null) {
            Spacer(Modifier.height(4.dp))
            Text(text = today.waiting, color = KalynoMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            KalynoSvgIcon(name = "flame", size = 18.dp, tint = KalynoRetryText)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = "Série : ${today.streak} ${if (today.streak <= 1) "jour" else "jours"} · " +
                        "${today.shields} ${if (today.shields <= 1) "bouclier" else "boucliers"}",
                    color = KalynoText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (today.streakDoneToday) "Série du jour validée" else "Série du jour pas encore validée",
                    color = KalynoMuted,
                    fontSize = 12.sp
                )
            }
        }
        if (today.dueCards > 0) {
            Spacer(Modifier.height(14.dp))
            KalynoPrimaryButton(label = "Réviser maintenant", onClick = onReview, height = 48.dp)
        }
    }
}

/** Pour chaque matière : part des cartes maîtrisées, et combien ont été étudiées. */
@Composable
internal fun SubjectsCard(subjects: List<SubjectProgress>, modifier: Modifier = Modifier) {
    KalynoCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            subjects.forEach { subject ->
                Column {
                    Text(text = subject.name, color = KalynoText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    KalynoProgressBar(
                        progress = if (subject.total == 0) 0f else subject.mastered.toFloat() / subject.total,
                        color = KalynoCorrect
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Maîtrisées : ${subject.mastered} sur ${subject.total} · étudiées : ${subject.studied}",
                        color = KalynoMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
