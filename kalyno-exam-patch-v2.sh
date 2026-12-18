#!/usr/bin/env bash
# Correctif KALYNO v2 — test de cohérence (chronomètre 90 min, sauvegarde locale, professeur évaluateur,
# validation à 90 %) + écran branché à l'accueil « Préparation CAFOP-IA ».
# Usage, à la racine du dépôt KALYNO :  bash kalyno-exam-patch-v2.sh [--commit] [--push]
# Peut être lancé que la v1 ait été appliquée ou non. Modifie un seul fichier existant : ui/psy/PsyTestsScreen.kt.
# Ne touche à aucun workflow ni à Supabase.
set -euo pipefail
COMMIT=0; PUSH=0
for a in "$@"; do case "$a" in --commit) COMMIT=1;; --push) COMMIT=1; PUSH=1;; *) echo "Option inconnue : $a" >&2; exit 2;; esac; done
[ -f app/build.gradle.kts ] && [ -f app/src/main/java/ci/kalyno/app/ui/psy/PsyTestsScreen.kt ] || { echo "Lance ce script à la racine du dépôt KALYNO." >&2; exit 1; }

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ConsistencyExam.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ConsistencyExam.kt" <<'KALYNO_EOF_0'
package ci.kalyno.app.ui.psy

/**
 * Contenu du test de cohérence : 20 affirmations Vrai/Faux sur soi, reliées par 10 liens logiques.
 * Les liens sont déclarés à la main : le professeur ne signale que ce qui est logiquement impossible.
 */
internal object ConsistencyExam {
    const val ID = "consistency-v1"

    val statements = listOf(
        ExamStatement("s01", "Je termine toujours mes tâches à temps."),
        ExamStatement("s02", "Il m'arrive de terminer mes tâches en retard."),
        ExamStatement("s03", "Je ne perds jamais mon calme."),
        ExamStatement("s04", "Il m'arrive de perdre mon calme."),
        ExamStatement("s05", "Je préfère toujours travailler seul(e)."),
        ExamStatement("s06", "Il m'arrive de préférer travailler en groupe."),
        ExamStatement("s07", "Je n'ai jamais menti."),
        ExamStatement("s08", "Il m'est déjà arrivé de mentir."),
        ExamStatement("s09", "Je respecte toujours les consignes."),
        ExamStatement("s10", "Il m'arrive de ne pas respecter une consigne."),
        ExamStatement("s11", "Je suis toujours en avance à mes rendez-vous."),
        ExamStatement("s12", "Je suis souvent en retard à mes rendez-vous."),
        ExamStatement("s13", "Je ne demande jamais d'aide, même quand je suis en difficulté."),
        ExamStatement("s14", "Quand je suis en difficulté, je demande de l'aide."),
        ExamStatement("s15", "J'ai déjà dirigé un groupe."),
        ExamStatement("s16", "J'ai déjà travaillé en groupe."),
        ExamStatement("s17", "J'ai déjà enseigné quelque chose à des enfants."),
        ExamStatement("s18", "J'ai déjà expliqué une notion à quelqu'un."),
        ExamStatement("s19", "Je ne remets jamais à plus tard ce que je dois faire."),
        ExamStatement("s20", "Il m'arrive de remettre à plus tard ce que je dois faire.")
    )

    val relations = listOf(
        Relation(RelationType.NEGATION, "s01", "s02"),
        Relation(RelationType.NEGATION, "s03", "s04"),
        Relation(RelationType.NEGATION, "s05", "s06"),
        Relation(RelationType.NEGATION, "s07", "s08"),
        Relation(RelationType.NEGATION, "s09", "s10"),
        Relation(RelationType.EXCLUSIVE, "s11", "s12"),
        Relation(RelationType.EXCLUSIVE, "s13", "s14"),
        Relation(RelationType.IMPLICATION, "s15", "s16"),
        Relation(RelationType.IMPLICATION, "s17", "s18"),
        Relation(RelationType.NEGATION, "s19", "s20")
    )

    /** Numéro affiché à l'élève pour un identifiant ("s07" → 7). */
    fun numberOf(id: String): Int = id.removePrefix("s").toInt()
}
KALYNO_EOF_0

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamClock.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamClock.kt" <<'KALYNO_EOF_1'
package ci.kalyno.app.ui.psy

/** Règles du test d'évaluation de cohérence. */
internal object ExamRules {
    /** Durée totale : 90 minutes. */
    const val DURATION_MS: Long = 90L * 60_000L

    /** Seuil de validation : taux de cohérence minimal, en pourcentage. */
    const val PASS_PERCENT: Int = 90
}

/**
 * Chronomètre à échéance absolue : il repose sur l'heure de départ (sauvegardée), pas sur un compteur en mémoire.
 * Fermer l'application ne l'arrête donc pas, et la reprise retrouve le temps restant exact.
 */
internal class ExamClock(val startedAtMs: Long, val durationMs: Long = ExamRules.DURATION_MS) {
    val deadlineMs: Long get() = startedAtMs + durationMs

    /** Temps restant, entre 0 et la durée totale. Une horloge reculée ne fait jamais gagner de temps (voir ExamSession). */
    fun remainingMs(nowMs: Long): Long = (deadlineMs - nowMs).coerceIn(0L, durationMs)

    fun isExpired(nowMs: Long): Boolean = nowMs >= deadlineMs
}
KALYNO_EOF_1

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamPrefsStorage.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamPrefsStorage.kt" <<'KALYNO_EOF_2'
package ci.kalyno.app.ui.psy

