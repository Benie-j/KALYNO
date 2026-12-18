#!/usr/bin/env bash
# Correctif KALYNO v3 — le test de cohérence lit son contenu et sa durée dans Supabase.
#
# À lancer APRÈS kalyno-exam-patch-v2.sh (déjà poussé sur la branche psy-personnalite-sync), à la racine du dépôt :
#   bash kalyno-exam-patch-v3.sh [--commit] [--push]
#
# Ce que fait ce script :
#  - remplace le contenu et la durée écrits dans le code par une lecture de Supabase (tables psy_tests,
#    psy_questions, psy_coherence_relations), avec copie locale pour le hors-connexion ;
#  - fige la définition au démarrage d'un test : une modification en base ne change pas un test en cours ;
#  - ajoute la migration supabase/migrations/20261217_psy_coherence.sql (DÉJÀ APPLIQUÉE à la base, idempotente) ;
#  - ne modifie qu'une ligne de PsyTestsScreen.kt ; aucun workflow ni autre module touché.
set -euo pipefail
COMMIT=0; PUSH=0
for a in "$@"; do case "$a" in --commit) COMMIT=1;; --push) COMMIT=1; PUSH=1;; *) echo "Option inconnue : $a" >&2; exit 2;; esac; done
P=app/src/main/java/ci/kalyno/app/ui/psy
[ -f app/build.gradle.kts ] && [ -f "$P/PsyTestsScreen.kt" ] || { echo "Lance ce script à la racine du dépôt KALYNO." >&2; exit 1; }
[ -f "$P/ExamScreen.kt" ] || { echo "Applique d'abord kalyno-exam-patch-v2.sh (ExamScreen.kt est introuvable)." >&2; exit 1; }
grep -q "ConsistencyExamScreen" "$P/PsyTestsScreen.kt" || { echo "PsyTestsScreen.kt n'a pas le patch v2 : applique d'abord kalyno-exam-patch-v2.sh." >&2; exit 1; }

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamClock.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamClock.kt" <<'KALYNO_EOF_0'
package ci.kalyno.app.ui.psy

internal object ExamRules {
    /** Seuil de repli si la base ne renseigne pas `pass_percent` pour ce test. La durée, elle, vient toujours de la base. */
    const val DEFAULT_PASS_PERCENT: Int = 90
}

/**
 * Chronomètre à échéance absolue : il repose sur l'heure de départ (sauvegardée), pas sur un compteur en mémoire.
 * Fermer l'application ne l'arrête donc pas, et la reprise retrouve le temps restant exact.
 * La durée est celle du test (psy_tests.time_limit_seconds), figée au démarrage.
 */
internal class ExamClock(val startedAtMs: Long, val durationMs: Long) {
    val deadlineMs: Long get() = startedAtMs + durationMs

    /** Temps restant, entre 0 et la durée totale. Une horloge reculée ne fait jamais gagner de temps (voir ExamSession). */
    fun remainingMs(nowMs: Long): Long = (deadlineMs - nowMs).coerceIn(0L, durationMs)

    fun isExpired(nowMs: Long): Boolean = nowMs >= deadlineMs
}
KALYNO_EOF_0

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamDefinition.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamDefinition.kt" <<'KALYNO_EOF_1'
package ci.kalyno.app.ui.psy

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Le test tel que la base le décrit : titre, consigne, durée, seuil, affirmations (psy_questions) et liens logiques
 * (psy_coherence_relations). Rien de tout cela n'est écrit dans l'application.
 */
internal class ExamDefinition(
    val testId: String,
    val title: String,
    val instructions: String,
    val durationMs: Long,
    val passPercent: Int,
    val statements: List<ExamStatement>,
    val relations: List<Relation>
) {
    init {
        require(testId.isNotBlank()) { "Identifiant de test manquant." }
        require(durationMs > 0) { "Durée invalide." }
        require(passPercent in 1..100) { "Seuil de validation invalide." }
        require(statements.isNotEmpty()) { "Le test n'a aucune affirmation." }
        require(relations.isNotEmpty()) { "Le test n'a aucun lien logique : la cohérence ne pourrait pas être évaluée." }
        // Vérifie que chaque lien désigne deux affirmations connues et distinctes (lève une exception sinon).
        ProfessorEvaluator.evaluate(statements, relations, List(statements.size) { null })
    }

    val durationMinutes: Int get() = (durationMs / 60_000L).toInt()
}

internal object ExamDefinitions {
    private val types = mapOf(
        "negation" to RelationType.NEGATION,
        "exclusive" to RelationType.EXCLUSIVE,
        "implication" to RelationType.IMPLICATION
    )

