package ci.kalyno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.net.ConnectivityMonitor
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoYellow

/** Vrai tant que le téléphone a un accès Internet réel ; se met à jour tout seul. */
@Composable
fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val flow = remember(context) { ConnectivityMonitor.observe(context) }
    val online: State<Boolean> = flow.collectAsState(initial = ConnectivityMonitor.isOnline(context))
    return online.value
}

/** Rassure l'élève : sans connexion, il peut continuer à réviser, ses réponses sont gardées sur le téléphone. */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoAmberSoft)
            .border(1.dp, KalynoYellow.copy(alpha = 0.45f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = "Hors-ligne : tu peux réviser",
            color = KalynoAmberDeep,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Tes réponses sont gardées sur ton téléphone et partent dès que le réseau revient.",
            color = KalynoAmberDeep,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}