import android.content.Context

/** Stockage local du test d'évaluation : écriture synchrone (commit) pour ne rien perdre si l'application est tuée. */
internal class ExamPrefsStorage(context: Context, userId: String) : ExamStorage {
    private val prefs = context.getSharedPreferences("psy_exam_$userId", Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(key: String, value: String): Boolean = prefs.edit().putString(key, value).commit()
}
KALYNO_EOF_2

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamResult.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamResult.kt" <<'KALYNO_EOF_3'
package ci.kalyno.app.ui.psy

internal enum class ExamStatus(val label: String) { VALIDATED("VALIDÉ"), NOT_VALIDATED("NON VALIDÉ") }

internal class ExamResult(
    /** Taux de cohérence, arrondi à l'entier inférieur : 89,9 % n'est jamais affiché 90 %. */
    val ratePercent: Int,
    val status: ExamStatus,
    val complete: Boolean,
    val answered: Int,
    val total: Int,
    val evaluation: Evaluation
)

internal object ExamGrader {
    /**
     * Taux de cohérence = relations respectées / relations examinées (celles dont les deux réponses existent).
     * Sans relation examinable, aucune contradiction n'existe : 100 %.
     * VALIDÉ seulement si le test est complet ET que le taux atteint le seuil ; un test incomplet n'est jamais validé.
     */
    fun grade(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>): ExamResult {
        val evaluation = ProfessorEvaluator.evaluate(statements, relations, answers)
        val respected = evaluation.checkedRelations - evaluation.violatedRelations
        val rate = if (evaluation.checkedRelations == 0) 100 else respected * 100 / evaluation.checkedRelations
        val answered = answers.count { it != null }
        val complete = statements.isNotEmpty() && answered == statements.size
        val status = if (complete && rate >= ExamRules.PASS_PERCENT) ExamStatus.VALIDATED else ExamStatus.NOT_VALIDATED
        return ExamResult(rate, status, complete, answered, statements.size, evaluation)
    }
}
KALYNO_EOF_3

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamScreen.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamScreen.kt" <<'KALYNO_EOF_4'
package ci.kalyno.app.ui.psy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.theme.KalynoCorrect
import ci.kalyno.app.ui.theme.KalynoCorrectSoft
import ci.kalyno.app.ui.theme.KalynoDanger
import ci.kalyno.app.ui.theme.KalynoDangerSoft
import kotlinx.coroutines.delay

private const val EXAM_USER = "local"

@Composable
private fun rememberExamSession(): ExamSession {
    val context = LocalContext.current.applicationContext
    return remember {
        ExamSession(ExamPrefsStorage(context, EXAM_USER), ConsistencyExam.ID, ConsistencyExam.statements.size) { System.currentTimeMillis() }
    }
}

/** Ligne d'accueil : montre si le test est à commencer, en cours (reprise) ou terminé. */
@Composable
internal fun ConsistencyExamEntry(onClick: () -> Unit) {
    val session = rememberExamSession()
    val state = remember { session.tick() } // soumet automatiquement si les 90 minutes sont passées pendant l'absence
    val detail = when {
        state == null -> "90 min · ${ConsistencyExam.statements.size} affirmations Vrai/Faux · taux de cohérence"
        state.isSubmitted -> "Terminé · voir mon résultat"
        else -> "En cours · reprendre"
    }
    Entry("clock", "Test de cohérence", detail, onClick)
}

@Composable
private fun AnswerButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.clip(shape)
            .background(if (selected) Petrol else Card)
            .border(1.dp, if (selected) Petrol else Line, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontWeight = FontWeight.SemiBold, color = if (selected) OnPetrol else Ink) }
}