    private fun text(row: Map<String, Any?>, key: String): String? = (row[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    private fun number(row: Map<String, Any?>, key: String): Long? = (row[key] as? Number)?.toLong()

    /**
     * Construit la définition à partir des lignes renvoyées par Supabase.
     * Toute anomalie lève IllegalArgumentException : mieux vaut ne pas proposer le test qu'en juger un mal décrit.
     */
    fun fromRows(test: Map<String, Any?>, questions: List<Map<String, Any?>>, relations: List<Map<String, Any?>>): ExamDefinition {
        val seconds = number(test, "time_limit_seconds") ?: throw IllegalArgumentException("Durée manquante.")
        val ordered = questions.sortedWith(compareBy({ number(it, "position") ?: 0L }, { text(it, "id") ?: "" }))
        return ExamDefinition(
            testId = text(test, "id") ?: throw IllegalArgumentException("Identifiant de test manquant."),
            title = text(test, "title") ?: "Test de cohérence",
            instructions = text(test, "instructions").orEmpty(),
            durationMs = seconds * 1000L,
            passPercent = number(test, "pass_percent")?.toInt() ?: ExamRules.DEFAULT_PASS_PERCENT,
            statements = ordered.map {
                ExamStatement(
                    text(it, "id") ?: throw IllegalArgumentException("Question sans identifiant."),
                    text(it, "prompt") ?: throw IllegalArgumentException("Question sans énoncé.")
                )
            },
            relations = relations.map {
                Relation(
                    types[text(it, "relation_type")] ?: throw IllegalArgumentException("Type de lien inconnu : ${it["relation_type"]}"),
                    text(it, "a_question_id") ?: throw IllegalArgumentException("Lien sans première affirmation."),
                    text(it, "b_question_id") ?: throw IllegalArgumentException("Lien sans seconde affirmation.")
                )
            }
        )
    }
}

/** Copie locale de la définition (hors connexion, et figée pour un test en cours). Format texte, une ligne par élément. */
internal object ExamDefinitionCodec {
    private const val VERSION = "v1"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    fun encode(d: ExamDefinition): String {
        val head = listOf(VERSION, enc(d.testId), enc(d.title), enc(d.instructions), d.durationMs, d.passPercent).joinToString("|")
        val statements = d.statements.map { "S|${enc(it.id)}|${enc(it.text)}" }
        val relations = d.relations.map { "R|${it.type.name}|${enc(it.a)}|${enc(it.b)}" }
        return (listOf(head) + statements + relations).joinToString("\n")
    }

    /** Null si le texte est absent, abîmé ou ne décrit pas un test valide. */
    fun decode(raw: String?): ExamDefinition? {
        if (raw.isNullOrBlank()) return null
        return try {
            val lines = raw.split("\n")
            val head = lines.first().split("|")
            if (head.size != 6 || head[0] != VERSION) return null
            val statements = ArrayList<ExamStatement>()
            val relations = ArrayList<Relation>()
            for (line in lines.drop(1)) {
                val p = line.split("|")
                when (p.firstOrNull()) {
                    "S" -> statements += ExamStatement(dec(p[1]), dec(p[2]))
                    "R" -> relations += Relation(RelationType.valueOf(p[1]), dec(p[2]), dec(p[3]))
                    else -> return null
                }
            }
            ExamDefinition(dec(head[1]), dec(head[2]), dec(head[3]), head[4].toLong(), head[5].toInt(), statements, relations)
        } catch (e: RuntimeException) {
            null
        }
    }
}
KALYNO_EOF_1

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamRepository.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamRepository.kt" <<'KALYNO_EOF_2'
package ci.kalyno.app.ui.psy

import org.json.JSONObject

/** Lit le test de cohérence dans Supabase, en garde une copie locale, et rouvre le test en cours même hors connexion. */
internal class ExamRepository(
    private val api: PsyApi,
    private val storage: ExamStorage,
    private val now: () -> Long
) {
    private companion object { const val CACHE_KEY = "exam:cache" }

    /**
     * La session à afficher :
     * 1. un test déjà commencé et non soumis passe avant tout (on ne change pas d'épreuve en route) ;
     * 2. sinon le test que la base propose (ou sa copie locale hors connexion), repris s'il a déjà un résultat ;
     * 3. sinon le dernier résultat gardé sur l'appareil. Null : rien à proposer.
     */
    suspend fun open(): ExamSession? {
        val active = ExamSession.resumeActive(storage, now)
        if (active != null && active.load()?.isSubmitted == false) return active
        val latest = latest() ?: return active
        return ExamSession.forTest(storage, latest.testId, now) ?: ExamSession(storage, latest, now)
    }

    /** Test publié (ou brouillon pour un administrateur : les règles d'accès de la base décident), sinon copie locale. */
    suspend fun latest(): ExamDefinition? {
        val fetched = runCatching { fetch() }
        if (fetched.isSuccess) {
            val definition = fetched.getOrNull()
            storage.write(CACHE_KEY, definition?.let { ExamDefinitionCodec.encode(it) } ?: "")
            return definition
        }
        return ExamDefinitionCodec.decode(storage.read(CACHE_KEY))
    }

    private suspend fun fetch(): ExamDefinition? {
        val test = api.list(
            "psy_tests?format=eq.coherence&select=id,title,instructions,time_limit_seconds,pass_percent&order=position,created_at&limit=1"
        ).firstOrNull() ?: return null
        val id = test.getString("id")
        val questions = api.list("psy_questions?test_id=eq.$id&select=id,position,prompt&order=position,id")
        val relations = api.list("psy_coherence_relations?test_id=eq.$id&select=relation_type,a_question_id,b_question_id")
        return ExamDefinitions.fromRows(test.toMap(), questions.map { it.toMap() }, relations.map { it.toMap() })
    }

    private fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { if (isNull(it)) null else get(it) }
}
KALYNO_EOF_2

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamResult.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamResult.kt" <<'KALYNO_EOF_3'
package ci.kalyno.app.ui.psy

internal enum class ExamStatus(val label: String) { VALIDATED("VALIDÉ"), NOT_VALIDATED("NON VALIDÉ") }

internal class ExamResult(
    /** Taux de cohérence, arrondi à l'entier inférieur : 89,9 % n'est jamais affiché 90 %. */
    val ratePercent: Int,
    /** Seuil appliqué (celui du test en base). */
    val passPercent: Int,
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
     * VALIDÉ seulement si le test est complet ET que le taux atteint le seuil du test (psy_tests.pass_percent) ; un test incomplet n'est jamais validé.
     */
    fun grade(statements: List<ExamStatement>, relations: List<Relation>, answers: List<Boolean?>, passPercent: Int): ExamResult {
        val evaluation = ProfessorEvaluator.evaluate(statements, relations, answers)
        val respected = evaluation.checkedRelations - evaluation.violatedRelations
        val rate = if (evaluation.checkedRelations == 0) 100 else respected * 100 / evaluation.checkedRelations
        val answered = answers.count { it != null }
        val complete = statements.isNotEmpty() && answered == statements.size
        val status = if (complete && rate >= passPercent) ExamStatus.VALIDATED else ExamStatus.NOT_VALIDATED
        return ExamResult(rate, passPercent, status, complete, answered, statements.size, evaluation)
    }
}

/** Note les réponses avec le seuil que la base fixe pour ce test. */
internal fun ExamDefinition.grade(answers: List<Boolean?>): ExamResult =
    ExamGrader.grade(statements, relations, answers, passPercent)
KALYNO_EOF_3

mkdir -p "$(dirname "app/src/main/java/ci/kalyno/app/ui/psy/ExamScreen.kt")"
cat > "app/src/main/java/ci/kalyno/app/ui/psy/ExamScreen.kt" <<'KALYNO_EOF_4'
package ci.kalyno.app.ui.psy

import android.content.Context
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
import androidx.compose.runtime.mutableIntStateOf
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

/** Tout ce dont l'écran a besoin : accès à Supabase, stockage local du compte actif, lecture du test. */
private class ExamEnv(context: Context) {
    val api = PsyApi(context)
    val storage = ExamPrefsStorage(context, api.userId().ifBlank { "local" })
    val repo = ExamRepository(api, storage) { System.currentTimeMillis() }
}

@Composable
private fun rememberExamEnv(): ExamEnv {
    val context = LocalContext.current.applicationContext
    return remember { ExamEnv(context) }
}

/**
 * Ligne d'accueil : n'apparaît que si la base propose un test (ou si un test est déjà commencé sur l'appareil).
 * Tant que le test est en brouillon, seuls les administrateurs le voient.
 */
@Composable
internal fun ConsistencyExamEntry(onClick: () -> Unit) {
    val env = rememberExamEnv()
    var session by remember { mutableStateOf<ExamSession?>(null) }
    LaunchedEffect(Unit) { session = runCatching { env.repo.open() }.getOrNull() }
    val s = session ?: return
    val state = remember(s) { s.tick() } // soumet automatiquement si l'échéance est passée pendant l'absence
    val definition = s.definition
    val detail = when {
        state == null -> "${definition.durationMinutes} min · ${definition.statements.size} affirmations Vrai/Faux"
        state.isSubmitted -> "Terminé · voir mon résultat"
        else -> "En cours · reprendre"
    }
    Text("TEST DE COHÉRENCE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
    Entry("clock", definition.title, detail, onClick)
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

/** Écran du test : charge la définition depuis la base (ou la copie locale), puis introduction, passation chronométrée et résultat. */
@Composable
internal fun ConsistencyExamScreen(onPage: (Int) -> Unit) {
    val env = rememberExamEnv()
    var attempt by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<ExamSession?>(null) }
    LaunchedEffect(attempt) {
        loaded = false
        session = runCatching { env.repo.open() }.getOrNull()
        loaded = true
    }
    val s = session
    when {
        !loaded -> Text("Chargement du test…", color = Dim)
        s == null -> {
            Text("Test de cohérence", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("Aucun test de cohérence n'est disponible pour le moment. Vérifie ta connexion puis réessaie.", color = Dim)
            KalynoPrimaryButton("Réessayer", onClick = { attempt++ }, container = Petrol, content = OnPetrol)
        }
        else -> ExamBody(s, onPage)
    }
}

/** Passation et résultat. onPage remet le défilement en haut à chaque étape (0 intro, 1 en cours, 2 résultat). */
@Composable
private fun ExamBody(session: ExamSession, onPage: (Int) -> Unit) {
    val definition = session.definition
    val statements = definition.statements
    var state by remember(session) { mutableStateOf(session.tick()) }
    var confirm by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = state?.isSubmitted == false

    // Chaque seconde : l'heure affichée et la vérification de l'échéance (soumission automatique à zéro).
    LaunchedEffect(session, running) {
        while (running) {
            now = System.currentTimeMillis()
            state = session.tick()
            delay(1000)
        }
    }

    val current = state
    val phase = if (current == null) 0 else if (current.isSubmitted) 2 else 1
    LaunchedEffect(phase) { onPage(phase) }

    Text(definition.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)

    when {
        current == null -> {
            Tile(modifier = Modifier.fillMaxWidth()) {
                if (definition.instructions.isNotBlank()) Text(definition.instructions, color = Ink)
                Text("Comment ça marche", fontWeight = FontWeight.SemiBold, color = Ink)
                Text("• ${statements.size} affirmations, à juger Vrai ou Faux.", color = Dim)
                Text("• Tu disposes de ${definition.durationMinutes} minutes. Le chronomètre continue même si tu fermes l'application.", color = Dim)
                Text("• Tes réponses sont enregistrées à chaque choix, même sans connexion.", color = Dim)
                Text("• À zéro, le test est soumis automatiquement.", color = Dim)
                Text("• Le test est VALIDÉ si toutes les affirmations ont une réponse et que le taux de cohérence atteint ${definition.passPercent} %.", color = Dim)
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
            val result = remember(current.submittedAtMs) { definition.grade(current.answers) }
            val ok = result.status == ExamStatus.VALIDATED
            Tile(color = if (ok) KalynoCorrectSoft else KalynoDangerSoft, border = if (ok) KalynoCorrect else KalynoDanger, modifier = Modifier.fillMaxWidth()) {
                Text(result.status.label, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = if (ok) KalynoCorrect else KalynoDanger)
                Text("Taux de cohérence : ${result.ratePercent} %", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text("Seuil de validation : ${result.passPercent} %", color = Dim)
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
                    val numbers = c.statementIds.joinToString(" et ") { id -> "n° ${statements.indexOfFirst { it.id == id } + 1}" }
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
    /** Durée du test, figée au démarrage : une modification en base ne change pas un test en cours. */
    val durationMs: Long,
    val startedAtMs: Long,
    /** Plus grande heure déjà observée : empêche de gagner du temps en reculant l'horloge du téléphone. */
    val lastSeenMs: Long,
    val answers: List<Boolean?>,
    val submittedAtMs: Long?,
    val autoSubmitted: Boolean
) {
    val isSubmitted: Boolean get() = submittedAtMs != null
    val clock: ExamClock get() = ExamClock(startedAtMs, durationMs)

    fun copy(
        lastSeenMs: Long = this.lastSeenMs,
        answers: List<Boolean?> = this.answers,
        submittedAtMs: Long? = this.submittedAtMs,
        autoSubmitted: Boolean = this.autoSubmitted
    ) = ExamState(testId, durationMs, startedAtMs, lastSeenMs, answers, submittedAtMs, autoSubmitted)
}

internal object ExamStateCodec {
    private const val VERSION = "v2"

    fun encode(s: ExamState): String {
        val answers = s.answers.joinToString("") { if (it == null) "-" else if (it) "T" else "F" }
        return listOf(
            VERSION, URLEncoder.encode(s.testId, "UTF-8"), s.durationMs, s.startedAtMs, s.lastSeenMs, answers,
            s.submittedAtMs ?: "", if (s.autoSubmitted) "1" else "0"
        ).joinToString("|")
    }

    /** Null si le texte est absent ou abîmé : l'appelant essaie alors la copie de secours. */
    fun decode(raw: String?): ExamState? {
        val p = raw?.split("|") ?: return null
        if (p.size != 8 || p[0] != VERSION) return null
        val duration = p[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val started = p[3].toLongOrNull() ?: return null
        val seen = p[4].toLongOrNull() ?: return null
        val answers = p[5].map { c -> when (c) { 'T' -> true; 'F' -> false; '-' -> null; else -> return null } }
        val submitted = if (p[6].isEmpty()) null else p[6].toLongOrNull() ?: return null
        return ExamState(URLDecoder.decode(p[1], "UTF-8"), duration, started, seen, answers, submitted, p[7] == "1")
    }
}

/**
 * Session du test : tout passe par le stockage local avant d'être confirmé, donc rien ne dépend de la connexion.
 * Deux copies (principale + secours) : si l'écriture est interrompue, l'autre reste lisible.
 */
internal class ExamSession(
    private val storage: ExamStorage,
    val definition: ExamDefinition,
    private val now: () -> Long
) {
    companion object {
        private const val LAST_SEEN_STEP_MS = 15_000L
        private const val ACTIVE_KEY = "exam:active"
        private fun defKey(testId: String) = "exam:$testId:def"

        /** Reprend le test déjà commencé : la définition utilisée est celle figée au démarrage, pas celle de la base. */
        fun forTest(storage: ExamStorage, testId: String, now: () -> Long): ExamSession? {
            val definition = ExamDefinitionCodec.decode(storage.read(defKey(testId))) ?: return null
            return ExamSession(storage, definition, now).takeIf { it.load() != null }
        }

        /** Le dernier test commencé sur cet appareil, utilisable sans connexion. */
        fun resumeActive(storage: ExamStorage, now: () -> Long): ExamSession? {
            val id = storage.read(ACTIVE_KEY)?.takeIf { it.isNotBlank() } ?: return null
            return forTest(storage, id, now)
        }
    }

    private val testId = definition.testId
    private val key = "exam:$testId"
    private val backupKey = "exam:$testId:bak"

    /** État sauvegardé, sans effet de bord. */
    fun load(): ExamState? = ExamStateCodec.decode(storage.read(key)) ?: ExamStateCodec.decode(storage.read(backupKey))

    /** Démarre le test, ou reprend celui déjà commencé (le chronomètre ne redémarre jamais). */
    fun start(): ExamState = tick() ?: begin()

    private fun begin(): ExamState {
        val t = now()
        // La définition est écrite avant l'état : un état sauvegardé a toujours sa définition.
        storage.write(defKey(testId), ExamDefinitionCodec.encode(definition))
        storage.write(ACTIVE_KEY, testId)
        return persist(ExamState(testId, definition.durationMs, t, t, List(definition.statements.size) { null }, null, false))
    }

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

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ConsistencyExamTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ConsistencyExamTest.kt" <<'KALYNO_EOF_6'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le contenu vient de la base : ces tests vérifient que les lignes créées par la migration forment un test cohérent et bien noté. */
class ConsistencyExamTest {
    private val d = SeedFixture.definition()

    /** Une façon cohérente de répondre : chaque lien est respecté. */
    private val coherent: List<Boolean?> = listOf(
        true, false, true, false, true, false, true, false, true, false, // 5 négations (Vrai / Faux)
        true, false, false, true,                                        // 2 exclusions
        false, true, false, true,                                        // 2 implications
        false, true                                                      // 1 négation
    )

    @Test fun contenuBienForme() {
        assertEquals(20, d.statements.size)
        assertEquals(10, d.relations.size)
        assertEquals(20, d.statements.map { it.id }.toSet().size)
        assertEquals(5400_000L, d.durationMs)
        assertEquals(90, d.durationMinutes)
        assertEquals(90, d.passPercent)
    }

    @Test fun reponsesCoherentes_valideA100() {
        val res = d.grade(coherent)
        assertEquals(100, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
    }

    @Test fun uneContradiction_donne90EtValide() {
        val a = coherent.toMutableList().also { it[1] = true } // « toujours à temps » ET « parfois en retard »
        val res = d.grade(a)
        assertEquals(90, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
        assertEquals(listOf("s01", "s02"), res.evaluation.contradictions.single().statementIds)
    }

    @Test fun deuxContradictions_nonValide() {
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true }
        val res = d.grade(a)
        assertEquals(80, res.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun lesTroisTypesDeLiensSontExerces() {
        assertTrue(d.relations.any { it.type == RelationType.NEGATION })
        assertTrue(d.relations.any { it.type == RelationType.EXCLUSIVE })
        assertTrue(d.relations.any { it.type == RelationType.IMPLICATION })
    }

    @Test fun testIncompletNeSeValidePas() {
        val res = d.grade(coherent.toMutableList().also { it[19] = null })
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun unSeuilPlusBasEnBase_changeLeStatutSansToucherAuCode() {
        val lenient = ExamDefinitions.fromRows(SeedFixture.test + ("pass_percent" to 80), SeedFixture.questions, SeedFixture.relations)
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true } // 80 %
        assertEquals(ExamStatus.NOT_VALIDATED, d.grade(a).status)
        assertEquals(ExamStatus.VALIDATED, lenient.grade(a).status)
    }
}
KALYNO_EOF_6

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/ExamDefinitionTest.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/ExamDefinitionTest.kt" <<'KALYNO_EOF_7'
package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExamDefinitionTest {
    private val test: Map<String, Any?> = mapOf("id" to "t", "title" to "Cohérence", "instructions" to "Consigne", "time_limit_seconds" to 5400, "pass_percent" to 90)
    private val qs = listOf(
        mapOf("id" to "b", "position" to 2, "prompt" to "Deuxième"),
        mapOf("id" to "a", "position" to 1, "prompt" to "Première")
    )
    private val rels = listOf(mapOf("relation_type" to "negation", "a_question_id" to "a", "b_question_id" to "b"))

    private fun rejected(block: () -> Unit) { try { block(); fail("exception attendue") } catch (_: IllegalArgumentException) {} }

    @Test fun durationVientDeTimeLimitSeconds() {
        assertEquals(5400_000L, ExamDefinitions.fromRows(test, qs, rels).durationMs)
        assertEquals(90, ExamDefinitions.fromRows(test, qs, rels).durationMinutes)
        assertEquals(30 * MIN, ExamDefinitions.fromRows(test + ("time_limit_seconds" to 1800), qs, rels).durationMs)
    }

    @Test fun seuilVientDePassPercent_etRepliSur90() {
        assertEquals(80, ExamDefinitions.fromRows(test + ("pass_percent" to 80), qs, rels).passPercent)
        assertEquals(90, ExamDefinitions.fromRows(test + ("pass_percent" to null), qs, rels).passPercent)
        assertEquals(90, ExamDefinitions.fromRows(test - "pass_percent", qs, rels).passPercent)
    }

    @Test fun affirmationsClasseesParPosition() {
        val d = ExamDefinitions.fromRows(test, qs, rels)
        assertEquals(listOf("a", "b"), d.statements.map { it.id })
        assertEquals("Première", d.statements[0].text)
    }

    @Test fun donneesInvalides_sontRefusees() {
        rejected { ExamDefinitions.fromRows(test - "time_limit_seconds", qs, rels) }
        rejected { ExamDefinitions.fromRows(test + ("pass_percent" to 0), qs, rels) }
        rejected { ExamDefinitions.fromRows(test + ("pass_percent" to 101), qs, rels) }
        rejected { ExamDefinitions.fromRows(test, emptyList(), rels) }
        rejected { ExamDefinitions.fromRows(test, qs, emptyList()) } // sans lien, la cohérence ne s'évalue pas
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("relation_type" to "inconnu"))) }
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("b_question_id" to "zzz"))) } // affirmation inconnue
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("b_question_id" to "a"))) } // lien d'une affirmation avec elle-même
        rejected { ExamDefinitions.fromRows(test, listOf(mapOf("id" to "a", "position" to 1, "prompt" to " ")), rels) }
    }

    @Test fun copieLocale_allerRetour() {
        val d = ExamDefinitions.fromRows(test + ("title" to "Titre | spécial é"), qs, rels)
        val back = ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(d))!!
        assertEquals("Titre | spécial é", back.title)
        assertEquals("Consigne", back.instructions)
        assertEquals(d.durationMs, back.durationMs)
        assertEquals(d.passPercent, back.passPercent)
        assertEquals(d.statements.map { it.id to it.text }, back.statements.map { it.id to it.text })
        assertEquals(d.relations, back.relations)
    }

    @Test fun copieLocaleAbimee_donneNull() {
        assertNull(ExamDefinitionCodec.decode(null))
        assertNull(ExamDefinitionCodec.decode(""))
        assertNull(ExamDefinitionCodec.decode("n'importe quoi"))
        assertNull(ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(ExamDefinitions.fromRows(test, qs, rels)).replace("NEGATION", "AUTRE")))
        assertNull(ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(ExamDefinitions.fromRows(test, qs, rels)).substringBefore("\nS|"))) // plus d'affirmation
    }

    @Test fun uneSessionDemarreeVoitLesTextesDeLaBase() {
        val d = ExamDefinitions.fromRows(test, qs, rels)
        assertTrue(d.statements.all { it.text.isNotBlank() })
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

    private fun grade(a: List<Boolean?>, pass: Int = 90) = ExamGrader.grade(statements, relations, a, pass)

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
        val r = ExamGrader.grade(st, rel, ans, 90)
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
        assertEquals(ExamStatus.NOT_VALIDATED, ExamGrader.grade(emptyList(), emptyList(), emptyList(), 90).status)
    }

    @Test fun lesContradictionsRestentConsultables() {
        val r = grade(answers(2))
        assertEquals(2, r.evaluation.contradictions.size)
        assertTrue(r.evaluation.contradictions.all { it.explanation.isNotBlank() })
    }

    @Test fun leSeuilVientDuTest_pasDuCode() {
        val a = answers(2) // 80 %
        assertEquals(ExamStatus.NOT_VALIDATED, grade(a, pass = 90).status)
        assertEquals(ExamStatus.VALIDATED, grade(a, pass = 80).status)
        assertEquals(80, grade(a, pass = 80).passPercent)
        assertEquals(ExamStatus.NOT_VALIDATED, grade(answers(1), pass = 100).status) // 90 % < 100 %
        assertEquals(ExamStatus.VALIDATED, grade(answers(0), pass = 100).status)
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
        examSession(MemoryStorage(disk), now, testDefinition(count = count))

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

    @Test fun laDefinitionEstGardeeSurLAppareilPourRepartirSansConnexion() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        session(disk, now, count = 4).start()
        val resumed = ExamSession.resumeActive(MemoryStorage(disk)) { now.ms }
        assertNotNull(resumed)
        assertEquals(4, resumed!!.definition.statements.size)
        assertEquals("Affirmation 3.", resumed.definition.statements[2].text)
    }

    @Test fun ecritureInterrompue_laCopieDeSecoursEstUtilisee() {
        val disk = HashMap<String, String>()
        val s = session(disk, FakeNow())
        s.start()
        s.answer(0, true)
        disk["exam:t1"] = "v2|t1|54" // fichier principal tronqué par une coupure
        val loaded = session(disk, FakeNow()).load()
        assertNotNull(loaded)
        assertEquals(true, loaded!!.answers[0])
    }

    @Test fun codecAllerRetour() {
        val state = ExamState("id|avec|barres é", 90 * MIN, 10L, 20L, listOf(true, false, null), 30L, true)
        val back = ExamStateCodec.decode(ExamStateCodec.encode(state))!!
        assertEquals("id|avec|barres é", back.testId)
        assertEquals(90 * MIN, back.durationMs)
        assertEquals(listOf<Boolean?>(true, false, null), back.answers)
        assertEquals(30L, back.submittedAtMs)
        assertTrue(back.autoSubmitted)
    }

    @Test fun donneesIllisibles_donnentNullEtPasUneException() {
        assertNull(ExamStateCodec.decode(null))
        assertNull(ExamStateCodec.decode(""))
        assertNull(ExamStateCodec.decode("v2|a|b|c|d|TF|x|0"))
        assertNull(ExamStateCodec.decode("v2|a|1000|1|2|TX|-|0"))
        assertNull(ExamStateCodec.decode("v2|a|0|1|2|TF|-|0")) // durée nulle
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
        val s = examSession(st, now, testDefinition(count = 2))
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

/** Stockage en mémoire pour les tests ; `disk` survit à une « fermeture » de l'application. */
internal class MemoryStorage(val disk: MutableMap<String, String> = HashMap()) : ExamStorage {
    override fun read(key: String): String? = disk[key]
    override fun write(key: String, value: String): Boolean { disk[key] = value; return true }
}

internal class FakeNow(var ms: Long = 1_000_000L)

internal const val MIN = 60_000L

/** Définition minimale : `count` affirmations, q1 et q2 opposées. La durée vient de l'argument, comme de la base. */
internal fun testDefinition(count: Int = 3, durationMs: Long = 90 * MIN, id: String = "t1", pass: Int = 90) = ExamDefinition(
    testId = id, title = "Test", instructions = "", durationMs = durationMs, passPercent = pass,
    statements = (1..count).map { ExamStatement("q$it", "Affirmation $it.") },
    relations = listOf(Relation(RelationType.NEGATION, "q1", "q2"))
)

internal fun examSession(storage: ExamStorage, now: FakeNow, definition: ExamDefinition = testDefinition()) =
    ExamSession(storage, definition) { now.ms }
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
    @Test fun lHorlogeSuitLaDureeDonnee() {
        val clock = ExamClock(startedAtMs = 0, durationMs = 90 * MIN)
        assertEquals(90 * MIN, clock.remainingMs(0))
        assertEquals(60 * MIN, clock.remainingMs(30 * MIN))
        assertEquals(1L, clock.remainingMs(90 * MIN - 1))
        assertEquals(0L, clock.remainingMs(90 * MIN))
    }

    @Test fun lEcheanceEstExactementALaFinDeLaDuree() {
        val clock = ExamClock(startedAtMs = 5_000, durationMs = 90 * MIN)
        assertFalse(clock.isExpired(5_000 + 90 * MIN - 1))
        assertTrue(clock.isExpired(5_000 + 90 * MIN))
    }

    @Test fun laDureeVientDeLaBase_pasDuCode() {
        // Un test configuré à 30 minutes expire à 30 minutes ; un test à 90 minutes à 90.
        for (minutes in listOf(30L, 45L, 90L, 120L)) {
            val now = FakeNow()
            val s = examSession(MemoryStorage(), now, testDefinition(durationMs = minutes * MIN))
            val started = s.start()
            assertEquals(minutes * MIN, started.durationMs)
            assertEquals(minutes * MIN, started.clock.remainingMs(now.ms))
            now.ms += minutes * MIN - 1
            assertFalse(s.tick()!!.isSubmitted)
            now.ms += 1
            assertTrue(s.tick()!!.isSubmitted)
        }
    }

    @Test fun uneModificationEnBase_nAffectePasUnTestEnCours() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        examSession(MemoryStorage(disk), now, testDefinition(durationMs = 90 * MIN)).start()
        now.ms += 10 * MIN
        // La base passe ensuite à 30 minutes ; l'appareil reprend le test avec sa définition figée au démarrage.
        val resumed = ExamSession.forTest(MemoryStorage(disk), "t1") { now.ms }!!
        assertEquals(90 * MIN, resumed.definition.durationMs)
        assertEquals(80 * MIN, resumed.tick()!!.clock.remainingMs(now.ms))
    }

    @Test fun repriseApresFermetureRetrouveLeTempsRestant() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        examSession(MemoryStorage(disk), now).start()
        now.ms += 25 * MIN
        val reopened = ExamSession.resumeActive(MemoryStorage(disk)) { now.ms }!!.tick()
        assertNotNull(reopened)
        assertEquals(65 * MIN, reopened!!.clock.remainingMs(now.ms))
        assertFalse(reopened.isSubmitted)
    }

    @Test fun redemarrerNeRemetPasLeChronometreAZero() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val first = examSession(MemoryStorage(disk), now).start()
        now.ms += 10 * MIN
        val second = examSession(MemoryStorage(disk), now).start()
        assertEquals(first.startedAtMs, second.startedAtMs)
    }

