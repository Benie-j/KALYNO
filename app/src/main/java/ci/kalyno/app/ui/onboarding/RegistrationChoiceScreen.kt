package ci.kalyno.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ci.kalyno.app.ui.theme.KalynoBackground   // #F8FAFC
import ci.kalyno.app.ui.theme.KalynoBlue         // #0F766E (Deep Teal)
import ci.kalyno.app.ui.theme.KalynoMuted        // ardoise adoucie (sous-titre)
import ci.kalyno.app.ui.theme.KalynoOutline      // bordure fine de la carte
import ci.kalyno.app.ui.theme.KalynoText         // #0F172A (Ardoise)
import ci.kalyno.app.ui.theme.KalynoTheme

/**
 * Écran d'inscription ou de connexion (compte obligatoire), affiché juste après le test de découverte.
 *
 * @param pseudo        pseudo choisi par l'élève (affiché dans le message de félicitation)
 * @param onGoogleClick appelé quand l'élève choisit « S'inscrire avec Google »
 * @param isLoading     vrai pendant la connexion Google (désactive les boutons)
 * @param errorMessage  message d'erreur éventuel à afficher sous le bouton Google
 */
@Composable
fun RegistrationChoiceScreen(
    pseudo: String,
    classLabel: String?,
    challengeResult: String?,
    onBack: () -> Unit,
    onGoogleClick: () -> Unit,
    emailStage: ci.kalyno.app.ui.auth.EmailStage? = null,
    pendingEmail: String = "",
    onStartEmailFlow: () -> Unit = {},
    onSendEmail: (String) -> Unit = {},
    onVerifyCode: (String) -> Unit = {},
    onCancelEmailFlow: () -> Unit = {},
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KalynoBackground)
            .stepEnter()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OnboardingHeader(step = 4, onBack = onBack)
            Spacer(Modifier.height(32.dp))
            Text(
                text = "Ta place est prête, $pseudo.",
                style = MaterialTheme.typography.headlineSmall,
                color = KalynoText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            CandidateCard(classLabel = classLabel, pseudo = pseudo, challengeResult = challengeResult)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Crée ton compte pour garder ta progression, même si tu changes de téléphone.",
                style = MaterialTheme.typography.bodyMedium,
                color = KalynoMuted,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
            ci.kalyno.app.ui.auth.AuthMethodSection(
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

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun RegistrationChoiceScreenPreview() {
    KalynoTheme {
        RegistrationChoiceScreen(
            pseudo = "Aya", classLabel = "Tle D", challengeResult = "4 sur 5 réussis",
            onBack = {}, onGoogleClick = {}
        )
    }
}
