package ci.kalyno.app.ui.explorer

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import ci.kalyno.app.ui.theme.KalynoBackground
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import ci.kalyno.app.ui.theme.adaptContentText
import ci.kalyno.app.ui.theme.adaptContentBackground
import ci.kalyno.app.ui.theme.KalynoHighlight
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoThemeState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.explorer.tables.RichTextWithTables
import ci.kalyno.app.ui.explorer.tables.containsTable
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoText
import ru.noties.jlatexmath.JLatexMathDrawable

private enum class RKind { P, H, QUOTE, LI, DISPLAY, BOX }
private class RFrac(val num: String, val den: String)
private class RBlock(
    val kind: RKind,
    val text: AnnotatedString,
    val fracs: Map<String, RFrac>,
    val maths: Map<String, String>,
    val boxBorder: Color? = null,
    val boxBackground: Color? = null,
    /** Numéro de l'encadré d'origine : les paragraphes d'un même <div> forment une seule carte. */
    val box: Int = 0,
    /** Position de chaque formule dans [text], pour sortir les grandes formules de la phrase. */
    val mathAt: Map<String, Int> = emptyMap(),
    /** Couleur posée autour d'une formule (<span style="color:...">). */
    val mathColors: Map<String, Color> = emptyMap()
)

private val FRAC_RE = Regex(
    """<span class="frac"[^>]*>\s*<span class="fn"[^>]*>(.*?)</span>\s*<span class="fd"[^>]*>(.*?)</span>\s*</span>""",
    RegexOption.DOT_MATCHES_ALL
)
private val MATH_RE = Regex("""\$\$(.+?)\$\$|\$([^$]+?)\$""", RegexOption.DOT_MATCHES_ALL)
private val TAG_RE = Regex("<[^>]*>")

private val POWER_RE = Regex(
    """(?<![A-Za-z0-9\\])(\([^()<>]{1,40}\)|[A-Za-z0-9]+)\s*\^\s*(\([^()<>]{1,20}\)|[+-]?\d+|[A-Za-z][A-Za-z0-9]*)"""
)

private fun renderPlainPowers(text: String): String =
    POWER_RE.replace(text) { match ->
        val base = match.groupValues[1].trim()
        val exponent = match.groupValues[2].trim()

        val texBase = if (base.startsWith("(") && base.endsWith(")")) {
            "\\left(${base.substring(1, base.length - 1)}\\right)"
        } else {
            base
        }

        val texExponent = if (
            exponent.startsWith("(") && exponent.endsWith(")")
        ) {
            "\\left(${exponent.substring(1, exponent.length - 1)}\\right)"
        } else {
            exponent
        }

        "\$" + texBase + "^{" + texExponent + "}" + "\$"
    }

private fun normalizePowerText(text: String): String {
    val result = StringBuilder(text.length + 16)
    var cursor = 0

    for (match in MATH_RE.findAll(text)) {
        result.append(renderPlainPowers(text.substring(cursor, match.range.first)))
        result.append(match.value)
        cursor = match.range.last + 1
    }

    result.append(renderPlainPowers(text.substring(cursor)))
    return result.toString()
}

private fun normalizePowerNotation(html: String): String {
    if (!html.contains('^')) return html

    val result = StringBuilder(html.length + 16)
    var cursor = 0

    for (tag in TAG_RE.findAll(html)) {
        if (tag.range.first > cursor) {
            result.append(
                normalizePowerText(html.substring(cursor, tag.range.first))
            )
        }

        result.append(tag.value)
        cursor = tag.range.last + 1
    }

    if (cursor < html.length) {
        result.append(normalizePowerText(html.substring(cursor)))
    }

    return result.toString()
}

private val SPACES_RE = Regex("\\s+")
private val COLOR_RE = Regex("""(?<![-\w])color\s*:\s*#([0-9a-fA-F]{3,6})""")
private val BG_RE = Regex("""background-color\s*:\s*#([0-9a-fA-F]{3,6})""")
private val BORDER_RE = Regex("""border\s*:\s*\d+px\s+solid\s+#([0-9a-fA-F]{3,6})""")
private const val MARK_OPEN = '\uE000'
private const val MARK_CLOSE = '\uE001'

private fun decode(s: String): String = s
    .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
    .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
    .replace("\u200B", "")

private fun plain(s: String): String = decode(TAG_RE.replace(s, "")).trim()

// Formule coupée par des balises (couleur, gras...) : on les retire dans le $...$, comme l'aperçu admin.
private val MATH_SPAN_RE = Regex("""\$\$(.{1,800}?)\$\$|\$([^$]{1,800}?)\$""", RegexOption.DOT_MATCHES_ALL)
private val BR_RE = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

