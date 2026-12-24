package ci.kalyno.app.ui.profile

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import ci.kalyno.app.data.SupabaseConfig
import ci.kalyno.app.data.cloud.CloudSync
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Suppression définitive du compte : sur le serveur d'abord, puis effacement de toutes les données du téléphone. */
@Composable
internal fun DeleteAccountAction() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    TextButton(onClick = { failed = false; confirming = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Supprimer mon compte", color = KalynoMuted, fontWeight = FontWeight.Bold)
    }
    if (!confirming) return

    AlertDialog(
        onDismissRequest = { if (!busy) confirming = false },
        containerColor = KalynoSurface,
        title = { Text("Supprimer ton compte ?", fontWeight = FontWeight.ExtraBold, color = KalynoText) },
        text = {
            Text(
                if (failed) "La suppression n'a pas pu être confirmée. Vérifie ta connexion et réessaie."
                else "Ton compte et ta progression seront effacés définitivement. L'application va se fermer.",
                color = KalynoMuted
            )
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    if (deleteRemoteAccount(context)) {
                        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
                    } else {
                        failed = true
                        busy = false
                    }
                }
            }) {
                Text(if (busy) "Suppression…" else "Supprimer", color = KalynoDanger, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { confirming = false }) { Text("Annuler", color = KalynoMuted) }
        }
    )
}

private suspend fun deleteRemoteAccount(context: Context): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val token = CloudSync(context).validAccessToken() ?: return@runCatching false
        val connection = URL("${SupabaseConfig.BASE_URL}/rest/v1/rpc/delete_my_account").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("{}".toByteArray()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)
}