    @Test fun soumissionAutomatiqueAZeroApresReouverture() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = examSession(MemoryStorage(disk), now)
        val started = s.start()
        s.answer(0, true)
        now.ms += 200 * MIN // l'application est restée fermée bien au-delà de l'échéance
        val reopened = ExamSession.resumeActive(MemoryStorage(disk)) { now.ms }!!.tick()!!
        assertTrue(reopened.isSubmitted)
        assertTrue(reopened.autoSubmitted)
        assertEquals(started.startedAtMs + 90 * MIN, reopened.submittedAtMs)
        assertEquals(true, reopened.answers[0]) // la réponse donnée avant l'échéance est conservée
    }

    @Test fun aucuneReponseAcceptee_apresZero() {
        val now = FakeNow()
        val s = examSession(MemoryStorage(), now)
        s.start()
        s.answer(0, true)
        now.ms += 91 * MIN
        val after = s.answer(1, false)!!
        assertNull(after.answers[1])
        assertEquals(true, after.answers[0])
    }

    @Test fun reculerLHorlogeNeFaitPasGagnerDeTemps() {
        val now = FakeNow()
        val s = examSession(MemoryStorage(), now)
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
        val s = examSession(MemoryStorage(), now)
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

mkdir -p "$(dirname "app/src/test/java/ci/kalyno/app/ui/psy/SeedFixture.kt")"
cat > "app/src/test/java/ci/kalyno/app/ui/psy/SeedFixture.kt" <<'KALYNO_EOF_12'
package ci.kalyno.app.ui.psy

/** Lignes telles que Supabase les renvoie pour le test de cohérence créé par la migration 20261217_psy_coherence (mêmes textes, mêmes liens). */
internal object SeedFixture {
    val test: Map<String, Any?> = mapOf(
        "id" to "test-1",
        "title" to "Test de cohérence",
        "instructions" to "Simulation d'entraînement conçue par KALYNO, non officielle. Juge chaque affirmation Vrai ou Faux en restant sincère : le professeur évaluateur repère les réponses qui se contredisent.",
        "time_limit_seconds" to 5400,
        "pass_percent" to 90
    )

    val questions: List<Map<String, Any?>> = listOf(
        mapOf("id" to "s01", "position" to 1, "prompt" to "Je termine toujours mes tâches à temps."),
        mapOf("id" to "s02", "position" to 2, "prompt" to "Il m'arrive de terminer mes tâches en retard."),
        mapOf("id" to "s03", "position" to 3, "prompt" to "Je ne perds jamais mon calme."),
        mapOf("id" to "s04", "position" to 4, "prompt" to "Il m'arrive de perdre mon calme."),
        mapOf("id" to "s05", "position" to 5, "prompt" to "Je préfère toujours travailler seul(e)."),
        mapOf("id" to "s06", "position" to 6, "prompt" to "Il m'arrive de préférer travailler en groupe."),
        mapOf("id" to "s07", "position" to 7, "prompt" to "Je n'ai jamais menti."),
        mapOf("id" to "s08", "position" to 8, "prompt" to "Il m'est déjà arrivé de mentir."),
        mapOf("id" to "s09", "position" to 9, "prompt" to "Je respecte toujours les consignes."),
        mapOf("id" to "s10", "position" to 10, "prompt" to "Il m'arrive de ne pas respecter une consigne."),
        mapOf("id" to "s11", "position" to 11, "prompt" to "Je suis toujours en avance à mes rendez-vous."),
        mapOf("id" to "s12", "position" to 12, "prompt" to "Je suis souvent en retard à mes rendez-vous."),
        mapOf("id" to "s13", "position" to 13, "prompt" to "Je ne demande jamais d'aide, même quand je suis en difficulté."),
        mapOf("id" to "s14", "position" to 14, "prompt" to "Quand je suis en difficulté, je demande de l'aide."),
        mapOf("id" to "s15", "position" to 15, "prompt" to "J'ai déjà dirigé un groupe."),
        mapOf("id" to "s16", "position" to 16, "prompt" to "J'ai déjà travaillé en groupe."),
        mapOf("id" to "s17", "position" to 17, "prompt" to "J'ai déjà enseigné quelque chose à des enfants."),
        mapOf("id" to "s18", "position" to 18, "prompt" to "J'ai déjà expliqué une notion à quelqu'un."),
        mapOf("id" to "s19", "position" to 19, "prompt" to "Je ne remets jamais à plus tard ce que je dois faire."),
        mapOf("id" to "s20", "position" to 20, "prompt" to "Il m'arrive de remettre à plus tard ce que je dois faire.")
    )

    val relations: List<Map<String, Any?>> = listOf(
        mapOf("relation_type" to "negation", "a_question_id" to "s01", "b_question_id" to "s02"),
        mapOf("relation_type" to "negation", "a_question_id" to "s03", "b_question_id" to "s04"),
        mapOf("relation_type" to "negation", "a_question_id" to "s05", "b_question_id" to "s06"),
        mapOf("relation_type" to "negation", "a_question_id" to "s07", "b_question_id" to "s08"),
        mapOf("relation_type" to "negation", "a_question_id" to "s09", "b_question_id" to "s10"),
        mapOf("relation_type" to "exclusive", "a_question_id" to "s11", "b_question_id" to "s12"),
        mapOf("relation_type" to "exclusive", "a_question_id" to "s13", "b_question_id" to "s14"),
        mapOf("relation_type" to "implication", "a_question_id" to "s15", "b_question_id" to "s16"),
        mapOf("relation_type" to "implication", "a_question_id" to "s17", "b_question_id" to "s18"),
        mapOf("relation_type" to "negation", "a_question_id" to "s19", "b_question_id" to "s20")
    )

    fun definition(): ExamDefinition = ExamDefinitions.fromRows(test, questions, relations)
}
KALYNO_EOF_12

mkdir -p "$(dirname "supabase/migrations/20261217_psy_coherence.sql")"
cat > "supabase/migrations/20261217_psy_coherence.sql" <<'KALYNO_EOF_13'
-- Test de cohérence géré dans la base : contenu, durée, seuil de validation et liens logiques.
-- Le test est créé au statut 'draft' : seuls les administrateurs le voient tant qu'il n'est pas publié.
-- Idempotente : peut être rejouée sans écraser un test déjà modifié ou publié.
--
-- Retour arrière (manuel) :
--   delete from public.psy_tests where id = md5('coherence-v1:test')::uuid;   -- supprime aussi questions et liens (cascade)
--   delete from public.psy_categories where id = md5('coherence-v1:category')::uuid;
--   drop table if exists public.psy_coherence_relations;
--   alter table public.psy_questions drop constraint if exists psy_questions_id_test_key;
--   alter table public.psy_tests drop column if exists pass_percent;
--   alter table public.psy_tests drop constraint psy_tests_format_check,
--     add constraint psy_tests_format_check check (format is null or format = any (array['aptitude','personality']));

-- 1. Nouveau format de test : 'coherence'. Les anciennes versions de l'app l'ignorent (format inconnu = test masqué).
alter table public.psy_tests drop constraint if exists psy_tests_format_check;
alter table public.psy_tests add constraint psy_tests_format_check
  check (format is null or format = any (array['aptitude'::text, 'personality'::text, 'coherence'::text]));

-- 2. Seuil de validation propre à chaque test (la durée reste time_limit_seconds).
alter table public.psy_tests add column if not exists pass_percent smallint;
alter table public.psy_tests drop constraint if exists psy_tests_pass_percent_check;
alter table public.psy_tests add constraint psy_tests_pass_percent_check
  check (pass_percent is null or (pass_percent >= 1 and pass_percent <= 100));

-- 3. Les liens logiques ne peuvent relier que deux questions du même test.
do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'psy_questions_id_test_key') then
    alter table public.psy_questions add constraint psy_questions_id_test_key unique (id, test_id);
  end if;
