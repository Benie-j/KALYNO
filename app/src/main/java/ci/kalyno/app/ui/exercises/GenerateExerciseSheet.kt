package ci.kalyno.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.data.LearningSubject
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.bouncyClick
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText

/**
 * Choix de l'élève avant toute génération IA : matière, leçon, puis séance (seulement si la leçon
 * en propose). Aucune donnée en dur : tout vient du contenu publié.
 * La génération ne part jamais seule : elle démarre uniquement sur « GÉNÉRER ».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GenerateExerciseSheet(
    subjects: List<LearningSubject>,
    loadingSubjects: Boolean,
    generating: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onGenerate: (subjectId: String, chapterId: String, sessionId: String?) -> Unit
) {
    // Seules les matières qui ont au moins une leçon avec du cours sont proposées
    val usable = remember(subjects) { subjects.filter { s -> s.chapters.any { it.capsules.isNotEmpty() } } }

    var subjectId by remember { mutableStateOf<String?>(null) }
    var chapterId by remember { mutableStateOf<String?>(null) }
    var sessionId by remember { mutableStateOf<String?>(null) }

    val subject = usable.firstOrNull { it.id == subjectId }
    val chapters = subject?.chapters.orEmpty().filter { it.capsules.isNotEmpty() }
    val chapter = chapters.firstOrNull { it.id == chapterId }
    // Une séance masquée par l'admin n'est jamais proposée ; sans séance disponible, le choix n'apparaît pas
    val sessions = chapter?.sessions.orEmpty().filter { s ->
        s.isAvailable && chapter?.capsules.orEmpty().any { it.sessionId == s.id }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!generating) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Générer des exercices",
                color = KalynoText,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Choisis ce que tu veux travailler. L'IA crée des exercices uniquement à partir de ce cours.",
                color = KalynoMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when {
                    loadingSubjects && usable.isEmpty() -> Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator(color = KalynoBlue, modifier = Modifier.height(28.dp)) }

                    usable.isEmpty() -> Text(
                        text = "Aucun cours n'est disponible pour le moment. Réessaie plus tard.",
                        color = KalynoMuted,
                        fontSize = 14.sp
                    )

                    else -> {
                        SectionLabel("1. MATIÈRE")
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            usable.forEach { s ->
                                ChoiceChip(label = s.name, selected = s.id == subjectId, enabled = !generating) {
                                    if (s.id != subjectId) {
                                        subjectId = s.id
                                        chapterId = null
                                        sessionId = null
                                    }
                                }
                            }
                        }

                        if (subject != null) {
                            SectionLabel("2. LEÇON")
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                chapters.forEach { c ->
                                    ChoiceRow(label = c.title, selected = c.id == chapterId, enabled = !generating) {
                                        if (c.id != chapterId) {
                                            chapterId = c.id
                                            sessionId = null
                                        }
                                    }
                                }
                            }
                        }

                        if (chapter != null && sessions.isNotEmpty()) {
                            SectionLabel("3. SÉANCE (FACULTATIF)")
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceRow(label = "Toute la leçon", selected = sessionId == null, enabled = !generating) {
                                    sessionId = null
                                }
                                sessions.forEach { s ->
                                    ChoiceRow(label = s.title, selected = s.id == sessionId, enabled = !generating) {
                                        sessionId = s.id
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (error != null) {
                Text(
                    text = error,
                    color = KalynoDanger,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KalynoDangerSoft)
                        .padding(14.dp)
                )
            }

            if (generating) {
                Text(
                    text = "L'IA prépare tes exercices… cela peut prendre une minute.",
                    color = KalynoMuted,
                    fontSize = 13.sp
                )
            }

            KalynoPrimaryButton(
                label = if (generating) "GÉNÉRATION EN COURS…" else "GÉNÉRER",
                onClick = {
                    val s = subjectId
                    val c = chapterId
                    if (s != null && c != null) onGenerate(s, c, sessionId)
                },
                enabled = !generating && subjectId != null && chapterId != null,
                height = 52.dp
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = KalynoMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp
    )
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .bouncyClick(shape = shape, enabled = enabled, onClick = onClick)
            .background(if (selected) KalynoBlue else KalynoSurface)
            .border(1.dp, if (selected) KalynoBlue else KalynoOutline, shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else KalynoText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClick(shape = shape, enabled = enabled, onClick = onClick)
            .background(if (selected) KalynoBlueSoft else KalynoSurface)
            .border(if (selected) 2.dp else 1.dp, if (selected) KalynoBlue else KalynoOutline, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = KalynoText,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Text(text = "✓", color = KalynoBlue, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