/** Écran du test : introduction, passation chronométrée (90 min), puis résultat. onPage remet le défilement en haut à chaque étape. */
@Composable
internal fun ConsistencyExamScreen(onPage: (Int) -> Unit) {
    val session = rememberExamSession()
    var state by remember { mutableStateOf(session.tick()) }
    var confirm by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = state?.isSubmitted == false

    // Une seconde sur deux fronts : l'heure affichée et la vérification de l'échéance (soumission automatique à zéro).
    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            state = session.tick()
            delay(1000)
        }
    }

    val current = state
    val phase = if (current == null) 0 else if (current.isSubmitted) 2 else 1
    LaunchedEffect(phase) { onPage(phase) }

    val statements = ConsistencyExam.statements
    Text("Test de cohérence", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)

    when {
        current == null -> {
            Tile(modifier = Modifier.fillMaxWidth()) {
                Text("Comment ça marche", fontWeight = FontWeight.SemiBold, color = Ink)
                Text("• ${statements.size} affirmations, à juger Vrai ou Faux.", color = Dim)
                Text("• Tu disposes de 90 minutes. Le chronomètre continue même si tu fermes l'application.", color = Dim)
                Text("• Tes réponses sont enregistrées à chaque choix, même sans connexion.", color = Dim)
                Text("• À zéro, le test est soumis automatiquement.", color = Dim)
                Text("• Le test est VALIDÉ si toutes les affirmations ont une réponse et que le taux de cohérence atteint ${ExamRules.PASS_PERCENT} %.", color = Dim)
            }
            KalynoPrimaryButton("Commencer le test", onClick = { state = session.start() }, container = Petrol, content = OnPetrol)
        }

        !current.isSubmitted -> {
            val answered = current.answers.count { it != null }
            val remainingMs = current.clock.remainingMs(maxOf(now, current.lastSeenMs))
            val secondsLeft = ((remainingMs + 999) / 1000).toInt()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("$answered / ${statements.size} réponses", color = Dim)
                Text(clock(secondsLeft), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = if (secondsLeft < 300) KalynoDanger else Ink)
            }
            KalynoProgressBar(progress = answered.toFloat() / statements.size, color = Petrol, track = Line)
            statements.forEachIndexed { i, st ->
                val value = current.answers[i]
                Tile(modifier = Modifier.fillMaxWidth()) {
                    Text("${i + 1}. ${st.text}", color = Ink, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnswerButton("Vrai", value == true, Modifier.weight(1f)) { state = session.answer(i, if (value == true) null else true) ?: state }
                        AnswerButton("Faux", value == false, Modifier.weight(1f)) { state = session.answer(i, if (value == false) null else false) ?: state }
                    }
                }
            }
            KalynoPrimaryButton(
                "Soumettre mon test",
                onClick = { if (answered < statements.size) confirm = true else state = session.submit() ?: state },
                container = Petrol, content = OnPetrol
            )
            if (confirm) {
                AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Test incomplet") },
                    text = { Text("Il reste ${statements.size - answered} affirmation(s) sans réponse. Un test incomplet ne peut pas être validé. Soumettre quand même ?") },
                    confirmButton = { TextButton(onClick = { confirm = false; state = session.submit() ?: state }) { Text("Soumettre") } },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Continuer") } }
                )
            }
        }

        else -> {
            val result = remember(current.submittedAtMs) { ExamGrader.grade(statements, ConsistencyExam.relations, current.answers) }
            val ok = result.status == ExamStatus.VALIDATED
            Tile(color = if (ok) KalynoCorrectSoft else KalynoDangerSoft, border = if (ok) KalynoCorrect else KalynoDanger, modifier = Modifier.fillMaxWidth()) {
                Text(result.status.label, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = if (ok) KalynoCorrect else KalynoDanger)
                Text("Taux de cohérence : ${result.ratePercent} %", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text("Seuil de validation : ${ExamRules.PASS_PERCENT} %", color = Dim)
            }
            if (current.autoSubmitted) Text("Le temps était écoulé : ton test a été soumis automatiquement.", color = Ink)
            if (!result.complete) {
                Text("Test incomplet : ${result.total - result.answered} affirmation(s) sans réponse. Un test incomplet ne peut pas être validé.", color = Ink)
            }
            if (result.evaluation.contradictions.isEmpty()) {
                Text("Aucune contradiction détectée dans tes réponses.", color = Dim)
            } else {
                Text("CONTRADICTIONS (${result.evaluation.contradictions.size})", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                result.evaluation.contradictions.forEach { c ->
                    val numbers = c.statementIds.joinToString(" et ") { "n° ${ConsistencyExam.numberOf(it)}" }
                    Tile(color = KalynoDangerSoft, border = KalynoDanger, modifier = Modifier.fillMaxWidth()) {
                        Text("Affirmations $numbers", fontWeight = FontWeight.SemiBold, color = Ink)
                        Text(c.explanation, color = Ink)
                    }
                }
            }
        }
    }
}
KALYNO_EOF_4

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamSession.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamSession.kt" <<'KALYNO_EOF_5'
package ci.kalyno.app.ui.psy

import java.net.URLDecoder
import java.net.URLEncoder

/** Stockage local durable. `write` doit être synchrone (SharedPreferences.commit) et renvoyer false en cas d'échec. */
internal interface ExamStorage {
    fun read(key: String): String?
    fun write(key: String, value: String): Boolean
}

/** Réponse à une affirmation : true = Vrai, false = Faux, null = sans réponse. */
internal class ExamState(
    val testId: String,
    val startedAtMs: Long,
    /** Plus grande heure déjà observée : empêche de gagner du temps en reculant l'horloge du téléphone. */
    val lastSeenMs: Long,
    val answers: List<Boolean?>,
    val submittedAtMs: Long?,
    val autoSubmitted: Boolean
) {
    val isSubmitted: Boolean get() = submittedAtMs != null
    val clock: ExamClock get() = ExamClock(startedAtMs)

    fun copy(
        lastSeenMs: Long = this.lastSeenMs,
        answers: List<Boolean?> = this.answers,
        submittedAtMs: Long? = this.submittedAtMs,
        autoSubmitted: Boolean = this.autoSubmitted
    ) = ExamState(testId, startedAtMs, lastSeenMs, answers, submittedAtMs, autoSubmitted)
}

internal object ExamStateCodec {
    private const val VERSION = "v1"

    fun encode(s: ExamState): String {
        val answers = s.answers.joinToString("") { if (it == null) "-" else if (it) "T" else "F" }
        return listOf(
            VERSION, URLEncoder.encode(s.testId, "UTF-8"), s.startedAtMs, s.lastSeenMs, answers,
            s.submittedAtMs ?: "", if (s.autoSubmitted) "1" else "0"
        ).joinToString("|")
    }

    /** Null si le texte est absent ou abîmé : l'appelant essaie alors la copie de secours. */
    fun decode(raw: String?): ExamState? {
        val p = raw?.split("|") ?: return null
        if (p.size != 7 || p[0] != VERSION) return null
        val started = p[2].toLongOrNull() ?: return null
        val seen = p[3].toLongOrNull() ?: return null
        val answers = p[4].map { c -> when (c) { 'T' -> true; 'F' -> false; '-' -> null; else -> return null } }
        val submitted = if (p[5].isEmpty()) null else p[5].toLongOrNull() ?: return null
        return ExamState(URLDecoder.decode(p[1], "UTF-8"), started, seen, answers, submitted, p[6] == "1")
    }
}

