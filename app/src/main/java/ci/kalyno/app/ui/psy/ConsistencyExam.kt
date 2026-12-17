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