end $$;

create table if not exists public.psy_coherence_relations (
  id uuid primary key default gen_random_uuid(),
  test_id uuid not null references public.psy_tests(id) on delete cascade,
  relation_type text not null check (relation_type = any (array['negation'::text, 'exclusive'::text, 'implication'::text])),
  a_question_id uuid not null,
  b_question_id uuid not null,
  created_at timestamptz not null default now(),
  constraint psy_coherence_relations_distinct check (a_question_id <> b_question_id),
  constraint psy_coherence_relations_a_fkey foreign key (a_question_id, test_id)
    references public.psy_questions (id, test_id) on delete cascade,
  constraint psy_coherence_relations_b_fkey foreign key (b_question_id, test_id)
    references public.psy_questions (id, test_id) on delete cascade,
  constraint psy_coherence_relations_unique unique (test_id, relation_type, a_question_id, b_question_id)
);
comment on table public.psy_coherence_relations is
  'negation : a et b opposées ; exclusive : a et b jamais toutes deux vraies ; implication : a vraie entraîne b vraie.';
create index if not exists psy_coherence_relations_test_idx on public.psy_coherence_relations (test_id);

alter table public.psy_coherence_relations enable row level security;
drop policy if exists psy_coherence_relations_read on public.psy_coherence_relations;
create policy psy_coherence_relations_read on public.psy_coherence_relations for select to authenticated
  using (exists (select 1 from public.psy_tests t join public.psy_categories c on c.id = t.category_id
                 where t.id = psy_coherence_relations.test_id and t.status = 'published' and c.is_active));