/**
 * Session du test : tout passe par le stockage local avant d'être confirmé, donc rien ne dépend de la connexion.
 * Deux copies (principale + secours) : si l'écriture est interrompue, l'autre reste lisible.
 */
internal class ExamSession(
    private val storage: ExamStorage,
    private val testId: String,
    private val questionCount: Int,
    private val now: () -> Long
) {
    private companion object { const val LAST_SEEN_STEP_MS = 15_000L }

    private val key = "exam:$testId"
    private val backupKey = "exam:$testId:bak"

    /** État sauvegardé, sans effet de bord. */
    fun load(): ExamState? = ExamStateCodec.decode(storage.read(key)) ?: ExamStateCodec.decode(storage.read(backupKey))

    /** Démarre le test, ou reprend celui déjà commencé (le chronomètre ne redémarre jamais). */
    fun start(): ExamState = tick() ?: ExamState(testId, now(), now(), List(questionCount) { null }, null, false).also { persist(it) }

    /**
     * À appeler régulièrement et à chaque ouverture : met à jour l'horloge et soumet automatiquement à zéro.
     * Renvoie null si le test n'est pas commencé.
     */
    fun tick(): ExamState? {
        val state = load() ?: return null
        if (state.isSubmitted) return state
        val t = maxOf(now(), state.lastSeenMs)
        if (state.clock.isExpired(t)) return persist(state.copy(lastSeenMs = t, submittedAtMs = state.clock.deadlineMs, autoSubmitted = true))
        // Le repère d'horloge n'est réécrit que par pas de 15 s : inutile de solliciter le stockage à chaque seconde.
        return if (t - state.lastSeenMs >= LAST_SEEN_STEP_MS) persist(state.copy(lastSeenMs = t)) else state
    }

    /** Enregistre une réponse. Refusée (état inchangé) si le test est soumis ou si le temps est écoulé. */
    fun answer(index: Int, value: Boolean?): ExamState? {
        val state = tick() ?: return null
        if (state.isSubmitted || index !in state.answers.indices) return state
        return persist(state.copy(answers = state.answers.toMutableList().also { it[index] = value }))
    }

    /** Soumission volontaire. Sans effet si déjà soumis. */
    fun submit(): ExamState? {
        val state = tick() ?: return null
        if (state.isSubmitted) return state
        return persist(state.copy(submittedAtMs = maxOf(now(), state.lastSeenMs)))
    }

    private fun persist(state: ExamState): ExamState {
        val raw = ExamStateCodec.encode(state)
        storage.write(key, raw)
        storage.write(backupKey, raw)
        return state
    }
}
KALYNO_EOF_5

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ProfessorEvaluator.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ProfessorEvaluator.kt" <<'KALYNO_EOF_6'
package ci.kalyno.app.ui.psy

internal class ExamStatement(val id: String, val text: String)

/** Lien logique déclaré entre deux affirmations. Le professeur ne juge que ces liens : aucune déduction hasardeuse. */
internal enum class RelationType {
    /** a est la négation de b : elles ne peuvent être ni toutes deux vraies, ni toutes deux fausses. */
    NEGATION,
    /** a et b s'excluent : elles ne peuvent pas être toutes deux vraies. */
    EXCLUSIVE,
    /** a implique b : a vraie et b fausse est impossible. */
    IMPLICATION
}

internal data class Relation(val type: RelationType, val a: String, val b: String)

internal class Contradiction(val relation: Relation, val statementIds: List<String>, val explanation: String)

internal class Evaluation(val contradictions: List<Contradiction>, val checkedRelations: Int) {
    val violatedRelations: Int get() = contradictions.size
}

/**
 * Professeur évaluateur. Règle anti faux positif : une relation n'est examinée que si les DEUX affirmations
 * ont une réponse, et une contradiction n'est signalée que si les réponses violent logiquement la relation.
 */
internal object ProfessorEvaluator {
    fun evaluate(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>): Evaluation {
        require(answers.size == statements.size) { "Une réponse (ou null) est attendue pour chaque affirmation." }
        val index = statements.withIndex().associate { it.value.id to it.index }
        require(index.size == statements.size) { "Identifiants d'affirmations en double." }

        var checked = 0
        val found = ArrayList<Contradiction>()
        for (r in relations.distinct()) {
            val ia = index[r.a] ?: throw IllegalArgumentException("Affirmation inconnue : ${r.a}")
            val ib = index[r.b] ?: throw IllegalArgumentException("Affirmation inconnue : ${r.b}")
            require(ia != ib) { "Une relation doit lier deux affirmations différentes." }
            val va = answers[ia] ?: continue
            val vb = answers[ib] ?: continue
            checked++
            if (violates(r.type, va, vb)) {
                found += Contradiction(r, listOf(r.a, r.b), explain(r.type, statements[ia], va, statements[ib], vb))
            }
        }
        return Evaluation(found, checked)
    }

    private fun violates(type: RelationType, a: Boolean, b: Boolean) = when (type) {
        RelationType.NEGATION -> a == b
        RelationType.EXCLUSIVE -> a && b
        RelationType.IMPLICATION -> a && !b
    }

    private fun word(v: Boolean) = if (v) "Vrai" else "Faux"

