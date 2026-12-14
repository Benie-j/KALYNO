package ci.kalyno.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.srs.WeeklyReport
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.share.QuoteShareActions
import ci.kalyno.app.ui.share.WeeklyCardData
import ci.kalyno.app.ui.share.WeeklyCardRenderer
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SunDot = androidx.compose.ui.graphics.Color(0xFFF77F00)
private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * « Ma semaine » : sept jours, le nombre de cartes et la réussite, avec un bouton pour envoyer le bilan
 * en image (WhatsApp d'abord, sinon le sélecteur Android) à ses parents ou à son tuteur.
 */
@Composable
fun WeeklyReportCard(
    report: WeeklyReport,
    nickname: String,
    streak: Int,
    readinessPercent: Int?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoSurface)
            .border(1.dp, KalynoOutline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Ma semaine",
            color = KalynoText,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "${report.daysStudied}/7 jours · ${report.reviews} " +
                (if (report.reviews > 1) "cartes" else "carte") + " · ${report.successPercent} % de réussite",
            color = KalynoMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            report.days.forEachIndexed { index, studied ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (studied) SunDot else KalynoBlueSoft)
                    )
                    Text(text = report.dayInitials[index], color = KalynoMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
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
                        val sent = QuoteShareActions.shareImage(context, uri, WHATSAPP_PACKAGES, caption)
                        if (!sent) QuoteShareActions.chooser(context, uri, "Partager mon bilan", caption)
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
