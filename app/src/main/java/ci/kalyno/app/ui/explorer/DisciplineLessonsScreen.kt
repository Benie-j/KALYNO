package ci.kalyno.app.ui.explorer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoRing
import ci.kalyno.app.ui.components.KalynoIconEmptyState
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoText

/** Une leçon est terminée quand toutes ses cartes ont été découvertes. */
private fun ExplorerChapter.isDone(): Boolean = questionCount > 0 && discovered >= questionCount

/** Page d'une discipline : recherche, filtres par thème, puis les leçons en cartes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DisciplineLessonsScreen(
    discipline: Discipline,
    themes: List<ExplorerTheme>,
    lessons: List<ExplorerChapter>,
    progress: Float = 0f,
    onBack: () -> Unit,
    onOpenLesson: (ExplorerChapter) -> Unit
) {
    val seen = remember(discipline.id) { HashSet<String>() }
    var query by rememberSaveable(discipline.id) { mutableStateOf("") }
    var themeFilter by rememberSaveable(discipline.id) { mutableStateOf<String?>(null) }
    val ready = rememberListReady(discipline.id)
    val context = LocalContext.current
    val positionStore = remember { LessonPositionStore(context) }

    val themeById = remember(themes) { themes.associateBy { it.id } }
    // Ordre des thèmes défini par l'admin, puis les leçons pas encore rangées
    val ordered = remember(themes, lessons) {
        val rank = themes.withIndex().associate { it.value.id to it.index }
        lessons.sortedBy { rank[it.themeId] ?: themes.size }
    }
    val filterOptions = remember(themes, lessons) {
        themes.filter { t -> lessons.any { it.themeId == t.id } }.map { it.id to prettyTitle(it.title) }
    }
    val shown = ordered.filter { lesson ->
        (themeFilter == null || lesson.themeId == themeFilter) &&
            matchesQuery(query, lesson.title, themeById[lesson.themeId]?.title)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column {
                ExplorerBackButton(onClick = onBack)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = discipline.name,
                            color = KalynoText,
                            fontSize = 28.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = summaryLine(themeCount = filterOptions.size, lessonCount = lessons.size),
                            color = KalynoMuted,
                            fontSize = 14.sp
                        )
                    }
                    if (lessons.isNotEmpty()) {
                        Spacer(Modifier.width(12.dp))
                        KalynoRing(progress = progress, diameter = 56.dp, strokeWidth = 6.dp) {
                            Text(
                                text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                                color = KalynoText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        if (lessons.isEmpty()) {
            item(key = "empty") {
                KalynoIconEmptyState(
                    icon = "book-open",
                    title = "Ça arrive bientôt",
                    text = "Tes profs préparent les leçons de cette discipline. Reviens vite, on est ensemble."
                )
            }
            return@LazyColumn
        }

        // La recherche reste collée en haut pendant le défilement
        stickyHeader(key = "search") {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 4.dp)) {
                ListSearchBar(query, { query = it }, "Rechercher une leçon, un thème...")
            }
        }
        item(key = "tip") { SearchTip() }
        if (filterOptions.size > 1) {
            item(key = "chips") { FilterChips(filterOptions, themeFilter) { themeFilter = it } }
        }

        if (!ready) {
            items(4) { ListCardSkeleton() }
        } else if (shown.isEmpty()) {
            item(key = "none") {
                KalynoIconEmptyState(icon = "search", title = "Rien trouvé", text = "Essaie un autre mot ou un autre thème.")
            }
        } else {
            itemsIndexed(shown, key = { _, lesson -> lesson.id }) { index, lesson ->
                val meta = buildList {
                    if (lesson.minutes > 0) add("${lesson.minutes} min")
                    if (lesson.sessions.isNotEmpty()) add(countOf(lesson.sessions.size, "séance", "séances"))
                    if (lesson.questionCount > 0) add(countOf(lesson.questionCount, "question", "questions"))
                }.joinToString(" · ")
                val resume = remember(lesson.id) {
                    if (lesson.sessions.isEmpty() && !lesson.isDone()) positionStore.resumeLabel(lesson) else null
                }
                ContentListCard(
                    overline = themeById[lesson.themeId]?.let { prettyTitle(it.title) },
                    title = prettyTitle(lesson.title),
                    meta = meta,
                    icon = "book-open",
                    done = lesson.isDone(),
                    resume = resume,
                    progress = if (lesson.questionCount > 0 && lesson.discovered > 0) lesson.progress else null,
                    onClick = { onOpenLesson(lesson) },
                    modifier = Modifier.listAppear(lesson.id, index, seen)
                )
            }
        }
    }
}

private fun summaryLine(themeCount: Int, lessonCount: Int): String {
    val lessons = when (lessonCount) {
        0 -> return "Aucune leçon publiée"
        1 -> "1 leçon"
        else -> "$lessonCount leçons"
    }
    return when (themeCount) {
        0 -> lessons
        1 -> "1 thème · $lessons"
        else -> "$themeCount thèmes · $lessons"
    }
}

private fun countOf(count: Int, one: String, many: String): String = if (count == 1) "1 $one" else "$count $many"
