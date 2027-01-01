package ci.kalyno.app.ui.explorer

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import ci.kalyno.app.ui.theme.KalynoCardBrush
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningCapsule
import ci.kalyno.app.data.LearningCard
import ci.kalyno.app.data.LearningFigure
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow
import kotlinx.coroutines.delay
import java.text.Normalizer

// ===========================================================================
// MODÈLE : un bloc de leçon = une "capsule" publiée par l'admin
// ===========================================================================

enum class LessonBlockType {
    /** Introduction (paragraphe d'accroche, sous le titre de la leçon). */
    INTRO,

    /** Texte explicatif aéré. */
    TEXT,

    /** Formule ou Règle d'Or : fond teinté doux, bordure accentuée. */
    RULE,

    /** Astuce : accent orange chaleureux. */
    TIP,

    /** Piège à éviter : accent orange chaleureux, variante alerte. */
    PITFALL
}

data class LessonBlock(
    val id: String,
    val type: LessonBlockType,
    val title: String?,
    /** Paragraphes déjà découpés (séparés par une ligne vide dans le back-end). */
    val paragraphs: List<String>,
    /** Figures du bloc : à l'endroit des repères [[figure:id]] du texte, sinon sous le texte (vide par défaut). */
    val figures: List<LearningFigure> = emptyList(),
    /** Questions « Teste-toi » affichées à la fin du bloc (QCM du bloc ; vide s'il n'y en a pas, et toujours vide pour l'introduction). */
    val checkCards: List<LearningCard> = emptyList(),
    /**
     * Questions portant sur toute la leçon, rattachées au bloc d'introduction : elles ne s'affichent pas sous
     * l'introduction (l'élève n'a encore rien lu) mais à la fin de la leçon.
     */
    val reviewCards: List<LearningCard> = emptyList()
) {
    /** Texte et figures dans l'ordre d'affichage (voir [layoutBodyWithFigures]). */
    val layout: BodyLayout = layoutBodyWithFigures(paragraphs, figures)
}

/**
 * Transforme une capsule admin en bloc d'UI.
 *
 * 1) Si l'admin a renseigné `kind`, c'est lui qui décide.
 * 2) Sinon (back-end pas encore à jour), on devine d'après le début du titre :
 *    "Formule…", "Règle…", "Astuce…", "Piège…", "Attention…", "Intro…".
 */
fun LearningCapsule.toLessonBlock(): LessonBlock {
    val fromKind = when (kind.normalizedKey()) {
        "intro", "introduction", "title", "titre" -> LessonBlockType.INTRO
        "rule", "regle", "regle_d_or", "regledor", "formula", "formule" -> LessonBlockType.RULE
        "tip", "astuce", "conseil" -> LessonBlockType.TIP
        "pitfall", "piege", "warning", "attention" -> LessonBlockType.PITFALL
        else -> null
    }

    val titleKey = title.normalizedKey()
    val type = fromKind ?: when {
        titleKey.startsWith("formule") || titleKey.startsWith("regle") -> LessonBlockType.RULE
        titleKey.startsWith("astuce") || titleKey.startsWith("conseil") -> LessonBlockType.TIP
        titleKey.startsWith("piege") || titleKey.startsWith("attention") ||
            titleKey.startsWith("erreur") -> LessonBlockType.PITFALL
        titleKey.startsWith("intro") -> LessonBlockType.INTRO
        else -> LessonBlockType.TEXT
    }

    // Titre purement générique ("Astuce") : le label du bloc suffit, on évite le doublon.
    val displayTitle = title.trim().takeIf { it.isNotEmpty() && titleKey !in GENERIC_TITLES }

    return LessonBlock(
        id = id,
        type = type,
        title = displayTitle,
        paragraphs = if (body.contains('<')) {
            listOf(body.trim()).filter { it.isNotEmpty() }
        } else {
            body.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        },
        figures = figures,
        checkCards = if (type == LessonBlockType.INTRO) emptyList() else miniCheckCards(),
        reviewCards = if (type == LessonBlockType.INTRO) reviewCards() else emptyList()
    )
}

private val GENERIC_TITLES = setOf(
    "astuce", "conseil", "piege", "piege_a_eviter", "regle", "regle_d_or", "formule",
    "introduction", "intro", "attention"
)

private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")