    private fun explain(type: RelationType, sa: ExamStatement, va: Boolean, sb: ExamStatement, vb: Boolean): String {
        val given = "Tu as répondu ${word(va)} à « ${sa.text} » et ${word(vb)} à « ${sb.text} »"
        return when (type) {
            RelationType.NEGATION -> "$given, or ces deux affirmations sont opposées : l'une est vraie exactement quand l'autre est fausse."
            RelationType.EXCLUSIVE -> "$given, or ces deux affirmations s'excluent : elles ne peuvent pas être vraies en même temps."
            RelationType.IMPLICATION -> "$given, or la première entraîne la seconde : si elle est vraie, la seconde l'est aussi."
        }
    }
}
KALYNO_EOF_6

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ConsistencyExamTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ConsistencyExamTest.kt" <<'KALYNO_EOF_7'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsistencyExamTest {
    private val s = ConsistencyExam.statements
    private val r = ConsistencyExam.relations

    /** Une façon cohérente de répondre : chaque lien est respecté. */
    private val coherent: List<Boolean?> = listOf(
        true, false, true, false, true, false, true, false, true, false, // 5 négations (Vrai / Faux)
        true, false, false, true,                                        // 2 exclusions
        false, true, false, true,                                        // 2 implications
        false, true                                                      // 1 négation
    )

    @Test fun contenuBienForme() {
        assertEquals(20, s.size)
        assertEquals(10, r.size)
        assertEquals(20, s.map { it.id }.toSet().size)
        // toutes les relations référencent des affirmations connues (sinon l'évaluateur lève une exception)
        ProfessorEvaluator.evaluate(s, r, List(20) { null })
        assertEquals(7, ConsistencyExam.numberOf("s07"))
    }

    @Test fun reponsesCoherentes_valideA100() {
        val res = ExamGrader.grade(s, r, coherent)
        assertEquals(100, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
    }

    @Test fun uneContradiction_donne90EtValide() {
        val a = coherent.toMutableList().also { it[1] = true } // « toujours à temps » ET « parfois en retard »
        val res = ExamGrader.grade(s, r, a)
        assertEquals(90, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
        assertEquals(listOf("s01", "s02"), res.evaluation.contradictions.single().statementIds)
    }

    @Test fun deuxContradictions_nonValide() {
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true }
        val res = ExamGrader.grade(s, r, a)
        assertEquals(80, res.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun lesTroisTypesDeLiensSontExercesParLeContenu() {
        assertTrue(r.any { it.type == RelationType.NEGATION })
        assertTrue(r.any { it.type == RelationType.EXCLUSIVE })
        assertTrue(r.any { it.type == RelationType.IMPLICATION })
    }

    @Test fun testIncompletNeSeValidePas() {
        val res = ExamGrader.grade(s, r, coherent.toMutableList().also { it[19] = null })
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }
}
KALYNO_EOF_7

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ExamResultTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ExamResultTest.kt" <<'KALYNO_EOF_8'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamResultTest {
    /** 10 paires opposées : 20 affirmations, 10 relations. */
    private val statements = (0 until 20).map { ExamStatement("s$it", "Affirmation $it") }
    private val relations = (0 until 10).map { Relation(RelationType.NEGATION, "s${2 * it}", "s${2 * it + 1}") }

    /** Réponses avec exactement `violations` paires contradictoires (Vrai/Vrai), les autres cohérentes. */
    private fun answers(violations: Int): List<Boolean?> = (0 until 20).map { i -> if (i % 2 == 0) true else (i / 2) < violations }

    private fun grade(a: List<Boolean?>) = ExamGrader.grade(statements, relations, a)

    @Test fun tauxEtStatut_cent() {
        val r = grade(answers(0))
        assertEquals(100, r.ratePercent)
        assertEquals(ExamStatus.VALIDATED, r.status)
        assertEquals("VALIDÉ", r.status.label)
    }

    @Test fun exactement90Pourcent_estValide() {
        val r = grade(answers(1)) // 9 relations sur 10 respectées
        assertEquals(90, r.ratePercent)
        assertEquals(ExamStatus.VALIDATED, r.status)
    }

    @Test fun enDessousDe90_nEstPasValide() {
        val r = grade(answers(2)) // 80 %
        assertEquals(80, r.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
        assertEquals("NON VALIDÉ", r.status.label)
    }

    @Test fun tauxArrondiALInferieur_89virgule9_neDonnePas90() {
        val st = (0 until 2000).map { ExamStatement("s$it", "x") }
        val rel = (0 until 1000).map { Relation(RelationType.NEGATION, "s${2 * it}", "s${2 * it + 1}") }
        val ans = (0 until 2000).map { i -> if (i % 2 == 0) true else (i / 2) < 101 } // 101 violations : 89,9 %
        val r = ExamGrader.grade(st, rel, ans)
        assertEquals(89, r.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testIncomplet_neSeValidePasMemeAvecTauxParfait() {
        val partial = answers(0).toMutableList().also { it[19] = null }
        val r = grade(partial)
        assertEquals(100, r.ratePercent)
        assertFalse(r.complete)
        assertEquals(19, r.answered)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testVide_neSeValidePas() {
        val r = grade(List(20) { null })
        assertFalse(r.complete)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testSansAffirmation_neSeValidePas() {
        assertEquals(ExamStatus.NOT_VALIDATED, ExamGrader.grade(emptyList(), emptyList(), emptyList()).status)
    }

    @Test fun lesContradictionsRestentConsultables() {
        val r = grade(answers(2))
        assertEquals(2, r.evaluation.contradictions.size)
        assertTrue(r.evaluation.contradictions.all { it.explanation.isNotBlank() })
    }
}
KALYNO_EOF_8

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ExamSaveTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ExamSaveTest.kt" <<'KALYNO_EOF_9'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamSaveTest {
    private fun session(disk: MutableMap<String, String>, now: FakeNow, count: Int = 4) =
        ExamSession(MemoryStorage(disk), "t1", count) { now.ms }

    @Test fun chaqueReponseEstSauveeImmediatement() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = session(disk, now)
        s.start()
        s.answer(0, true); s.answer(2, false)
        // aucune action de « sauvegarde » : une nouvelle session lit directement le stockage
        val loaded = session(disk, now).load()!!
        assertEquals(listOf<Boolean?>(true, null, false, null), loaded.answers)
    }

    @Test fun uneReponsePeutEtreModifieeOuEffacee() {
        val disk = HashMap<String, String>()
        val s = session(disk, FakeNow())
        s.start()
        s.answer(1, true); s.answer(1, false)
        assertEquals(false, session(disk, FakeNow()).load()!!.answers[1])
        s.answer(1, null)
        assertNull(session(disk, FakeNow()).load()!!.answers[1])
    }

    @Test fun horsConnexion_rienNeDependDuReseau() {
        // ExamSession ne reçoit que du stockage local : répondre, soumettre et rouvrir fonctionnent sans réseau.
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = session(disk, now)
        s.start()
        listOf(true, false, true, false).forEachIndexed { i, v -> s.answer(i, v) }
        s.submit()
        val loaded = session(disk, FakeNow(now.ms + 3 * MIN)).load()!!
        assertEquals(listOf<Boolean?>(true, false, true, false), loaded.answers)
        assertTrue(loaded.isSubmitted)
    }

    @Test fun ecritureInterrompue_laCopieDeSecoursEstUtilisee() {
        val disk = HashMap<String, String>()
        val s = session(disk, FakeNow())
        s.start()
        s.answer(0, true)
        disk["exam:t1"] = "v1|t1|12" // fichier principal tronqué par une coupure
        val loaded = session(disk, FakeNow()).load()
        assertNotNull(loaded)
        assertEquals(true, loaded!!.answers[0])
    }

    @Test fun codecAllerRetour() {
        val state = ExamState("id|avec|barres é", 10L, 20L, listOf(true, false, null), 30L, true)
        val back = ExamStateCodec.decode(ExamStateCodec.encode(state))!!
        assertEquals("id|avec|barres é", back.testId)
        assertEquals(listOf<Boolean?>(true, false, null), back.answers)
        assertEquals(30L, back.submittedAtMs)
        assertTrue(back.autoSubmitted)
    }

    @Test fun donneesIllisibles_donnentNullEtPasUneException() {
        assertNull(ExamStateCodec.decode(null))
        assertNull(ExamStateCodec.decode(""))
        assertNull(ExamStateCodec.decode("v1|a|b|c|TF|x|0"))
        assertNull(ExamStateCodec.decode("v1|a|1|2|TX|-|0"))
    }

    @Test fun indexHorsLimitesIgnore() {
        val disk = HashMap<String, String>()
        val s = session(disk, FakeNow())
        s.start()
        assertEquals(listOf<Boolean?>(null, null, null, null), s.answer(9, true)!!.answers)
    }
}

class ExamWriteRateTest {
    private class Counting(val inner: MemoryStorage = MemoryStorage()) : ExamStorage {
        var writes = 0
        override fun read(key: String) = inner.read(key)
        override fun write(key: String, value: String): Boolean { writes++; return inner.write(key, value) }
    }

    @Test fun lesTicksRapprochesNeReecriventPasLeStockage() {
        val now = FakeNow()
        val st = Counting()
        val s = ExamSession(st, "t1", 2) { now.ms }
        s.start()
        val after = st.writes
        repeat(10) { now.ms += 1_000; s.tick() } // 10 s : sous le pas de 15 s
        assertEquals(after, st.writes)
        now.ms += 6_000 // 16 s au total
        s.tick()
        assertTrue(st.writes > after)
    }
}
KALYNO_EOF_9

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ExamTestSupport.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ExamTestSupport.kt" <<'KALYNO_EOF_10'
package ci.kalyno.app.ui.psy

/** Stockage en mémoire pour les tests. `fail` simule une écriture qui échoue ; `disk` survit à une « fermeture ». */
internal class MemoryStorage(val disk: MutableMap<String, String> = HashMap()) : ExamStorage {
    override fun read(key: String): String? = disk[key]
    override fun write(key: String, value: String): Boolean { disk[key] = value; return true }
}

internal class FakeNow(var ms: Long = 1_000_000L) { operator fun invoke() = ms }

internal const val MIN = 60_000L
KALYNO_EOF_10

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ExamTimerTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ExamTimerTest.kt" <<'KALYNO_EOF_11'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTimerTest {
    private fun session(storage: ExamStorage, now: FakeNow, count: Int = 3) = ExamSession(storage, "t1", count) { now.ms }

    @Test fun laDureeEstDeQuatreVingtDixMinutes() {
        assertEquals(90L * 60_000L, ExamRules.DURATION_MS)
        val clock = ExamClock(startedAtMs = 0)
        assertEquals(90 * MIN, clock.remainingMs(0))
        assertEquals(60 * MIN, clock.remainingMs(30 * MIN))
        assertEquals(1L, clock.remainingMs(90 * MIN - 1))
        assertEquals(0L, clock.remainingMs(90 * MIN))
    }

    @Test fun lEcheanceEstExactementAQuatreVingtDixMinutes() {
        val clock = ExamClock(startedAtMs = 5_000)
        assertFalse(clock.isExpired(5_000 + 90 * MIN - 1))
        assertTrue(clock.isExpired(5_000 + 90 * MIN))
    }

    @Test fun repriseApresFermetureRetrouveLeTempsRestant() {
        val disk = HashMap<String, String>()
        val now = FakeNow(1_000_000L)
        session(MemoryStorage(disk), now).start()
        now.ms += 25 * MIN
        // « fermeture » : nouvelle session sur le même stockage, 25 min plus tard
        val reopened = session(MemoryStorage(disk), now).tick()
        assertNotNull(reopened)
        assertEquals(65 * MIN, reopened!!.clock.remainingMs(now.ms))
        assertFalse(reopened.isSubmitted)
    }

    @Test fun redemarrerNeRemetPasLeChronometreAZero() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val first = session(MemoryStorage(disk), now).start()
        now.ms += 10 * MIN
        val second = session(MemoryStorage(disk), now).start()
        assertEquals(first.startedAtMs, second.startedAtMs)
    }

    @Test fun soumissionAutomatiqueAZeroApresReouverture() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = session(MemoryStorage(disk), now)
        val started = s.start()
        s.answer(0, true)
        now.ms += 200 * MIN // l'application est restée fermée bien au-delà de 90 minutes
        val reopened = session(MemoryStorage(disk), now).tick()!!
        assertTrue(reopened.isSubmitted)
        assertTrue(reopened.autoSubmitted)
        assertEquals(started.startedAtMs + 90 * MIN, reopened.submittedAtMs)
        assertEquals(true, reopened.answers[0]) // la réponse donnée avant l'échéance est conservée
    }

    @Test fun soumissionAutomatiquePendantLeTest() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        now.ms += 90 * MIN - 1
        assertFalse(s.tick()!!.isSubmitted)
        now.ms += 1
        val end = s.tick()!!
        assertTrue(end.isSubmitted && end.autoSubmitted)
    }

    @Test fun aucuneReponseAcceptee_apresZero() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        s.answer(0, true)
        now.ms += 91 * MIN
        val after = s.answer(1, false)!!
        assertNull(after.answers[1])
        assertEquals(true, after.answers[0])
    }

    @Test fun reculerLHorlogeNeFaitPasGagnerDeTemps() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        now.ms += 80 * MIN
        s.tick()
        now.ms -= 60 * MIN // l'utilisateur recule l'heure du téléphone
        val state = s.tick()!!
        assertEquals(10 * MIN, state.clock.remainingMs(state.lastSeenMs))
        now.ms += 60 * MIN + 10 * MIN
        assertTrue(s.tick()!!.isSubmitted)
    }

    @Test fun soumissionVolontaireEstDefinitive() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        val done = s.submit()!!
        assertTrue(done.isSubmitted)
        assertFalse(done.autoSubmitted)
        now.ms += 5 * MIN
        assertEquals(done.submittedAtMs, s.submit()!!.submittedAtMs)
        assertEquals(null, s.answer(0, true)!!.answers[0])
    }
}
KALYNO_EOF_11

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ProfessorEvaluatorTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ProfessorEvaluatorTest.kt" <<'KALYNO_EOF_12'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProfessorEvaluatorTest {
    private val statements = listOf(
        ExamStatement("a", "Tous les élèves sont présents."),
        ExamStatement("b", "Au moins un élève est absent."),
        ExamStatement("c", "Le cours a lieu le lundi."),
        ExamStatement("d", "Le cours a lieu le mardi."),
        ExamStatement("e", "Il pleut."),
        ExamStatement("f", "Le sol est mouillé.")
    )
    private val relations = listOf(
        Relation(RelationType.NEGATION, "a", "b"),
        Relation(RelationType.EXCLUSIVE, "c", "d"),
        Relation(RelationType.IMPLICATION, "e", "f")
    )
    private fun eval(vararg answers: Boolean?) = ProfessorEvaluator.evaluate(statements, relations, answers.toList())

    @Test fun reponsesCoherentes_aucuneContradiction() {
        val e = eval(true, false, true, false, true, true)
        assertEquals(0, e.contradictions.size)
        assertEquals(3, e.checkedRelations)
    }

    @Test fun negation_vraiEtVrai() {
        val e = eval(true, true, null, null, null, null)
        assertEquals(1, e.contradictions.size)
        assertEquals(listOf("a", "b"), e.contradictions[0].statementIds)
        assertTrue(e.contradictions[0].explanation.contains("Tous les élèves sont présents."))
        assertTrue(e.contradictions[0].explanation.contains("opposées"))
    }

    @Test fun negation_fauxEtFaux() {
        assertEquals(1, eval(false, false, null, null, null, null).contradictions.size)
    }

    @Test fun negation_reponsesOpposees_estCoherent() {
        assertEquals(0, eval(true, false, null, null, null, null).contradictions.size)
        assertEquals(0, eval(false, true, null, null, null, null).contradictions.size)
    }

    @Test fun exclusion_seulementVraiEtVraiContredit() {
        assertEquals(1, eval(null, null, true, true, null, null).contradictions.size)
        assertEquals(0, eval(null, null, false, false, null, null).contradictions.size) // aucun jour : pas de contradiction
        assertEquals(0, eval(null, null, true, false, null, null).contradictions.size)
        assertEquals(0, eval(null, null, false, true, null, null).contradictions.size)
    }

    @Test fun implication_seulementVraiPuisFauxContredit() {
        val bad = eval(null, null, null, null, true, false)
        assertEquals(1, bad.contradictions.size)
        assertTrue(bad.contradictions[0].explanation.contains("entraîne"))
        assertEquals(0, eval(null, null, null, null, false, true).contradictions.size) // réciproque non imposée
        assertEquals(0, eval(null, null, null, null, false, false).contradictions.size)
        assertEquals(0, eval(null, null, null, null, true, true).contradictions.size)
    }

    @Test fun pasDeFauxPositifSurReponseManquante() {
        val e = eval(true, null, true, null, true, null)
        assertEquals(0, e.contradictions.size)
        assertEquals(0, e.checkedRelations)
    }

    @Test fun affirmationsSansLienNeSeContredisentJamais() {
        // « Il pleut » et « Le cours a lieu le lundi » : aucune relation déclarée, donc aucun signalement
        assertEquals(0, eval(null, null, true, null, false, null).contradictions.size)
    }

    @Test fun plusieursContradictionsSontToutesIdentifiees() {
        val e = eval(true, true, true, true, true, false)
        assertEquals(3, e.contradictions.size)
        assertEquals(setOf("a", "b", "c", "d", "e", "f"), e.contradictions.flatMap { it.statementIds }.toSet())
    }

    @Test fun relationEnDoubleComptePourUne() {
        val doubled = listOf(Relation(RelationType.NEGATION, "a", "b"), Relation(RelationType.NEGATION, "a", "b"))
        val e = ProfessorEvaluator.evaluate(statements, doubled, listOf(true, true, null, null, null, null))
        assertEquals(1, e.checkedRelations)
        assertEquals(1, e.contradictions.size)
    }

    @Test fun donneesInvalides_echouentFort() {
        try { ProfessorEvaluator.evaluate(statements, listOf(Relation(RelationType.NEGATION, "a", "zzz")), List(6) { null }); fail() } catch (_: IllegalArgumentException) {}
        try { ProfessorEvaluator.evaluate(statements, emptyList(), listOf(true)); fail() } catch (_: IllegalArgumentException) {}
    }
}
KALYNO_EOF_12

