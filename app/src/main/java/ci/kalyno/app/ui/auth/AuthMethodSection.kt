package ci.kalyno.app.ui.auth

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import ci.kalyno.app.ui.theme.KalynoCardBrush
import ci.kalyno.app.ui.theme.KalynoSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.GoogleLogo
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoRetryText
import ci.kalyno.app.ui.theme.KalynoText

/**
 * Bloc "double voie" partagé par Connexion et Inscription :
 * saisie e-mail -> code reçu, séparateur "OU", bouton Google officiel.
 * Aucune donnée en dur : tout passe par [EmailStage]/[onSendEmail]/[onVerifyCode] fournis par l'appelant.
 */
@Composable
fun AuthMethodSection(
    emailStage: EmailStage?,
    pendingEmail: String,
    isLoading: Boolean,
    errorMessage: String?,
    onStartEmailFlow: () -> Unit,
    onSendEmail: (String) -> Unit,
    onVerifyCode: (String) -> Unit,
    onCancelEmailFlow: () -> Unit,
    onGoogleClick: () -> Unit,
    googleLabel: String
) {
    // Même instance que celle de KalynoApp (portée Activity)
    val vm: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var signUp by rememberSaveable { mutableStateOf(true) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val reset = emailStage != null
    val codeStep = emailStage == EmailStage.ENTER_CODE

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (reset) {
            Text(
                if (codeStep) "Code envoyé à $pendingEmail" else "Reçois un code pour choisir un mot de passe.",
                color = KalynoMuted, fontSize = 13.sp
            )
        } else {
            Row {
                listOf(true to "Inscription", false to "Connexion").forEach { (value, label) ->
                    TextButton(onClick = { signUp = value; vm.clearError() }, enabled = !isLoading) {
                        Text(
                            label,
                            color = if (signUp == value) KalynoBlue else KalynoMuted,
                            fontWeight = if (signUp == value) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (!codeStep) Field(email, { email = it }, "Adresse e-mail", KeyboardType.Email)
        if (codeStep) Field(code, { code = it.take(8) }, "Code reçu", KeyboardType.Number)
        if (!reset || codeStep) {
            Spacer(Modifier.height(10.dp))
            Field(
                password, { password = it },
                if (reset) "Nouveau mot de passe" else "Mot de passe",
                KeyboardType.Password, hidden = !visible
            )
            TextButton(onClick = { visible = !visible }, modifier = Modifier.align(Alignment.End)) {
                Text(if (visible) "Masquer" else "Afficher", color = KalynoMuted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                when {
                    codeStep -> vm.resetPassword(code, password)
                    reset -> onSendEmail(email)
                    signUp -> vm.signUp(email, password)
                    else -> vm.signIn(email, password)
                }
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = KalynoBlue, contentColor = Color.White)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Color.White)
            } else {
                Text(
                    when {
                        codeStep -> "Enregistrer le mot de passe"
                        reset -> "Recevoir le code"
                        signUp -> "Créer mon compte"
                        else -> "Me connecter"
                    },
                    fontSize = 15.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        if (errorMessage != null) {
            Spacer(Modifier.height(10.dp))
            Text(errorMessage, color = KalynoRetryText, fontSize = 13.sp)
        }
        if (reset) {
            TextButton(onClick = onCancelEmailFlow, enabled = !isLoading) {
                Text("Retour", color = KalynoMuted, fontSize = 13.sp)
            }
        } else {
            if (!signUp) {
                TextButton(onClick = onStartEmailFlow, enabled = !isLoading) {
                    Text("Mot de passe oublié ?", color = KalynoBlue, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            OrSeparator()
            Spacer(Modifier.height(14.dp))
            GoogleButton(label = googleLabel, isLoading = isLoading, onClick = onGoogleClick)
        }
        Spacer(Modifier.height(16.dp))
        Text("En continuant, tu acceptes nos", color = KalynoMuted, fontSize = 12.sp)
        Row {
            TextButton(onClick = { uriHandler.openUri(LegalLinks.TERMS) }) {
                Text("Conditions", color = KalynoBlue, fontSize = 12.sp)
            }
            TextButton(onClick = { uriHandler.openUri(LegalLinks.PRIVACY) }) {
                Text("Confidentialité", color = KalynoBlue, fontSize = 12.sp)
            }
        }
    }
}

private object LegalLinks {
    const val TERMS = "https://www.kalyno.site/legal/conditions.html"
    const val PRIVACY = "https://www.kalyno.site/legal/confidentialite.html"
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    type: KeyboardType,
    hidden: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = type),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = KalynoBlue,
            unfocusedBorderColor = KalynoOutline,
            focusedContainerColor = KalynoSurface,
            unfocusedContainerColor = KalynoSurface
        )
    )
}

@Composable
private fun OrSeparator() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f).height(1.dp).background(KalynoOutline))
        Text("  OU  ", color = KalynoMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.weight(1f).height(1.dp).background(KalynoOutline))
    }
}

@Composable
private fun GoogleButton(label: String, isLoading: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(KalynoCardBrush)
            .border(1.5.dp, KalynoOutline, shape)
            .clickable(enabled = !isLoading, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = KalynoBlue)
        } else {
            GoogleLogo(size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text(label, color = KalynoText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