drop policy if exists psy_coherence_relations_admin on public.psy_coherence_relations;
create policy psy_coherence_relations_admin on public.psy_coherence_relations for all to authenticated
  using ((select public.is_admin())) with check ((select public.is_admin()));
revoke all on public.psy_coherence_relations from anon, authenticated;
grant select, insert, update, delete on public.psy_coherence_relations to authenticated;

-- 4. Contenu : catégorie, test (draft), 20 affirmations, 10 liens.
insert into public.psy_categories (id, level_id, slug, title, description, position, is_active)
values (md5('coherence-v1:category')::uuid, 'TLE_A3', 'coherence', 'Test de cohérence',
        'Affirmations Vrai/Faux dont le professeur évaluateur contrôle la cohérence.', 90, true)
on conflict do nothing;

insert into public.psy_tests (id, category_id, difficulty, title, instructions, time_limit_seconds, position, status, format, source, pass_percent)
select md5('coherence-v1:test')::uuid, c.id, 'intermediaire', 'Test de cohérence',
       'Simulation d''entraînement conçue par KALYNO, non officielle. Juge chaque affirmation Vrai ou Faux en restant sincère : le professeur évaluateur repère les réponses qui se contredisent.',
       5400, 2, 'draft', 'coherence',
       'Simulation KALYNO — contenu original d''entraînement ; non officiel', 90
