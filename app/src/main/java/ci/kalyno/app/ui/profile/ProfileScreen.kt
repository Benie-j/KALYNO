package ci.kalyno.app.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.key
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Description
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.data.badges.StreakGoalState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ci.kalyno.app.data.Levels
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoText

private enum class ProfilePage { MAIN, INFO, SETTINGS, CONTACT, ABOUT }

private const val NICKNAME_MIN = 2
private const val NICKNAME_MAX = 16

/**
 * Écran Profil & Paramètres.
 *
 * Écran sans état : toute la navigation sort par callbacks.
 *
 * @param userEmail e-mail du compte connecté. `null` = non connecté : aucun badge de
 *                  synchronisation n'est alors affiché (ni check vert, ni "sauvegarde active").
 * @param onNicknameChange appelé avec le nouveau pseudo, déjà nettoyé (trim, 2 à 16 caractères).
 */
@Composable
fun ProfileScreen(
    levelId: String,
    nickname: String,
    streak: Int,
    userEmail: String?,
    onNicknameChange: (String) -> Unit,
    onChangeLevel: () -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onOpenHelp: () -> Unit,
    onContactSupport: () -> Unit,
    onReportIssue: () -> Unit,
    onOpenMyReports: () -> Unit,
    unreadReplies: Int,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    retentionScore: Float? = null,
    masteredCount: Int? = null,
    onOpenProgress: (() -> Unit)? = null,
    streakGoals: List<StreakGoalState> = emptyList(),
    onReplayTour: () -> Unit = {}
) {
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    var showNicknameDialog by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(ProfilePage.MAIN) }
    val isConnected = userEmail != null
    val context = LocalContext.current
    val appVersion = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    BackHandler(enabled = page != ProfilePage.MAIN) { page = ProfilePage.MAIN }

    key(page) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AccountColors.Background)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            when (page) {
                ProfilePage.MAIN -> {
                    AccountHeader(nickname, Levels.label(levelId), onEditNickname = { showNicknameDialog = true })
                    AccountSection("MON COMPTE") {
                        AccountRow(Icons.Outlined.Person, "Informations personnelles", { page = ProfilePage.INFO })
                        AccountRow(Icons.Outlined.Settings, "Paramètres et préférences", { page = ProfilePage.SETTINGS }, divider = false)
                    }
                    AccountSection("SUPPORT") {
                        AccountRow(Icons.Outlined.SupportAgent, "Nous contacter", { page = ProfilePage.CONTACT }, badge = unreadReplies)
                        AccountRow(Icons.Outlined.Info, "À propos", { page = ProfilePage.ABOUT })
                        AccountRow(Icons.Outlined.Shield, "Politique de confidentialité", onOpenPrivacy, divider = false)
                    }
                    AccountSection("GESTION DU COMPTE") {
                        if (isConnected) {
                            AccountRow(Icons.AutoMirrored.Outlined.Login, "Se déconnecter", { showLogoutDialog = true })
                            DeleteAccountAction { open ->
                                AccountRow(Icons.Outlined.Delete, "Supprimer mon compte", open, danger = true, divider = false)
                            }
                        } else {
                            AccountRow(Icons.AutoMirrored.Outlined.Login, "Se connecter", onLoginClick, divider = false)
                        }
                    }
                    Text(
                        "KALYNO · version $appVersion",
                        color = KalynoMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ProfilePage.INFO -> {
                    PageHeader("Informations personnelles") { page = ProfilePage.MAIN }
                    AccountSection("MON PROFIL") {
                        AccountRow(Icons.Outlined.Edit, "Pseudo : $nickname", { showNicknameDialog = true })
                        AccountRow(Icons.Outlined.School, "Classe : ${Levels.label(levelId)}", onChangeLevel)
                        if (isConnected) {
                            AccountRow(Icons.Outlined.CloudDone, userEmail.orEmpty(), null, divider = false)
                        } else {
                            AccountRow(Icons.Outlined.CloudOff, "Compte non connecté", onLoginClick, divider = false)
                        }
                    }
                }

                ProfilePage.SETTINGS -> {
                    PageHeader("Paramètres et préférences") { page = ProfilePage.MAIN }
                    ProfileStatsRow(streak = streak, masteredCount = masteredCount, retentionScore = retentionScore)
                    StreakMilestoneCard(streak = streak, goals = streakGoals)
                    if (onOpenProgress != null) ProgressLinkCard(onClick = onOpenProgress)
                    if (isConnected) PlanCard()
                    RemindersGroup()
                    AccountSection("AIDE") {
                        AccountRow(Icons.Outlined.Lightbulb, "Revoir la visite guidée", onReplayTour, divider = false)
                    }
                }

                ProfilePage.CONTACT -> {
                    PageHeader("Nous contacter") { page = ProfilePage.MAIN }
                    AccountSection("ASSISTANCE") {
                        AccountRow(Icons.Outlined.ChatBubbleOutline, "Écrire à l'équipe", onContactSupport)
                        AccountRow(Icons.Outlined.BugReport, "Signaler un bug ou un contenu", onReportIssue)
                        AccountRow(Icons.Outlined.Flag, "Mes signalements", onOpenMyReports, badge = unreadReplies, divider = false)
                    }
                }

                ProfilePage.ABOUT -> {
                    PageHeader("À propos") { page = ProfilePage.MAIN }
                    AccountSection("KALYNO") {
                        AccountRow(Icons.Outlined.Lightbulb, "Centre d'aide et FAQ", onOpenHelp)
                        AccountRow(Icons.Outlined.Description, "Conditions générales d'utilisation", onOpenTerms, divider = false)
                    }
                }
            }
        }
    }

    if (showNicknameDialog) {
        NicknameEditDialog(
            current = nickname,
            onDismiss = { showNicknameDialog = false },
            onSave = {
                showNicknameDialog = false
                onNicknameChange(it)
            }
        )
    }

    if (showLogoutDialog) {
        SignOutDialog(onDismiss = { showLogoutDialog = false })
    }
}

// ===========================================================================
// MODALE D'ÉDITION DU PSEUDO
// ===========================================================================

@Composable
private fun NicknameEditDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by rememberSaveable { mutableStateOf(current) }
    val clean = text.trim()
    val valid = clean.length in NICKNAME_MIN..NICKNAME_MAX

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KalynoSurface,
        title = {
            Text("Modifier ton pseudo", fontWeight = FontWeight.Bold, color = KalynoText)
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(NICKNAME_MAX) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Ton pseudo") },
                supportingText = { Text("$NICKNAME_MIN à $NICKNAME_MAX caractères", color = KalynoMuted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onSave(clean) }),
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
        },
        confirmButton = {
            TextButton(onClick = { onSave(clean) }, enabled = valid) {
                Text(
                    "Enregistrer",
                    color = if (valid) KalynoBlue else KalynoMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = KalynoMuted, fontWeight = FontWeight.Bold)
            }
        }
    )
}
