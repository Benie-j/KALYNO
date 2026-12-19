package ci.kalyno.app.ui.teach

import ci.kalyno.app.data.teach.TeachLesson
import ci.kalyno.app.ui.explorer.ExplorerChapter
import ci.kalyno.app.ui.explorer.LessonRow
import ci.kalyno.app.ui.explorer.buildLessonRows
import ci.kalyno.app.ui.explorer.buildSessionRows

private const val MIN_CONTENT = 120
private const val MAX_CONTENT = 14_000

/**
 * Texte brut de la leçon (ou de la séance) pour faire jouer KALYNO : titres de blocs et paragraphes,
 * sans balises HTML ni repères de figures. Null si la leçon est trop courte pour une conversation utile.
 */
fun ExplorerChapter.toTeachLesson(sessionId: String?, level: String?): TeachLesson? {
    val rows = if (sessionId == null) buildLessonRows(this) else buildSessionRows(this, sessionId)
    val text = buildString {
        rows.filterIsInstance<LessonRow.Block>().forEach { row ->
            row.block.title?.let { append(plain(it)).append(" :\n") }
            row.block.paragraphs.forEach { append(plain(it)).append('\n') }
            append('\n')
        }
    }.trim().take(MAX_CONTENT)
    if (text.length < MIN_CONTENT) return null
    return TeachLesson(
        title = title,
        subject = subjectName,
        level = level.orEmpty().replace('_', ' ').trim(),
        content = text
    )
}

private val FIGURE_MARK = Regex("\\[\\[figure:[^\\]]*]]")
private val TAGS = Regex("<[^>]+>")
private val SPACES = Regex("[ \\t]+")

private fun plain(s: String): String = s
    .replace(FIGURE_MARK, " ")
    .replace(Regex("(?i)<br\\s*/?>|</p>|</tr>|</li>"), "\n")
    .replace(TAGS, " ")
    .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    .replace(SPACES, " ")
    .lines().joinToString("\n") { it.trim() }
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()
