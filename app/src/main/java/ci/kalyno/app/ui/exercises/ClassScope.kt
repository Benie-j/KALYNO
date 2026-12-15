package ci.kalyno.app.ui.exercises

import org.json.JSONObject

/**
 * Étanchéité entre classes pour les exercices générés : un exercice d'une autre classe n'apparaît JAMAIS,
 * même s'il est encore dans le cache du téléphone ou dans la réponse du serveur (élève qui a changé de classe,
 * ou deuxième compte sur le même téléphone).
 *
 * Règle stricte : on n'affiche un exercice que si l'on peut PROUVER qu'il est de la classe active.
 * Un exercice dont la classe ne peut pas être établie est masqué (jamais rangé dans « Autres exercices »).
 *
 * Kotlin pur (hors [JSONObject], réel dans les tests JVM) : aucune dépendance Android.
 */
internal object ClassScope {

    /**
     * @param exerciseLevelId classe portée par l'exercice lui-même (`level_id`), si le serveur la renvoie
     * @param subjectId       discipline de l'exercice (`subject_id`)
     * @param chapterId       leçon de l'exercice (`chapter_id`)
     * @param levelId         classe active de l'élève
     * @param levelSubjectIds disciplines connues de la classe active
     * @param levelChapterIds leçons connues de la classe active
     */
    fun belongs(
        exerciseLevelId: String?,
        subjectId: String?,
        chapterId: String?,
        levelId: String,
        levelSubjectIds: Set<String>,
        levelChapterIds: Set<String>
    ): Boolean {
        // 1) Le serveur dit de quelle classe est l'exercice : c'est la seule vérité
        val declared = exerciseLevelId?.trim().orEmpty()
        if (declared.isNotEmpty()) return declared == levelId

        // 2) Sinon, la leçon ou la discipline doit appartenir au contenu de la classe active
        val chapter = chapterId?.trim().orEmpty()
        if (chapter.isNotEmpty() && chapter in levelChapterIds) return true
        val subject = subjectId?.trim().orEmpty()
        return subject.isNotEmpty() && subject in levelSubjectIds
    }

    fun belongs(
        exercise: JSONObject,
        levelId: String,
        levelSubjectIds: Set<String>,
        levelChapterIds: Set<String>
    ): Boolean = belongs(
        exerciseLevelId = exercise.textOrNull("level_id"),
        subjectId = exercise.textOrNull("subject_id"),
        chapterId = exercise.textOrNull("chapter_id"),
        levelId = levelId,
        levelSubjectIds = levelSubjectIds,
        levelChapterIds = levelChapterIds
    )

    /**
     * Clé du cache local des exercices : un cache par compte ET par classe.
     * Deux comptes, ou deux classes, ne partagent jamais la même liste.
     */
    fun cacheKey(userId: String?, levelId: String): String {
        fun clean(value: String?) = value.orEmpty().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "items_${clean(userId).ifEmpty { "anonyme" }}_${clean(levelId)}"
    }

    /** Ancienne clé unique (toutes classes et tous comptes mélangés) : à supprimer, jamais à relire. */
    const val LEGACY_CACHE_KEY = "items"

    private fun JSONObject.textOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }
}
