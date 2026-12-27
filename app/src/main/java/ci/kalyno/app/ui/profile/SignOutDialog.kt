package ci.kalyno.app.ui.profile

import android.app.ActivityManager
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import ci.kalyno.app.data.cloud.CloudSync
import ci.kalyno.app.data.dashboard.StudentId
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Déconnexion : sauvegarde la progression, puis vide le téléphone pour qu'un autre compte
 * ne récupère pas les données de celui-ci. Sans sauvegarde possible, l'élève doit confirmer la perte.
 */
@Composable
internal fun SignOutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun wipe() {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = KalynoSurface,
        title = { Text("Se déconnecter ?", fontWeight = FontWeight.ExtraBold, color = KalynoText) },
        text = {
            Text(
                if (failed) "Impossible de sauvegarder ta progression. Si tu te déconnectes maintenant, ce qui n'est pas sauvegardé sera perdu."
                else "Ta progression sera sauvegardée, puis l'application se fermera.",
                color = KalynoMuted
            )
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (failed) {
                    wipe()
                } else {
                    busy = true
                    scope.launch {
                        try {
                            val cloud = CloudSync(context)
                            checkNotNull(cloud.validAccessToken())
                            cloud.pushProfile()
                            cloud.syncProgress(StudentId.get(context))
                            wipe()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed = true
                            busy = false
                        }
                    }
                }
            }) {
                val label = when {
                    busy -> "Sauvegarde…"
                    failed -> "Se déconnecter quand même"
                    else -> "Se déconnecter"
                }
                Text(label, color = KalynoDanger, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("Annuler", color = KalynoMuted, fontWeight = FontWeight.Bold)
            }
        }
    )
}
