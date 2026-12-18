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