// Couleur posée à l'intérieur d'une formule : convertie en \textcolor au lieu d'être perdue.
private val TINT_RE = Regex(
    """<span\b[^>]*?style="([^"]*)"[^>]*>((?:(?!<span\b|</span>).)*)</span>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val TEXTCOLOR_RE = Regex("""\\textcolor\{#[0-9a-fA-F]{6}\}""")

private fun tintMath(tex: String): String {
    var current = tex
    while (true) {
        val next = TINT_RE.replace(current) { m ->
            val color = COLOR_RE.find(m.groupValues[1])?.let { hexColor(it.groupValues[1]) }
                ?.let { adaptContentText(it) }
            val inner = m.groupValues[2]
            if (color == null) inner
            else "\\textcolor{" + String.format("#%06X", color.toArgb() and 0xFFFFFF) + "}{" + inner + "}"
        }
        if (next == current) return current
        current = next
    }
}

private fun unwrapMath(html: String): String {
    if (!html.contains('$')) return html
    return MATH_SPAN_RE.replace(html) { m ->
        val display = m.groupValues[1].isNotEmpty()
        val inner = if (display) m.groupValues[1] else m.groupValues[2]
        if (!inner.contains('<')) {
            m.value
        } else {
            val flat = TAG_RE.replace(tintMath(BR_RE.replace(inner, " ")), "")
            if (display) "\$\$" + flat + "\$\$" else "\$" + flat + "\$"
        }
    }
}

private val DUPLICATED_TEX_COMMAND_RE =
    Regex("""\\\\(?=(?:dfrac|tfrac|frac|left|right)\b)""")

private fun normalizeTex(tex: String): String {
    val compatible = java.text.Normalizer.normalize(
        tex,
        java.text.Normalizer.Form.NFKC
    )

    return DUPLICATED_TEX_COMMAND_RE.replace(compatible) { "\\" }
        .replace('\u00A0', ' ')
        .replace("\u200B", "")
        .replace('\u2212', '-')
        .replace("\u25A2", "")
        .trim()
}

private fun hexColor(h: String): Color? {
    val full = when (h.length) {
        3 -> h.map { "$it$it" }.joinToString("")
        6 -> h
        else -> return null
    }
    return try {
        Color(android.graphics.Color.parseColor("#$full"))
    } catch (e: IllegalArgumentException) {
        null
    }
}

private fun parseRich(html: String): List<RBlock> {
    val fracs = ArrayList<RFrac>()
    val src = FRAC_RE.replace(unwrapMath(html)) { m ->
        fracs.add(RFrac(plain(m.groupValues[1]), plain(m.groupValues[2])))
        "$MARK_OPEN${fracs.size - 1}$MARK_CLOSE"
    }

    val blocks = ArrayList<RBlock>()
    var builder = AnnotatedString.Builder()
    var kind = RKind.P
    var empty = true
    var blockFracs = LinkedHashMap<String, RFrac>()
    var blockMaths = LinkedHashMap<String, String>()
    var mathCount = 0
    var blockMathAt = LinkedHashMap<String, Int>()
    var blockMathColors = LinkedHashMap<String, Color>()
    // Couleurs des <span> ouverts, la dernière est la plus proche.
    val colors = ArrayList<Color>()
    val colored = ArrayList<Int>()
    var activeBoxBorder: Color? = null
    var activeBoxBackground: Color? = null
    val stack = ArrayList<Boolean>()
    var boxCount = 0
    val ordered = ArrayList<Boolean>()
    val counters = ArrayList<Int>()
    // Profondeur de <blockquote> : tout paragraphe d'une remarque reste dans la remarque (et pas seulement son titre).
    var quoteDepth = 0

    fun baseKind(): RKind = when {
        activeBoxBorder != null -> RKind.BOX
        quoteDepth > 0 -> RKind.QUOTE
        else -> RKind.P
    }

    fun flush() {
        if (!empty) blocks.add(RBlock(kind, builder.toAnnotatedString(), blockFracs, blockMaths, activeBoxBorder, activeBoxBackground, if (activeBoxBorder != null) boxCount else 0, blockMathAt, blockMathColors))
        builder = AnnotatedString.Builder()
        blockFracs = LinkedHashMap()
        blockMaths = LinkedHashMap()
        blockMathAt = LinkedHashMap()
        blockMathColors = LinkedHashMap()
        empty = true
        for (j in stack.indices) stack[j] = false
    }

    fun push(style: SpanStyle) {
        builder.pushStyle(style)
        stack.add(true)
    }

    fun appendPlain(text: String) {
        var k = 0
        while (k < text.length) {
            if (text[k] == MARK_OPEN) {
                val close = text.indexOf(MARK_CLOSE, k)
                val idx = if (close > k) text.substring(k + 1, close).toIntOrNull() else null
                if (idx != null && idx in fracs.indices) {
                    val id = "f$idx"
                    blockFracs[id] = fracs[idx]
                    builder.appendInlineContent(id, "(${fracs[idx].num})/(${fracs[idx].den})")
                    empty = false
                }
                k = if (close > k) close + 1 else k + 1
            } else {
                val nextMark = text.indexOf(MARK_OPEN, k).let { if (it < 0) text.length else it }
                var piece = SPACES_RE.replace(text.substring(k, nextMark), " ")
                if (empty) piece = piece.trimStart()
                if (piece.isNotEmpty()) {
                    builder.append(piece)
                    if (piece.isNotBlank()) empty = false
                }
                k = nextMark
            }
        }
    }

    fun appendMath(tex: String, display: Boolean) {
        val clean = normalizeTex(tex)
        if (clean.isEmpty()) return
        if (display) {
            flush()
            kind = RKind.DISPLAY
        }
        val id = "m${mathCount++}"
        blockMaths[id] = clean
        blockMathAt[id] = builder.length
        colors.lastOrNull()?.let { blockMathColors[id] = it }
        builder.appendInlineContent(id, clean)
        empty = false
        if (display) {
            flush()
            kind = RKind.P
        }
    }

    fun appendText(raw: String) {
        val text = decode(raw)
        var last = 0
        for (m in MATH_RE.findAll(text)) {
            appendPlain(text.substring(last, m.range.first))
            val display = m.groupValues[1].isNotEmpty()
            appendMath(if (display) m.groupValues[1] else m.groupValues[2], display)
            last = m.range.last + 1
        }
        appendPlain(text.substring(last))
    }

    fun openTag(name: String, raw: String) {
        when (name) {
            "p" -> { flush(); kind = baseKind() }
            "div" -> {
                val border = BORDER_RE.find(raw)?.let { hexColor(it.groupValues[1]) }?.let { adaptContentBackground(it) }
                val background = BG_RE.find(raw)?.let { hexColor(it.groupValues[1]) }?.let { adaptContentBackground(it) }
                if (border != null) {
                    flush()
                    boxCount++
                    activeBoxBorder = border
                    activeBoxBackground = background
                    kind = RKind.BOX
                } else {
                    flush()
                    kind = if (activeBoxBorder != null) RKind.BOX else RKind.P
                }
            }
            "h1", "h2", "h3" -> { flush(); kind = RKind.H }
            "blockquote" -> { flush(); quoteDepth++; kind = RKind.QUOTE }
            "ul" -> { ordered.add(false); counters.add(0) }
            "ol" -> { ordered.add(true); counters.add(0) }
            "li" -> {
                flush()
                kind = RKind.LI
                if (counters.isNotEmpty()) counters[counters.lastIndex] = counters.last() + 1
                val n = counters.lastOrNull() ?: 1
                builder.append(if (ordered.lastOrNull() == true) "$n. " else "• ")
            }
            "br" -> builder.append("\n")
            "strong", "b" -> push(SpanStyle(fontWeight = FontWeight.Bold))
            "em", "i" -> push(SpanStyle(fontStyle = FontStyle.Italic))
            "u" -> push(SpanStyle(textDecoration = TextDecoration.Underline))
            "s", "strike", "del" -> push(SpanStyle(textDecoration = TextDecoration.LineThrough))
            "sup" -> push(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em))
            "sub" -> push(SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.75.em))
            "mark" -> push(SpanStyle(background = KalynoHighlight))
            "span", "font" -> {
                val color = COLOR_RE.find(raw)?.let { hexColor(it.groupValues[1]) }?.let { adaptContentText(it) }
                val bg = BG_RE.find(raw)?.let { hexColor(it.groupValues[1]) }?.let { adaptContentBackground(it) }
                if (color != null || bg != null) {
                    push(SpanStyle(color = color ?: Color.Unspecified, background = bg ?: Color.Unspecified))
                    if (color != null) { colors.add(color); colored.add(stack.size) }
                } else {
                    stack.add(false)
                }
            }
            else -> stack.add(false)
        }
    }

    fun closeTag(name: String) {
        when (name) {
            "p", "h1", "h2", "h3", "li" -> { flush(); kind = baseKind() }
            "blockquote" -> { flush(); if (quoteDepth > 0) quoteDepth--; kind = baseKind() }
            "div" -> { flush(); activeBoxBorder = null; activeBoxBackground = null; kind = RKind.P }
            "ul", "ol" -> {
                if (ordered.isNotEmpty()) ordered.removeAt(ordered.lastIndex)
                if (counters.isNotEmpty()) counters.removeAt(counters.lastIndex)
            }
            "br" -> {}
            else -> if (stack.isNotEmpty()) {
                if (colored.lastOrNull() == stack.size) {
                    colored.removeAt(colored.lastIndex)
                    colors.removeAt(colors.lastIndex)
                }
                val pushed = stack.removeAt(stack.lastIndex)
                if (pushed) builder.pop()
            }
        }
    }

    var i = 0
    while (i < src.length) {
        if (src[i] == '<') {
            val end = src.indexOf('>', i)
            if (end < 0) {
                appendText(src.substring(i))
                break
            }
            val raw = src.substring(i + 1, end).trim()
            i = end + 1
            val closing = raw.startsWith("/")
            val name = raw.removePrefix("/").trimEnd('/').trim().takeWhile { it.isLetterOrDigit() }.lowercase()
            if (closing) closeTag(name) else openTag(name, raw)
        } else {
            val next = src.indexOf('<', i).let { if (it < 0) src.length else it }
            appendText(src.substring(i, next))
            i = next
        }
    }
    flush()
    return blocks
}

