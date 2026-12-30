package ci.kalyno.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*

private const val MIN_LEN = 2
private const val MAX_LEN = 16

@Composable
fun NicknameScreen(classLabel: String?, onBack: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val clean = text.trim()
    val valid = clean.length >= MIN_LEN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .stepEnter()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingHeader(step = 2, onBack = onBack)
        Spacer(Modifier.height(32.dp))
        Text(
            text = "Comment on t'appelle ?",
            color = KalynoText,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        CandidateCard(classLabel = classLabel, pseudo = clean.ifEmpty { null })
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_LEN) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Ton pseudo") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(clean) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = KalynoBlue,
                unfocusedBorderColor = KalynoOutline,
                cursorColor = KalynoBlue,
                focusedTextColor = KalynoText,
                unfocusedTextColor = KalynoText,
                focusedContainerColor = KalynoSurface,
                unfocusedContainerColor = KalynoSurface
            )
        )

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onConfirm(clean) },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KalynoBlue,
                contentColor = Color.White,
                disabledContainerColor = KalynoOutline,
                disabledContentColor = KalynoMuted
            )
        ) {
            Text("Faire mon test de départ", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
