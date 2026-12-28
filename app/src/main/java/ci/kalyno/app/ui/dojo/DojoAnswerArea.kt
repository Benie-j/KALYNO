package ci.kalyno.app.ui.dojo

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.dojo.ExerciseKind
import ci.kalyno.app.ui.quiz.KalynoChoiceCard
import ci.kalyno.app.ui.quiz.QuizColors

/**
 * Zone de réponse du Dojo : elle s'adapte à l'état de la carte.
 * - [DojoExercise.requiresFreeInput] faux : cartes de choix (QCM) ;
 * - vrai : les choix disparaissent, un champ texte prend leur place (la validation passe par le bouton fixe du bas).
 * Composable sans état propre : tout vient de [DojoUiState], rien n'est recalculé à la recomposition.
 */
@Composable
internal fun ColumnScope.DojoAnswerArea(
    state: DojoUiState,
    exercise: DojoExercise,
    onToggleChoice: (Int) -> Unit,
    onTyped: (String) -> Unit,
    onSubmit: () -> Unit,
    onHaptic: () -> Unit,
    onTableCell: (String, String) -> Unit = { _, _ -> }
) {
    val locked = state.result != null

    // Tableau à compléter : jamais une saisie libre, ni une liste de choix
    val table = exercise.table
    if (exercise.kind == ExerciseKind.TABLE && table != null) {
        val answers = exercise.tableAnswers
        // Les bonnes réponses ne sont transmises à l'écran qu'après la validation
        val expected = if (state.result != null && answers != null) {
            answers.byKey.mapValues { it.value.joinToString(" / ") }
        } else {
            emptyMap()
        }
        DojoTableArea(
            table = table,
            typed = state.tableTyped,
            grade = state.result?.table,
            expected = expected,
            onCellChange = onTableCell
        )
        return
    }

    Crossfade(
        targetState = exercise.requiresFreeInput,
        animationSpec = tween(220),
        label = "dojoAnswerMode"
    ) { freeInput ->
        if (freeInput) {
            FreeInputField(
                value = state.typed,
                locked = locked,
                correct = state.result?.correct,
                onValueChange = onTyped,
                onSubmit = onSubmit
            )
        } else {
            ChoiceList(
                state = state,
                exercise = exercise,
                locked = locked,
                onToggleChoice = onToggleChoice,
                onHaptic = onHaptic
            )
        }
    }
}

@Composable
private fun AnswerLabel(text: String) {
    Text(
        text = text,
        color = QuizColors.Muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp
    )
}

@Composable
private fun FreeInputField(
    value: String,
    locked: Boolean,
    correct: Boolean?,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    // Après validation : une icône Check / Close confirme le résultat directement dans le champ
    val trailing: (@Composable () -> Unit)? = if (correct == null) null else {
        {
            val ok = correct == true
            Icon(
                imageVector = if (ok) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                tint = if (ok) QuizColors.CorrectBorder else QuizColors.WrongBorder
            )
        }
    }
    Column {
        if (!locked) {
            AnswerLabel("TA RÉPONSE")
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp),
            enabled = !locked,
            // Multi-ligne : Entrée = retour à la ligne, le champ grandit avec le texte (aucune coupe) et,
            // une fois validé, la réponse complète reste affichée. La validation passe par le bouton du bas.
            singleLine = false,
            minLines = 2,
            shape = RoundedCornerShape(16.dp),
            textStyle = TextStyle(fontFamily = ci.kalyno.app.ui.theme.KalynoFont, fontSize = 20.sp, fontWeight = FontWeight.Bold),
            placeholder = {
                Text(
                    "Écris ta réponse ici…",
                    color = QuizColors.Muted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            trailingIcon = trailing,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            colors = OutlinedTextFieldDefaults.colors(
                // Au focus : fond teinté teal + bordure épaisse teal (l'élève voit où il écrit)
                focusedContainerColor = QuizColors.SelectedBg,
                unfocusedContainerColor = QuizColors.Surface,
                disabledContainerColor = when (correct) {
                    true -> QuizColors.CorrectBg
                    false -> QuizColors.WrongBg
                    null -> QuizColors.Surface // pas encore validé
                },
                focusedBorderColor = QuizColors.Primary,
                unfocusedBorderColor = QuizColors.Border,
                disabledBorderColor = when (correct) {
                    true -> QuizColors.CorrectBorder
                    false -> QuizColors.WrongBorder
                    null -> QuizColors.Border
                },
                cursorColor = QuizColors.Primary,
                focusedTextColor = QuizColors.Ink,
                unfocusedTextColor = QuizColors.Ink,
                disabledTextColor = QuizColors.Ink
            )
        )
        if (!locked) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Entrée = retour à la ligne · valide avec le bouton en bas",
                color = QuizColors.Muted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ChoiceList(
    state: DojoUiState,
    exercise: DojoExercise,
    locked: Boolean,
    onToggleChoice: (Int) -> Unit,
    onHaptic: () -> Unit
) {
    val multiple = exercise.kind == ExerciseKind.MULTIPLE_CHOICE
    Column {
        if (!locked) {
            AnswerLabel(if (multiple) "COCHE TOUTES LES BONNES RÉPONSES" else "CHOISIS UNE RÉPONSE")
            Spacer(Modifier.height(10.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            exercise.item.choices.forEachIndexed { i, choice ->
                KalynoChoiceCard(
                    letter = ('A'.code + i).toChar().toString(),
                    text = choice,
                    selected = i in state.selected,
                    locked = locked,
                    // La bonne réponse n'est révélée qu'après la validation
                    isCorrect = locked && i in exercise.correctIndices,
                    multiple = multiple,
                    onClick = {
                        onHaptic()
                        onToggleChoice(i)
                    }
                )
            }
        }
    }
}