private const val MIN_MATH_SCALE = 0.72f

/** Largeur naturelle d'une formule, en pixels (0 si elle est refusée). */
private fun mathWidth(tex: String, sizePx: Float): Int =
    buildDrawable(tex, sizePx, 0).first?.intrinsicWidth ?: 0

/** Coupe un paragraphe autour des formules trop larges : chacune devient un bloc centré. */
private fun splitWide(block: RBlock, wide: Set<String>): List<RBlock> {
    val parts = ArrayList<RBlock>()
    var start = 0
    fun addText(end: Int) {
        if (end <= start) return
        val text = block.text.subSequence(start, end)
        val maths = block.maths.filterKeys { it !in wide && (block.mathAt[it] ?: -1) in start until end }
        // Une ponctuation restée seule ne fait pas une ligne.
        if (maths.isEmpty() && text.text.all { it.isWhitespace() || it in ".,;" }) return
        parts.add(RBlock(
            block.kind, text, block.fracs, maths, block.boxBorder, block.boxBackground, block.box,
            block.mathAt.filterKeys { it in maths }.mapValues { it.value - start }, block.mathColors
        ))
    }
    for (id in wide.sortedBy { block.mathAt[it] }) {
        val at = block.mathAt[id] ?: continue
        val tex = block.maths[id] ?: continue
        addText(at)
        val formula = AnnotatedString.Builder().apply { appendInlineContent(id, tex) }.toAnnotatedString()
        parts.add(RBlock(
            RKind.DISPLAY, formula, emptyMap(), mapOf(id to tex),
            mathAt = mapOf(id to 0), mathColors = block.mathColors
        ))
        start = at + tex.length
    }
    addText(block.text.length)
    return parts
}