/** minuscules, sans accents, espaces/apostrophes -> "_" (ex. "Règle d'Or" -> "regle_d_or"). */
private fun String.normalizedKey(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')

// ===========================================================================
// ANIMATION D'APPARITION (fondu + glissement vers le haut)
// ===========================================================================

/**
 * Fait apparaître [content] avec `fadeIn` + `slideInVertically`, en cascade selon [index].
 *
 * [revealed] mémorise les blocs déjà montrés : on ne rejoue pas l'animation si l'écran est
 * recomposé (rotation, retour du clavier…). L'espacement [bottomSpace] est DANS le bloc animé
 * pour que les blocs encore invisibles ne créent pas de trous.
 */
@Composable
fun RevealOnAppear(
    id: String,
    index: Int,
    revealed: MutableSet<String>,
    modifier: Modifier = Modifier,
    bottomSpace: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val visibleState = remember(id) { MutableTransitionState(id in revealed) }

    LaunchedEffect(id) {
        if (!visibleState.currentState) {
            delay(index.coerceAtMost(MAX_STAGGERED_BLOCKS) * STAGGER_MS)
            visibleState.targetState = true
            revealed.add(id)
        }
    }

    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(durationMillis = 420)) +
            slideInVertically(animationSpec = tween(durationMillis = 420)) { fullHeight -> fullHeight / 5 }
    ) {
        Box(modifier = Modifier.padding(bottom = bottomSpace)) { content() }
    }
}

private const val STAGGER_MS = 90L
private const val MAX_STAGGERED_BLOCKS = 8

// ===========================================================================
// BOUTON RETOUR (partagé par les écrans Discipline et Leçon)
// ===========================================================================

