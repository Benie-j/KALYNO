package ci.kalyno.app.ui.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningSession
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.icons.iconAssetFor
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoText

/**
 * Liste des séances PUBLIÉES d'une leçon. Chaque séance s'ouvre sur son propre écran (jamais empilées),
 * avec son état « terminée » indépendant des autres.
 */
@Composable
fun LessonSessionListScreen(
    chapter: ExplorerChapter,
    sessions: List<LearningSession>,
    completedIds: Set<String>,
    /** Nombre d'exercices déjà débloqués dans cette leçon (0 = bouton d'entraînement masqué). */
    unlockedCount: Int,
    onOpenSession: (String) -> Unit,
    onStartQuestions: () -> Unit,
    onBack: () -> Unit
) {
    val doneCount = sessions.count { it.id in completedIds }
    val context = androidx.compose.ui.platform.LocalContext.current
    val positionStore = remember { LessonPositionStore(context) }
    val seen = remember(chapter.id) { HashSet<String>() }
    val ready = rememberListReady(chapter.id)
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExplorerBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
            KalynoSvgIcon(name = iconAssetFor(chapter.subjectIconKey), size = 18.dp, tint = KalynoBlue)
            Spacer(Modifier.width(8.dp))
            Text(
                text = chapter.subjectName,
                color = KalynoBlue,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "title") {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = chapter.title,
                        color = KalynoText,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "$doneCount / ${sessions.size} séance(s) terminée(s)",
                        color = KalynoMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            if (!ready) {
                items(minOf(sessions.size, 4)) { ListCardSkeleton() }
            } else {
                itemsIndexed(sessions, key = { _, s -> s.id }) { index, session ->
                    val completed = session.id in completedIds
                    val resume = remember(chapter.id, session.id, completed) {
                        if (completed) null else positionStore.resumeLabel(chapter, session.id)
                    }
                    val blocks = chapter.capsules.count { it.sessionId == session.id }
                    ContentListCard(
                        overline = "Séance ${index + 1}",
                        title = session.title.ifBlank { "Séance ${index + 1}" },
                        meta = if (blocks > 1) "$blocks blocs" else "$blocks bloc",
                        icon = "layers",
                        done = completed,
                        badge = if (completed) "Terminée" else null,
                        resume = resume,
                        onClick = { onOpenSession(session.id) },
                        modifier = Modifier.listAppear(session.id, index, seen)
                    )
                }
            }
            if (unlockedCount > 0) {
                item(key = "train") {
                    KalynoPrimaryButton(label = "S'ENTRAÎNER · $unlockedCount EXERCICES DÉBLOQUÉS", onClick = onStartQuestions)
                }
            }
        }
    }
}