private val CASES_RE = Regex("""\\begin\{cases\}(.*?)\\end\{cases\}""", RegexOption.DOT_MATCHES_ALL)

// Formule d'origine d'abord ; si JLaTeXMath la refuse, on tente des écritures équivalentes.
private fun texVariants(tex: String): List<String> {
    val list = ArrayList<String>()
    list.add(tex)
    if (CASES_RE.containsMatchIn(tex)) {
        list.add(CASES_RE.replace(tex) { m ->
            val body = m.groupValues[1]
            val cols = (body.split("\\\\").maxOfOrNull { row -> row.count { it == '&' } } ?: 0) + 1
            "\\left\\{\\begin{array}{" + "l".repeat(cols) + "}" + body + "\\end{array}\\right."
        })
    }
    if (tex.contains("\\dfrac") || tex.contains("\\tfrac")) {
        list.add(tex.replace("\\dfrac", "\\frac").replace("\\tfrac", "\\frac"))
    }
    // Dernier recours : \boxed écrit en \fbox, puis formule sans couleur plutôt qu'en texte brut.
    for (variant in list.toList()) {
        if (variant.contains("\\boxed")) list.add(variant.replace("\\boxed", "\\fbox"))
    }
    for (variant in list.toList()) {
        if (TEXTCOLOR_RE.containsMatchIn(variant)) list.add(TEXTCOLOR_RE.replace(variant, ""))
    }
    return list.distinct()
}

