package ci.kalyno.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import ci.kalyno.app.ui.explorer.RichText

/**
 * Texte saisi dans l'admin : les formules LaTeX entre $ … $ (ou $$ … $$) sont rendues,
 * le reste s'affiche comme un texte normal, avec le gras/italique/souligné Markdown (**gras**, *italique*, ++souligné++).
 * Sans « $ » ni Markdown, c'est un simple Text.
 */
@Composable
fun MathText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal
) {
    Box(modifier) {
        val hasMath = text.contains('$')
        val hasMarkdown = remember(text) {
            !hasMath && (ci.kalyno.app.ui.explorer.hasInlineMarkdown(text) || UNDERLINE_TAG_RE.containsMatchIn(text))
        }
        if (!hasMath && !hasMarkdown) {
            Text(text = text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight)
        } else {
            // RichText lit du HTML simple : on échappe &, < et > pour que « a < b » ne soit pas pris pour une balise.
            // Seule balise laissée active : <u>…</u> (soulignement écrit en HTML).
            val safe = UNDERLINE_ESCAPED_RE.replace(
                text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"),
                "<$1u>"
            )
            // Gras/italique Markdown : RichText les convertit ; sans formule, on garde les retours à la ligne du texte.
            val html = if (hasMath) safe else safe.replace("\n", "<br>")
            RichText(html = html, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight)
        }
    }
}

private val UNDERLINE_TAG_RE = Regex("</?u>", RegexOption.IGNORE_CASE)
private val UNDERLINE_ESCAPED_RE = Regex("&lt;(/?)u&gt;", RegexOption.IGNORE_CASE)
