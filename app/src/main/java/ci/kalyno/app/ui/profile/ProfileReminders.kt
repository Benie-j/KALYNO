package ci.kalyno.app.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import ci.kalyno.app.data.notifications.ReminderDiagnostics
import ci.kalyno.app.data.notifications.ReminderStatus
import ci.kalyno.app.data.notifications.StudyReminders
import ci.kalyno.app.ui.theme.KalynoAmberDeep
import ci.kalyno.app.ui.theme.KalynoAmberSoft
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft

/**
 * Où en sont les rappels de révision, et comment les réparer. Quand un rappel n'arrive pas, la raison est lisible ici
 * (notifications coupées, silence de nuit, rien à réviser…) au lieu de rester invisible, avec un accès direct aux
 * réglages d'Android : notifications, puis économie d'énergie (certains téléphones arrêtent les applis en arrière-plan).
 */
@Composable
fun RemindersGroup(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Recalculé à chaque retour sur l'écran : l'élève revient souvent des réglages d'Android
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val allowed = remember(refresh) { StudyReminders.canNotify(context) }
    val last = remember(refresh) { ReminderDiagnostics.last(context) }

    SettingsGroup(title = "RAPPELS", modifier = modifier) {
        SettingsItem(
            icon = Icons.Default.Notifications,
            title = "Rappels de révision",
            subtitle = ReminderStatus.subtitle(allowed, last, System.currentTimeMillis()),
            iconBackground = if (allowed) KalynoBlueSoft else KalynoAmberSoft,
            iconTint = if (allowed) KalynoBlue else KalynoAmberDeep,
            onClick = { context.openNotificationSettings() }
        )
        SettingsItem(
            icon = Icons.Default.Settings,
            title = "Les rappels n'arrivent pas ?",
            subtitle = "Autorise KALYNO à tourner en arrière-plan (économie d'énergie)",
            iconBackground = KalynoAmberSoft,
            iconTint = KalynoAmberDeep,
            onClick = { context.openBatterySettings() },
            showDivider = false
        )
    }
}