private fun buildDrawable(tex: String, sizePx: Float, argb: Int): Pair<JLatexMathDrawable?, Throwable?> {
    var error: Throwable? = null
    for (variant in texVariants(tex)) {
        try {
            return Pair(JLatexMathDrawable.builder(variant).textSize(sizePx).color(argb).padding(1).build(), null)
        } catch (e: Throwable) {
            if (error == null) error = e
        }
    }
    android.util.Log.w("KalynoMath", "Formule non rendue : $tex", error)
    return Pair(null, error)
}

private fun buildInline(
    block: RBlock,
    color: Color,
    fontSize: TextUnit,
    density: Density,
    /** Largeur maximale d'une formule placée au milieu d'une phrase : au-delà, elle est réduite. */
    maxMathPx: Int = Int.MAX_VALUE
): Map<String, InlineTextContent> {
    val result = LinkedHashMap<String, InlineTextContent>()
    val small = (fontSize.value * 0.82f).sp

    for ((id, f) in block.fracs) {
        val widthEm = maxOf(f.num.length, f.den.length) * 0.56f + 0.6f
        result[id] = InlineTextContent(
            Placeholder(
                width = widthEm.em,
                height = 2.4.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center
            )
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(f.num, color = color, fontSize = small, lineHeight = small, maxLines = 1, softWrap = false)
                Box(Modifier.fillMaxWidth().height(1.dp).background(color))
                Text(f.den, color = color, fontSize = small, lineHeight = small, maxLines = 1, softWrap = false)
            }
        }
    }

    val sizePx = with(density) { fontSize.toPx() } * (if (block.kind == RKind.DISPLAY) 1.45f else 1.25f)
    for ((id, tex) in block.maths) {
        val (drawable, failure) = buildDrawable(tex, sizePx, (block.mathColors[id] ?: color).toArgb())
        val rawW = drawable?.intrinsicWidth ?: 0
        val rawH = drawable?.intrinsicHeight ?: 0
        // Réduction limitée pour rester lisible : au-delà, la formule défile.
        val ratio = if (rawW > maxMathPx) (maxMathPx.toFloat() / rawW).coerceAtLeast(MIN_MATH_SCALE) else 1f
        val w = (rawW * ratio).toInt()
        val h = (rawH * ratio).toInt()
        result[id] = if (drawable != null && w > 0 && h > 0) {
            InlineTextContent(
                Placeholder(
                    width = with(density) { w.toSp() },
                    height = with(density) { h.toSp() },
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                        drawable.draw(canvas.nativeCanvas)
                    }
                }
            }
        } else {
            // Formule refusée : texte brut + raison, pour que l'admin voie exactement quoi corriger.
            val reason = failure?.message?.lineSequence()?.firstOrNull()?.take(90) ?: "rendu vide"
            InlineTextContent(
                Placeholder(
                    width = maxOf(tex.length * 0.55f, reason.length * 0.34f).em,
                    height = 2.6.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                Column {
                    Text(tex, color = color, fontSize = fontSize, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                    Text("⚠ " + reason, color = KalynoDanger, fontSize = (fontSize.value * 0.6f).sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
    return result
}

/** Affiche le contenu d'une capsule : HTML simple + formules LaTeX ($...$ et $$...$$), ou texte brut. */
@Composable
fun RichText(
    html: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    fontStyle: FontStyle = FontStyle.Normal,
    textAlign: TextAlign = TextAlign.Unspecified,
    /** false = jamais de WebView KaTeX (cellules de tableau : on reste sur JLaTeXMath, plus léger). */
    allowKatex: Boolean = true,
    /** false = espacement compact d'origine (cellules et titres de tableau). */
    courseSpacing: Boolean = true
) {
    // Interligne choisi dans le lecteur de leçon (null ailleurs : rien ne change).
    val spacing = LocalLessonLineSpacing.current
    val spacedHeight = if (spacing != null && lineHeight != TextUnit.Unspecified) lineHeight * spacing else lineHeight

    // Normalise les puissances écrites avec ^ avant de choisir le moteur d'affichage.
    val renderedHtml = remember(html) { normalizePowerNotation(withMarkdown(html)) }

    // Tableaux : rendu natif (voir ui/explorer/tables).
    if (containsTable(renderedHtml)) {
        RichTextWithTables(
            renderedHtml, color, fontSize, lineHeight,
            fontWeight, fontStyle, courseSpacing = courseSpacing
        )
        return
    }
    if (allowKatex && KATEX_ENABLED && renderedHtml.contains('$') && katexAvailable()) {
        KatexText(renderedHtml, color, fontSize, spacedHeight, fontWeight, fontStyle)
        return
    }
    if (!renderedHtml.contains('<') && !renderedHtml.contains('$')) {
        Text(text = renderedHtml, color = color, fontSize = fontSize, lineHeight = spacedHeight, fontWeight = fontWeight, fontStyle = fontStyle, textAlign = textAlign)
        return
    }
    // Les couleurs du contenu admin sont adaptées à l'analyse : on la refait si le thème change.
    val dark = KalynoThemeState.isDark
    val blocks = remember(renderedHtml, dark) { parseRich(renderedHtml) }
    // Espacements par type de bloc dans le lecteur de cours seulement ; ailleurs, 8 dp comme avant.
    val airy = courseSpacing && spacing != null
    Column {
        var i = 0
        var previous: SpacedBlock? = null
        while (i < blocks.size) {
            val grouped = (blocks[i].box != 0 && KalynoThemeState.inLesson) || blocks[i].kind == RKind.QUOTE
            val current = if (grouped) SpacedBlock.BOX else spacedKind(blocks[i])
            val gap = previous?.let { if (airy) LessonGaps.between(it, current) else 8 } ?: 0
            previous = current
            val top = Modifier.padding(top = gap.dp)
            val box = blocks[i].box
            if (box != 0 && KalynoThemeState.inLesson) {
                var j = i
                while (j < blocks.size && blocks[j].box == box) j++
                Box(top) { LessonBoxCard(blocks.subList(i, j), color, fontSize, spacedHeight, fontWeight, fontStyle, textAlign, airy) }
                i = j
            } else if (blocks[i].kind == RKind.QUOTE) {
                // Les paragraphes consécutifs d'une même remarque forment UN encadré.
                var j = i
                while (j < blocks.size && blocks[j].kind == RKind.QUOTE) j++
                Box(top) { RichQuoteGroup(blocks.subList(i, j), color, fontSize, spacedHeight, fontWeight, fontStyle, textAlign, airy) }
                i = j
            } else {
                Box(top) { RichBlockView(blocks[i], color, fontSize, spacedHeight, fontWeight, fontStyle, textAlign, airy = airy) }
                i++
            }
        }
        if (KalynoThemeState.inLesson) NumberLines(remember(blocks) { intervalsIn(blocks.joinToString("\n") { it.text.text }) }, if (airy) LessonGaps.PARAGRAPH else 8)
    }
}

/** Paragraphe fait uniquement de formules : il s'espace comme un bloc de formule. */
private fun isFormulaOnly(block: RBlock): Boolean =
    block.maths.isNotEmpty() && block.fracs.isEmpty() &&
        block.maths.values.fold(block.text.text) { rest, tex -> rest.replaceFirst(tex, "") }.isBlank()

private fun spacedKind(block: RBlock): SpacedBlock = when {
    block.kind == RKind.DISPLAY -> SpacedBlock.FORMULA
    block.kind == RKind.LI -> SpacedBlock.LIST_ITEM
    block.kind == RKind.H -> SpacedBlock.HEADING
    isFormulaOnly(block) -> SpacedBlock.FORMULA
    else -> SpacedBlock.PARAGRAPH
}

private class Interval(val label: String, val from: Float, val to: Float, val fromIn: Boolean, val toIn: Boolean)

// « [−3 ; 5[ » : bornes numériques uniquement ([a ; b] est ignoré)
private val INTERVAL_RE = Regex("([\\[\\]])\\s*([−-]?\\d+(?:,\\d+)?)\\s*;\\s*([−-]?\\d+(?:,\\d+)?)\\s*([\\[\\]])")

private fun intervalsIn(text: String): List<Interval> =
    INTERVAL_RE.findAll(text).mapNotNull { m ->
        val (open, a, b, close) = m.destructured
        val from = a.replace('−', '-').replace(',', '.').toFloat()
        val to = b.replace('−', '-').replace(',', '.').toFloat()
        if (from < to) Interval(m.value, from, to, open == "[", close == "]") else null
    }.distinctBy { listOf(it.from, it.to, it.fromIn, it.toIn) }.take(4).toList()

/** Droites graduées des intervalles cités, à la même échelle : point plein = borne incluse, creux = exclue. */
@Composable
private fun NumberLines(intervals: List<Interval>, gap: Int) {
    if (intervals.isEmpty()) return
    val min = intervals.minOf { it.from }
    val span = intervals.maxOf { it.to } - min
    val axis = KalynoText
    val hole = KalynoBackground
    intervals.forEachIndexed { index, interval ->
        val tint = if (index % 2 == 0) KalynoBlue else Color(0xFF12A875)
        Column(Modifier.padding(top = gap.dp)) {
            Text(interval.label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                val y = size.height / 2
                val pad = 16.dp.toPx()
                fun x(v: Float) = pad + (v - min) / span * (size.width - 2 * pad)
                drawLine(axis, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                drawLine(tint, Offset(x(interval.from), y), Offset(x(interval.to), y), 4.dp.toPx())
                listOf(interval.from to interval.fromIn, interval.to to interval.toIn).forEach { (v, included) ->
                    drawCircle(tint, 6.dp.toPx(), Offset(x(v), y))
                    if (!included) drawCircle(hole, 3.5.dp.toPx(), Offset(x(v), y))
                }
            }
        }
    }
}

/**
 * Encadré du cours en carte, dans le lecteur de leçon. La teinte suit la couleur de bordure choisie par l'admin
 * (vert, orange, sinon bleu) ; son fond d'origine est ignoré pour rester lisible en clair comme en sombre.
 */
@Composable
private fun LessonBoxCard(blocks: List<RBlock>, color: Color, fontSize: TextUnit, lineHeight: TextUnit, fontWeight: FontWeight, fontStyle: FontStyle, textAlign: TextAlign, airy: Boolean) {
    val border = blocks.first().boxBorder ?: KalynoBlue
    val first = blocks.first().text.text.trim()
    val purple = border.red > border.green && border.blue > border.green
    val (accent, mark) = when {
        purple -> Color(0xFF8B5CF6) to "★"
        first.startsWith("Remarque", true) || first.startsWith("Attention", true) ||
            (border.red > border.blue && border.red >= border.green) -> Color(0xFFF59E0B) to "!"
        border.green > border.blue && border.green > border.red -> Color(0xFF12A875) to "✓"
        else -> KalynoBlue to "i"
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.10f), shape)
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(if (airy) LessonGaps.BOX_PADDING.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(28.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
            Text(mark, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            blocks.forEachIndexed { index, block ->
                // Première ligne courte : c'est le titre de l'encadré
                val title = index == 0 && blocks.size > 1 && first.length <= 60
                val row = if (purple && block.kind == RKind.LI) {
                    Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.35f)).padding(vertical = 3.dp, horizontal = 4.dp)
                } else Modifier
                val gap = if (index == 0) 0 else if (airy) LessonGaps.between(spacedKind(blocks[index - 1]), spacedKind(block), insideBox = true) else 6
                Box(Modifier.padding(top = gap.dp).then(row)) { RichBlockView(
                    if (block.kind == RKind.BOX) RBlock(RKind.P, block.text, block.fracs, block.maths, mathAt = block.mathAt, mathColors = block.mathColors) else block, if (title) accent else color, fontSize, lineHeight,
                    if (title) FontWeight.Bold else fontWeight, fontStyle, textAlign, airy = airy
                ) }
            }
        }
    }
}

/** Remarque (« Distinction importante », « À distinguer »…) : un seul encadré teinté, barre d'accent à gauche. */
@Composable
private fun RichQuoteGroup(blocks: List<RBlock>, color: Color, fontSize: TextUnit, lineHeight: TextUnit, fontWeight: FontWeight, fontStyle: FontStyle, textAlign: TextAlign, airy: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoBlue.copy(alpha = 0.08f))
            .accentBar(KalynoBlue, 4.dp)
    ) {
        val inner = LessonGaps.BOX_PADDING.dp
        Column(
            Modifier.weight(1f).padding(
                // À gauche : la marge intérieure s'ajoute à la barre d'accent de 4 dp.
                start = if (airy) inner + 4.dp else 16.dp,
                end = if (airy) inner else 12.dp,
                top = if (airy) inner else 10.dp,
                bottom = if (airy) inner else 10.dp
            )
        ) {
            blocks.forEachIndexed { index, block ->
                val gap = if (index == 0) 0 else if (airy) LessonGaps.between(spacedKind(blocks[index - 1]), spacedKind(block), insideBox = true) else 6
                Box(Modifier.padding(top = gap.dp)) {
                    RichBlockView(block, color, fontSize, lineHeight, fontWeight, fontStyle, textAlign, plainQuote = true, airy = airy)
                }
            }
        }
    }
}

/** Barre d'accent à gauche, dessinée sur la hauteur réelle du contenu (sans mesure intrinsèque). */
private fun Modifier.accentBar(color: Color, width: Dp): Modifier =
    drawBehind { drawRect(color, size = Size(width.toPx(), size.height)) }

@Composable
private fun RichBlockView(block: RBlock, color: Color, fontSize: TextUnit, lineHeight: TextUnit, fontWeight: FontWeight, fontStyle: FontStyle, textAlign: TextAlign, plainQuote: Boolean = false, airy: Boolean = false) {
    val density = LocalDensity.current
    val screenDp = LocalConfiguration.current.screenWidthDp
    val available = with(density) { (screenDp - 96).coerceAtLeast(160).dp.roundToPx() }
    // Formules trop larges pour la phrase (le titre d'une liste numérotée reste avec sa puce).
    val wide = remember(block, fontSize, density, available) {
        if (block.kind == RKind.DISPLAY || block.kind == RKind.LI || block.kind == RKind.BOX || block.maths.isEmpty()) emptySet()
        else {
            val sizePx = with(density) { fontSize.toPx() } * 1.25f
            block.maths.filter { (id, tex) ->
                block.text.text.length > tex.length && id in block.mathAt && mathWidth(tex, sizePx) > available
            }.keys
        }
    }
    if (wide.isNotEmpty()) {
        Column {
            val parts = splitWide(block, wide)
            parts.forEachIndexed { index, part ->
                val gap = if (index == 0) 0 else if (airy) LessonGaps.between(spacedKind(parts[index - 1]), spacedKind(part)) else 6
                Box(Modifier.padding(top = gap.dp)) {
                    RichBlockView(part, color, fontSize, lineHeight, fontWeight, fontStyle, textAlign, plainQuote, airy)
                }
            }
        }
        return
    }
    // Un texte fait seulement de formules garde sa taille et défile ; dans une phrase, une formule trop
    // large est réduite. Pas de BoxWithConstraints ici : les tableaux mesurent ce contenu à l'avance.
    val formulaOnly = isFormulaOnly(block)
    val maxMathPx = available
    val inline = remember(block, color, fontSize, density, maxMathPx) {
        buildInline(block, color, fontSize, density, maxMathPx)
    }
    val heading = block.kind == RKind.H
    val size = if (heading) (fontSize.value * 1.2f).sp else fontSize
    // Avec des formules, l'interligne fixe n'est gardé (dans le lecteur) que si elles tiennent dans la ligne.
    val hasInline = block.fracs.isNotEmpty() || block.maths.isNotEmpty()
    val fits = LocalLessonLineSpacing.current != null && block.fracs.isEmpty() &&
        lineHeight != TextUnit.Unspecified &&
        inline.values.all { it.placeholder.height.isSp && it.placeholder.height.value <= lineHeight.value }
    val lh = if (hasInline && !fits) TextUnit.Unspecified else lineHeight
    // Un lineHeight « Unspecified » reprendrait celui du thème : on l'efface aussi du style,
    // sinon les fractions et racines chevauchent les lignes voisines.
    val textStyle = if (hasInline && !fits) LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified)
        else LocalTextStyle.current
    val text: @Composable () -> Unit = {
        Text(
            style = textStyle,
            text = block.text,
            inlineContent = inline,
            color = color,
            fontSize = size,
            lineHeight = lh,
            fontWeight = if (heading) FontWeight.Bold else fontWeight,
            fontStyle = fontStyle,
            textAlign = textAlign
        )
    }
    val body: @Composable () -> Unit = {
        if (formulaOnly && block.kind != RKind.DISPLAY) {
            Box(Modifier.horizontalScroll(rememberScrollState())) { text() }
        } else text()
    }
    // Dans un encadré de remarque, le paragraphe se dessine seul : l'encadré porte déjà la barre d'accent.
    when (if (plainQuote && block.kind == RKind.QUOTE) RKind.P else block.kind) {
        RKind.QUOTE -> Box(Modifier.accentBar(KalynoBlue, 3.dp).padding(start = 13.dp)) { body() }
        RKind.LI -> Box(Modifier.padding(start = 8.dp)) { body() }
        RKind.DISPLAY -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.horizontalScroll(rememberScrollState())) { body() }
        }
        RKind.BOX -> {
            val shape = RoundedCornerShape(10.dp)
            Column(
                Modifier.fillMaxWidth()
                    .background(block.boxBackground ?: Color.Transparent, shape)
                    .border(1.dp, block.boxBorder ?: KalynoBlue, shape)
                    .padding(if (airy) LessonGaps.BOX_PADDING.dp else 10.dp)
            ) { body() }
        }
        else -> body()
    }
}