@Composable
fun ExplorerBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = rememberHaptic()
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(KalynoCardBrush)
            .border(1.dp, KalynoOutline, CircleShape)
            .clickable {
                haptic()
                onClick()
            }
            .semantics { contentDescription = "Retour" },
        contentAlignment = Alignment.Center
    ) {
        Text(text = "←", color = KalynoText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

// ===========================================================================
// RENDU DES BLOCS
// ===========================================================================

/** Aiguillage : choisit le composant selon le type de bloc configuré par l'admin. */
@Composable
fun LessonBlockView(block: LessonBlock, modifier: Modifier = Modifier) {
    when (block.type) {
        LessonBlockType.INTRO -> IntroBlock(block, modifier)
        LessonBlockType.TEXT -> {
            val key = block.title.orEmpty().normalizedKey()
            val green = ci.kalyno.app.ui.theme.KalynoCorrectText
            val style = when {
                key.startsWith("definition") -> Triple("DÉFINITION", KalynoBlue, KalynoBlueSoft)
                key.startsWith("propriete") || key.startsWith("theoreme") ->
                    Triple("PROPRIÉTÉ", green, ci.kalyno.app.ui.theme.KalynoCorrectSoft)
                key.startsWith("remarque") -> Triple("REMARQUE", KalynoAmberDeep, KalynoAmberSoft)
                key.startsWith("exemple") -> Triple("EXEMPLE", KalynoBlue, KalynoBlueSoft)
                else -> null
            }
            if (style == null) TextBlock(block, modifier) else AccentBlock(
                // Titre réduit au seul mot-clé : l'étiquette suffit
                block = if (key == style.first.normalizedKey()) block.copy(title = null) else block,
                label = style.first,
                labelColor = style.second,
                accent = style.second,
                container = style.third,
                modifier = modifier
            )
        }
        LessonBlockType.RULE -> AccentBlock(
            block = block,
            label = "FORMULE · RÈGLE D'OR",
            labelColor = KalynoBlue,
            accent = KalynoBlue,
            container = KalynoBlueSoft,
            emphasizeBody = true,
            modifier = modifier
        )
        LessonBlockType.TIP -> AccentBlock(
            block = block,
            label = "ASTUCE",
            labelColor = KalynoAmberDeep,
            accent = KalynoYellow,
            container = KalynoAmberSoft,
            modifier = modifier
        )
        LessonBlockType.PITFALL -> AccentBlock(
            block = block,
            label = "PIÈGE À ÉVITER",
            labelColor = ci.kalyno.app.ui.theme.KalynoDanger,
            accent = ci.kalyno.app.ui.theme.KalynoDanger,
            container = ci.kalyno.app.ui.theme.KalynoDangerSoft,
            modifier = modifier
        )
    }
}

/** Introduction : paragraphe d'accroche sans cadre, juste sous le titre. */
@Composable
private fun IntroBlock(block: LessonBlock, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        block.title?.let {
            Text(text = it, color = KalynoText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        BlockBody(block) { text ->
            RichText(
                html = text,
                color = KalynoMuted,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontStyle = FontStyle.Italic,
                allowKatex = false
            )
        }
    }
}

/** Texte explicatif aéré : carte blanche, grande interligne, paragraphes bien séparés. */
@Composable
private fun TextBlock(block: LessonBlock, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    // Nouveaux espacements dans le lecteur seulement (pas dans la liste des séances).
    val airy = LocalLessonLineSpacing.current != null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KalynoCardBrush, shape)
            .border(1.dp, KalynoOutline, shape)
            .padding(LessonGaps.BOX_PADDING.dp),
        verticalArrangement = Arrangement.spacedBy(if (airy) LessonGaps.PARAGRAPH.dp else 12.dp)
    ) {
        block.title?.let { SectionTitle(it) }
        BlockBody(block) { text ->
            // « Propriété », « Définition »… écrits dans le texte deviennent des cartes.
            val segments = remember(text) { splitCallouts(text) }
            segments.forEach { segment ->
                if (segment.kind == null) {
                    val extra = if (airy && LessonGaps.startsWithHeading(segment.html)) LessonGaps.SECTION_EXTRA else 0
                    Box(Modifier.padding(top = extra.dp)) {
                        RichText(segment.html, KalynoText, 15.sp, 22.sp, allowKatex = false)
                    }
                } else {
                    CalloutCard(segment, segment.kind, block.id)
                }
            }
        }
    }
}

/** Même carte que les capsules Formule / Astuce / Piège. */
@Composable
private fun CalloutCard(segment: CalloutSegment, kind: CalloutKind, blockId: String) {
    val (accent, container) = when (kind) {
        CalloutKind.PROPRIETE, CalloutKind.THEOREME ->
            ci.kalyno.app.ui.theme.KalynoCorrectText to ci.kalyno.app.ui.theme.KalynoCorrectSoft
        CalloutKind.REMARQUE, CalloutKind.ASTUCE -> KalynoAmberDeep to KalynoAmberSoft
        CalloutKind.PIEGE -> ci.kalyno.app.ui.theme.KalynoDanger to ci.kalyno.app.ui.theme.KalynoDangerSoft
        CalloutKind.DEFINITION, CalloutKind.EXEMPLE, CalloutKind.FORMULE -> KalynoBlue to KalynoBlueSoft
    }
    AccentBlock(
        block = LessonBlock(blockId, LessonBlockType.TEXT, segment.title, listOf(segment.html)),
        label = kind.label,
        labelColor = accent,
        accent = accent,
        container = container,
        emphasizeBody = kind == CalloutKind.FORMULE
    )
}

private val ROMAN_TITLE = Regex("^([IVX]+)\\s*[.)\\-–:]\\s*(.+)$")

/** Titre de section ; « II. Réunion » affiche le chiffre romain dans une pastille, sur un bandeau bleu doux. */
@Composable
private fun SectionTitle(title: String) {
    val match = ROMAN_TITLE.find(title.trim())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (match != null) KalynoBlueSoft else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        match?.let {
            Text(
                text = it.groupValues[1] + ".",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(KalynoBlue, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Text(
            text = match?.groupValues?.get(2) ?: title,
            color = KalynoText,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Bloc d'accent (Règle d'Or / Astuce / Piège) : fond teinté doux, bordure colorée
 * et barre verticale d'accent à gauche.
 */
@Composable
private fun AccentBlock(
    block: LessonBlock,
    label: String,
    labelColor: Color,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier,
    emphasizeBody: Boolean = false
) {
    val shape = RoundedCornerShape(20.dp)
    val airy = LocalLessonLineSpacing.current != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            // Barre dessinée : une mesure intrinsèque planterait dès que le texte contient un tableau.
            .drawBehind { drawRect(accent, size = Size(4.dp.toPx(), size.height)) }
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                // À gauche : la marge intérieure s'ajoute à la barre d'accent de 4 dp.
                .padding(
                    start = if (airy) (LessonGaps.BOX_PADDING + 4).dp else 22.dp,
                    end = if (airy) LessonGaps.BOX_PADDING.dp else 18.dp,
                    top = if (airy) LessonGaps.BOX_PADDING.dp else 18.dp,
                    bottom = if (airy) LessonGaps.BOX_PADDING.dp else 18.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (airy) LessonGaps.BOX_ITEM.dp else 8.dp)
        ) {
            Text(
                text = label,
                color = labelColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            block.title?.let {
                Text(
                    text = it,
                    color = KalynoText,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            BlockBody(block) { text ->
                RichText(
                    text,
                    KalynoText,
                    if (emphasizeBody) 18.sp else 15.sp,
                    if (emphasizeBody) 28.sp else 23.sp,
                    if (emphasizeBody) FontWeight.Normal else FontWeight.Normal,
                    allowKatex = false
                )
            }
        }
    }
}

/**
 * Corps d'un bloc : chaque paragraphe est dessiné par [paragraph], chaque figure à l'endroit de son
 * repère `[[figure:id]]`, puis les figures sans repère sous le texte. Les éléments restent des enfants
 * directs de la colonne appelante : l'espacement entre eux ne change pas.
 */
@Composable
private fun BlockBody(block: LessonBlock, paragraph: @Composable (String) -> Unit) {
    block.layout.pieces.forEach { piece ->
        when (piece) {
            is BodyPiece.Paragraph -> paragraph(piece.text)
            is BodyPiece.Figure -> FigureStack(listOf(piece.figure))
        }
    }
    FigureStack(block.layout.trailingFigures)
}
