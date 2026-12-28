package ci.kalyno.app.ui.profile

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ci.kalyno.app.data.ai.PaywallEvents

/** Informe que la fonction est indisponible. Aucun achat ni renvoi vers un achat depuis l'application. */
@Composable
fun PaywallHost() {
    val title by PaywallEvents.title.collectAsStateWithLifecycle()
    val current = title ?: return
    val close = { PaywallEvents.title.value = null }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(current) },
        text = { Text(if (current == PaywallEvents.WELCOME) "Ton essai gratuit de 7 jours commence." else "Tes leçons et ta progression restent disponibles.") },
        confirmButton = { TextButton(onClick = close) { Text("D'accord") } }
    )
}
