package ci.kalyno.app.ui.explorer

import ci.kalyno.app.ui.theme.KalynoCardBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.cloud.CloudSync
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import org.json.JSONArray

private data class Competitor(val rank: Int, val nickname: String, val points: Int, val isMe: Boolean, val total: Int)

private sealed interface Board {
    data object Loading : Board
    data object SignedOut : Board
    data object Failed : Board
    data class Ready(val rows: List<Competitor>) : Board
}

private fun parse(json: String): List<Competitor> {
    val array = JSONArray(json)
    return List(array.length()) { i ->
        val o = array.getJSONObject(i)
        Competitor(o.getInt("rank"), o.getString("nickname"), o.getInt("points"), o.getBoolean("is_me"), o.getInt("total"))
    }
}

/** Entrée de la compétition dans l'Explorer : une ligne, compacte. */
@Composable
internal fun CompetitionCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    KalynoCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        contentPadding = 12.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KalynoSvgIcon(name = "trophy", size = 22.dp, tint = KalynoAmberDeep)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Compétition de la semaine", color = KalynoText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text("Défie les élèves de ta classe", color = KalynoMuted, fontSize = 12.sp)
            }
            KalynoSvgIcon(name = "chevron-right", size = 18.dp, tint = KalynoBlue)
        }
    }
}

/** Classement hebdomadaire de la classe, calculé par la base à partir des réponses du Dojo. */
@Composable
internal fun LeaderboardScreen(levelLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var board by remember { mutableStateOf<Board>(Board.Loading) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        board = Board.Loading
        board = runCatching { CloudSync(context.applicationContext).fetchWeeklyLeaderboard() }.fold(
            onSuccess = { json -> if (json == null) Board.SignedOut else runCatching { Board.Ready(parse(json)) }.getOrDefault(Board.Failed) },
            onFailure = { Board.Failed }
        )
    }

    val daysLeft = remember {
        val today = LocalDate.now(ZoneOffset.UTC)
        ChronoUnit.DAYS.between(today, today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))).toInt()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(KalynoCardBrush)
                        .border(1.dp, KalynoOutline, CircleShape).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) { KalynoSvgIcon(name = "x", size = 18.dp, tint = KalynoText, contentDescription = "Fermer") }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Compétition", color = KalynoText, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "$levelLabel · fin dans $daysLeft ${if (daysLeft > 1) "jours" else "jour"}",
                        color = KalynoMuted,
                        fontSize = 13.sp
                    )
                }
            }
        }
        item {
            Text(
                "10 points par carte réussie dans le Dojo, une fois par carte et par jour. Remise à zéro chaque lundi.",
                color = KalynoAmberDeep,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KalynoAmberSoft).padding(12.dp)
            )
        }
        when (val state = board) {
            Board.Loading -> item { Note("Chargement du classement…") }
            Board.SignedOut -> item { Note("Connecte-toi depuis Profil pour entrer dans la compétition.") }
            Board.Failed -> item { Note("Classement indisponible. Touche ici pour réessayer.") { attempt++ } }
            is Board.Ready -> {
                if (state.rows.isEmpty()) {
                    item { Note("Personne n'a encore marqué cette semaine. Réussis une carte et prends la première place.") }
                } else {
                    val me = state.rows.firstOrNull { it.isMe }
                    item {
                        Note(
                            if (me == null) "Tu n'es pas encore classé : réussis une carte dans le Dojo."
                            else "Tu es ${if (me.rank == 1) "1er" else "${me.rank}e"} sur ${me.total}, avec ${me.points} points."
                        )
                    }
                    items(state.rows) { CompetitorRow(it) }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, onClick: (() -> Unit)? = null) {
    Text(
        text,
        color = KalynoMuted,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp)
    )
}

@Composable
private fun CompetitorRow(c: Competitor) {
    val shape = RoundedCornerShape(16.dp)
    val podium = c.rank <= 3
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (c.isMe) KalynoBlueSoft else KalynoSurface)
            .border(1.dp, if (c.isMe) KalynoBlue else KalynoOutline, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (podium) KalynoAmberSoft else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text("${c.rank}", color = if (podium) KalynoAmberDeep else KalynoMuted, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (c.isMe) "${c.nickname} (toi)" else c.nickname,
            color = KalynoText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("${c.points} pts", color = KalynoBlue, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}