python3 - <<'KALYNO_PY'
import sys
p="app/src/main/java/ci/kalyno/app/ui/psy/PsyTestsScreen.kt"
s=open(p,encoding="utf-8").read()
if "ConsistencyExamScreen" in s:
    print("PsyTestsScreen.kt déjà patché.")
    sys.exit(0)
pairs=[

    ('private fun Entry(iconName', 'internal fun Entry(iconName'),

    ('    var showStats by rememberSaveable { mutableStateOf(false) }\n', '    var showStats by rememberSaveable { mutableStateOf(false) }\n    var showExam by rememberSaveable { mutableStateOf(false) }\n'),

    ('        else if (showStats) showStats = false\n', '        else if (showStats) showStats = false\n        else if (showExam) showExam = false\n'),

    ('        showStats -> "stats"\n', '        showStats -> "stats"\n        showExam -> "exam"\n'),

    ('                    current == "stats" -> PsyPerformance(api, levelId)\n', '                    current == "stats" -> PsyPerformance(api, levelId)\n                    current == "exam" -> ConsistencyExamScreen { page = it }\n'),

    ('                        KalynoPrimaryButton("Réessayer", onClick = { retry++ }, container = Petrol, content = OnPetrol)\n                    }\n                    data == null', '                        KalynoPrimaryButton("Réessayer", onClick = { retry++ }, container = Petrol, content = OnPetrol)\n                        ConsistencyExamEntry { page = 0; showExam = true }\n                    }\n                    data == null'),

    ('private fun PsyHome(data: Content, onStats: () -> Unit, onRetry: () -> Unit,', 'private fun PsyHome(data: Content, onStats: () -> Unit, onExam: () -> Unit, onRetry: () -> Unit,'),

    ('PsyHome(data, onStats = { showStats = true }, onRetry', 'PsyHome(data, onStats = { showStats = true }, onExam = { page = 0; showExam = true }, onRetry'),

    ('    if (data.tests.isEmpty()) {\n        Tile(modifier = Modifier.entrance(1)', '    Text("TEST DE COHÉRENCE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)\n    Box(Modifier.entrance(1)) { ConsistencyExamEntry(onExam) }\n    if (data.tests.isEmpty()) {\n        Tile(modifier = Modifier.entrance(1)'),

]
for old,new in pairs:
    if s.count(old)!=1:
        sys.exit("Ancre introuvable ou ambiguë dans PsyTestsScreen.kt (le fichier a changé ?) :\n"+old)
    s=s.replace(old,new)
open(p,"w",encoding="utf-8").write(s)
print("PsyTestsScreen.kt patché.")
KALYNO_PY
echo "Fichiers écrits."
if [ "$COMMIT" = 1 ]; then
  git add app/src
  git commit -m "Test de cohérence : chronomètre 90 min, sauvegarde, professeur évaluateur, validation 90 %, écran"
fi
if [ "$PUSH" = 1 ]; then git push; fi
echo "Étape suivante : le build GitHub Actions (android.yml) exécute testDebugUnitTest puis assemble l'APK."