from public.psy_categories c where c.level_id = 'TLE_A3' and c.slug = 'coherence'
on conflict (id) do nothing;

-- correct_index est obligatoire dans le schéma : valeur neutre (0), ignorée par ce format.
insert into public.psy_questions (id, test_id, position, prompt, choices, correct_index, explanation, points)
select md5('coherence-v1:' || v.k)::uuid, md5('coherence-v1:test')::uuid, v.pos, v.prompt,
       '[{"text":"Vrai"},{"text":"Faux"}]'::jsonb, 0, '', 1
from (values
    ('s01', 1, 'Je termine toujours mes tâches à temps.'),
    ('s02', 2, 'Il m''arrive de terminer mes tâches en retard.'),
    ('s03', 3, 'Je ne perds jamais mon calme.'),
    ('s04', 4, 'Il m''arrive de perdre mon calme.'),
    ('s05', 5, 'Je préfère toujours travailler seul(e).'),
    ('s06', 6, 'Il m''arrive de préférer travailler en groupe.'),
    ('s07', 7, 'Je n''ai jamais menti.'),
    ('s08', 8, 'Il m''est déjà arrivé de mentir.'),
    ('s09', 9, 'Je respecte toujours les consignes.'),
    ('s10', 10, 'Il m''arrive de ne pas respecter une consigne.'),
    ('s11', 11, 'Je suis toujours en avance à mes rendez-vous.'),
    ('s12', 12, 'Je suis souvent en retard à mes rendez-vous.'),
    ('s13', 13, 'Je ne demande jamais d''aide, même quand je suis en difficulté.'),
    ('s14', 14, 'Quand je suis en difficulté, je demande de l''aide.'),
    ('s15', 15, 'J''ai déjà dirigé un groupe.'),
    ('s16', 16, 'J''ai déjà travaillé en groupe.'),
    ('s17', 17, 'J''ai déjà enseigné quelque chose à des enfants.'),
    ('s18', 18, 'J''ai déjà expliqué une notion à quelqu''un.'),
    ('s19', 19, 'Je ne remets jamais à plus tard ce que je dois faire.'),
    ('s20', 20, 'Il m''arrive de remettre à plus tard ce que je dois faire.')
) as v(k, pos, prompt)
where exists (select 1 from public.psy_tests where id = md5('coherence-v1:test')::uuid)
on conflict (id) do nothing;

