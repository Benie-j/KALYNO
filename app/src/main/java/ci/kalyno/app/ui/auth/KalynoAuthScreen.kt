package ci.kalyno.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.*

@Composable
fun KalynoAuthScreen(
    onGoogleClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    emailStage: EmailStage? = null,
    pendingEmail: String = "",
    @Suppress("UNUSED_PARAMETER") onStartEmailFlow: () -> Unit = {},
    onSendEmail: (String) -> Unit = {},
    onVerifyCode: (String) -> Unit = {},
    onCancelEmailFlow: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onPrivacyClick: () -> Unit = {},
    isLoading: Boolean = false,
    errorMessage: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) {
                Text("Retour", color = KalynoMuted)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("KALYNO", color = KalynoBlue, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Prépare tes examens et concours, à ton rythme.",
            color = KalynoMuted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Column(Modifier.widthIn(max = 420.dp)) {
            AuthMethodSection(
                emailStage = emailStage,
                pendingEmail = pendingEmail,
                isLoading = isLoading,
                errorMessage = errorMessage,
                onStartEmailFlow = onStartEmailFlow,
                onSendEmail = onSendEmail,
                onVerifyCode = onVerifyCode,
                onCancelEmailFlow = onCancelEmailFlow,
                onGoogleClick = onGoogleClick,
                googleLabel = "Continuer avec Google"
            )
        }
    }
}
