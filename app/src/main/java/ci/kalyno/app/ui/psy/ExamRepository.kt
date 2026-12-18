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