insert into public.psy_coherence_relations (test_id, relation_type, a_question_id, b_question_id)
select md5('coherence-v1:test')::uuid, v.t, md5('coherence-v1:' || v.a)::uuid, md5('coherence-v1:' || v.b)::uuid
from (values
    ('negation', 's01', 's02'),
    ('negation', 's03', 's04'),
    ('negation', 's05', 's06'),
    ('negation', 's07', 's08'),
    ('negation', 's09', 's10'),
    ('exclusive', 's11', 's12'),
    ('exclusive', 's13', 's14'),
    ('implication', 's15', 's16'),
    ('implication', 's17', 's18'),
    ('negation', 's19', 's20')
) as v(t, a, b)
where exists (select 1 from public.psy_tests where id = md5('coherence-v1:test')::uuid)
on conflict (test_id, relation_type, a_question_id, b_question_id) do nothing;
KALYNO_EOF_13

rm -f "app/src/main/java/ci/kalyno/app/ui/psy/ConsistencyExam.kt"

python3 - <<'KALYNO_PY'
import sys
p="app/src/main/java/ci/kalyno/app/ui/psy/PsyTestsScreen.kt"
s=open(p,encoding="utf-8").read()
old='    Text("TEST DE COHÉRENCE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)\n    Box(Modifier.entrance(1)) { ConsistencyExamEntry(onExam) }\n'
new='    ConsistencyExamEntry(onExam)\n'
if old in s:
    s=s.replace(old,new); open(p,"w",encoding="utf-8").write(s); print("PsyTestsScreen.kt mis à jour.")
elif new in s:
    print("PsyTestsScreen.kt déjà à jour.")
else:
    sys.exit("Ancre introuvable dans PsyTestsScreen.kt (le fichier a changé depuis la v2) : ne rien committer.")
KALYNO_PY
echo "Fichiers écrits."
if [ "$COMMIT" = 1 ]; then
  git add app/src supabase/migrations
  git commit -m "Test de cohérence : contenu, durée et seuil lus dans Supabase (copie locale, définition figée au démarrage)"
fi
if [ "$PUSH" = 1 ]; then git push; fi
echo "Étape suivante : le build GitHub Actions exécute testDebugUnitTest puis assemble l'APK."
