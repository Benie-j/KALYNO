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
