package ci.kalyno.app.ui.exercises

import ci.kalyno.app.ui.theme.KalynoCardBrush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.IntrinsicSize
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.ConfettiBurst
import ci.kalyno.app.ui.components.DriftingBlob
import ci.kalyno.app.ui.components.KalynoAurora
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.components.KalynoRing
import ci.kalyno.app.ui.components.ShimmerBlock
import ci.kalyno.app.ui.components.bouncyClick
import ci.kalyno.app.ui.components.entrance
import ci.kalyno.app.ui.components.rememberCountUp
import ci.kalyno.app.ui.components.rememberHaptic
import ci.kalyno.app.ui.components.sheen
import ci.kalyno.app.ui.explorer.RichText
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoCorrectText
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoPurple
import ci.kalyno.app.ui.theme.KalynoRetry
import ci.kalyno.app.ui.theme.KalynoTealDark
import ci.kalyno.app.ui.theme.KalynoText
import ci.kalyno.app.ui.theme.KalynoYellow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// Saisie des réponses d'un exercice (QCM, tableau, texte libre, étapes) et barre du bas.
// Extrait de ExercisesUi.kt pour garder des fichiers lisibles ; le code n'a pas changé.
@Composable
internal fun QcmAnswer(
    choices: JSONArray,
    selected: Set<Int>,
    onToggle: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sélectionne la ou les propositions correctes.",
                color = KalynoMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${selected.size} choisie(s)",
                color = KalynoBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        for (i in 0 until choices.length()) {
            ChoiceOption(
                letter = "ABCDEFGH"[i % 8].toString(),
                html = choices.optString(i),
                checked = i in selected,
                onToggle = { onToggle(i) }
            )
        }

        if (choices.length() == 0) {
            Text(
                text = "Aucune proposition disponible pour cet exercice.",
                color = KalynoDanger,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun ChoiceOption(
    letter: String,
    html: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val haptic = rememberHaptic()
    val shape = RoundedCornerShape(16.dp)
    val container by animateColorAsState(
        targetValue = if (checked) KalynoBlueSoft else KalynoSurface,
        animationSpec = tween(160),
        label = "choiceContainer"
    )
    val border by animateColorAsState(
        targetValue = if (checked) KalynoBlue else KalynoOutline,
        animationSpec = tween(160),
        label = "choiceBorder"
    )
    val badge by animateColorAsState(
        targetValue = if (checked) KalynoBlue else KalynoBlueSoft,
        animationSpec = tween(160),
        label = "choiceBadge"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClick(shape = shape) {
                haptic()
                onToggle()
            }
            .background(container)
            .border(if (checked) 1.5.dp else 1.dp, border, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(badge),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                KalynoSvgIcon(name = "check", size = 18.dp, tint = Color.White)
            } else {
                Text(
                    text = letter,
                    color = KalynoBlue,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f)) {
            RichText(
                html = html,
                color = KalynoText,
                fontSize = 16.sp,
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
internal fun TableAnswer(
    payload: JSONObject,
    answers: Map<String, String>,
    onAnswer: (String, String) -> Unit
) {
    val front = payload.optJSONObject("table_front") ?: JSONObject()
    val rows = front.optJSONArray("rows") ?: JSONArray()
    val blankKeys = blankKeysOf(rows)
    val filled = blankKeys.count { !answers[it].isNullOrBlank() }
    val tableProgress = if (blankKeys.isEmpty()) 0f else filled.toFloat() / blankKeys.size.toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Renseigne les cellules manquantes pour compléter le tableau.",
            color = KalynoMuted,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(KalynoBlueSoft)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PROGRESSION DU TABLEAU",
                    color = KalynoMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "$filled / ${blankKeys.size}",
                    color = KalynoBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            KalynoProgressBar(progress = tableProgress, height = 7.dp, track = KalynoSurface)
        }

        ResponsiveTable(rows, answers, onAnswer)

        if (rows.length() == 0) {
            Text(
                text = "Le tableau ne contient aucune ligne.",
                color = KalynoDanger,
                fontSize = 14.sp
            )
        }
    }
}

/** Largeur minimale d'une colonne lisible ; en dessous, chaque ligne du tableau devient un bloc vertical. */
private val MIN_TABLE_COLUMN = 150.dp

@Composable
private fun ResponsiveTable(
    rows: JSONArray,
    answers: Map<String, String>,
    onAnswer: (String, String) -> Unit
) {
    val lines = List(rows.length()) { r ->
        val row = rows.optJSONArray(r) ?: JSONArray()
        List(row.length()) { c -> row.optJSONObject(c) ?: JSONObject() }
    }
    val columns = lines.maxOfOrNull { it.size } ?: return
    // La première ligne sert d'en-tête seulement si elle ne contient aucune case à remplir
    val header = lines.firstOrNull()?.takeIf { first ->
        lines.size > 1 && first.none { it.optString("type") == "blank" }
    }
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val wide = maxWidth >= MIN_TABLE_COLUMN * columns * fontScale

        Column(verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 16.dp)) {
            lines.forEachIndexed { index, line ->
                // Ligne incomplète faite uniquement de cases : elle se range sous les dernières colonnes
                val missing = columns - line.size
                val shift = if (line.all { it.optString("type") == "blank" }) missing else 0

                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repeat(shift) { Spacer(Modifier.weight(1f)) }
                        line.forEach { cell ->
                            TableCellItem(cell, null, answers, onAnswer, Modifier.weight(1f))
                        }
                        repeat(missing - shift) { Spacer(Modifier.weight(1f)) }
                    }
                } else if (header == null || index > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEachIndexed { c, cell ->
                            val title = header?.getOrNull(c + shift)?.optString("value")
                            TableCellItem(cell, title, answers, onAnswer, Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    // Écran étroit : la première case de l'en-tête peut porter la phrase à analyser
                    header.firstOrNull()?.takeIf { it.optString("value").isNotBlank() }?.let {
                        TableCellItem(it, null, answers, onAnswer, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCellItem(
    cell: JSONObject,
    title: String?,
    answers: Map<String, String>,
    onAnswer: (String, String) -> Unit,
    modifier: Modifier
) {
    if (cell.optString("type") == "blank") {
        val key = cell.optString("key")
        OutlinedTextField(
            value = answers[key] ?: "",
            onValueChange = { onAnswer(key, it) },
            label = { Text(title?.takeIf { it.isNotBlank() } ?: "Réponse") },
            modifier = modifier,
            shape = RoundedCornerShape(12.dp),
            colors = kalynoFieldColors()
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(KalynoCardBrush)
                .border(1.dp, KalynoOutline, RoundedCornerShape(12.dp))
                .padding(12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            RichText(
                html = cell.optString("value"),
                color = KalynoText,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
internal fun FreeTextAnswer(
    reasoning: String,
    onReasoning: (String) -> Unit,
    answer: String,
    onAnswer: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepField(
            number = "1",
            title = "TON RAISONNEMENT",
            hint = "Explique les étapes de ta réflexion. Cette partie aide à comprendre ta méthode.",
            placeholder = "Comment as-tu procédé ?",
            value = reasoning,
            minLines = 3,
            onValueChange = onReasoning
        )
        StepField(
            number = "2",
            title = "TA RÉPONSE FINALE",
            hint = "Présente clairement le résultat auquel tu es arrivé.",
            placeholder = "Écris ta réponse ici…",
            value = answer,
            minLines = 5,
            onValueChange = onAnswer
        )
    }
}

@Composable
private fun StepField(
    number: String,
    title: String,
    hint: String,
    placeholder: String,
    value: String,
    minLines: Int,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(KalynoBlue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = number,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = KalynoBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
        Text(text = hint, color = KalynoMuted, fontSize = 13.sp, lineHeight = 18.sp)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            minLines = minLines,
            placeholder = { Text(placeholder) },
            shape = RoundedCornerShape(16.dp),
            colors = kalynoFieldColors()
        )
    }
}

// ---------------------------------------------------------------------------
// Pied de page fixe : le bouton reste sous le pouce
// ---------------------------------------------------------------------------

@Composable
internal fun SolveFooter(
    loading: Boolean,
    error: String?,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KalynoCardBrush)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(KalynoOutline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (error != null) {
                Text(
                    text = error,
                    color = KalynoDanger,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KalynoDangerSoft)
                        .padding(12.dp)
                )
            }
            if (loading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThinkingDots()
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "L'IA analyse ta réponse…",
                        color = KalynoMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            KalynoPrimaryButton(
                label = if (loading) "ANALYSE EN COURS…" else "VÉRIFIER MA RÉPONSE",
                onClick = onSubmit,
                enabled = !loading,
                height = 54.dp
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Bilan
// ---------------------------------------------------------------------------
