package ci.kalyno.app.data.dashboard

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import ci.kalyno.app.data.dojo.QuestionWithLesson
import ci.kalyno.app.data.srs.CardProgressEntity
import ci.kalyno.app.data.srs.FlashcardEntity
import ci.kalyno.app.data.srs.ReviewLogEntity
import ci.kalyno.app.data.srs.SubjectEntity

/** Dernière introduction d'une nouvelle carte pour une matière. */
data class SubjectActivity(
    val subjectId: String,
    val lastIntroducedAt: Long
)

/** Une leçon publiée, telle qu'elle est rangée dans Room (sert à « Reprendre l'aventure »). */
data class LessonRef(val id: String, val subjectId: String, val title: String)

@Dao
interface DashboardDao {

    @Query("SELECT id, subjectId, title FROM catalog_lessons WHERE id = :lessonId LIMIT 1")
    suspend fun lessonRef(lessonId: String): LessonRef?

    @Query("SELECT id, subjectId, title FROM catalog_lessons WHERE title = :title")
    suspend fun lessonRefsByTitle(title: String): List<LessonRef>

    @Query("SELECT id FROM flashcards WHERE lessonId = :lessonId")
    suspend fun flashcardIdsOfLesson(lessonId: String): List<String>

    // @Upsert (et non REPLACE) : REPLACE supprimerait en cascade la progression SRS des cartes.
    @Upsert
    suspend fun upsertSubjects(items: List<SubjectEntity>)

    @Upsert
    suspend fun upsertFlashcards(items: List<FlashcardEntity>)

    @Query("SELECT id FROM subjects WHERE filiere = :levelId")
    suspend fun subjectIdsForLevel(levelId: String): List<String>

    @Query("SELECT * FROM subjects WHERE filiere = :levelId")
    suspend fun subjectsForLevel(levelId: String): List<SubjectEntity>

    @Query("SELECT flashcardId FROM card_progress WHERE studentId = :studentId")
    suspend fun progressedCardIds(studentId: String): List<String>

    @Query("SELECT * FROM flashcards WHERE id IN (:ids)")
    suspend fun flashcardsByIds(ids: List<String>): List<FlashcardEntity>

    @Query("SELECT * FROM flashcards WHERE subjectId = :subjectId")
    suspend fun flashcardsForSubject(subjectId: String): List<FlashcardEntity>

    @Query("SELECT id FROM flashcards WHERE subjectId = :subjectId")
    suspend fun flashcardIdsForSubject(subjectId: String): List<String>

    /** Retire des cartes (la progression associee part avec elles). */
    @Query("DELETE FROM flashcards WHERE id IN (:ids)")
    suspend fun deleteFlashcardsByIds(ids: List<String>)

    /** Matieres techniques des anciens exercices libres (`libre_<classe>`), a purger. */
    @Query("SELECT id FROM subjects WHERE substr(id, 1, 6) = 'libre_'")
    suspend fun legacyFreeSubjectIds(): List<String>

    @Query("DELETE FROM subjects WHERE id IN (:ids)")
    suspend fun deleteSubjectsByIds(ids: List<String>)

    /** Cartes avec leur leçon parente (relation Room, une seule lecture groupée pour la session du Dojo). */
    @Transaction
    @Query("SELECT * FROM flashcards WHERE id IN (:ids)")
    suspend fun questionsWithLesson(ids: List<String>): List<QuestionWithLesson>

    /** Nouvelles cartes découvertes depuis [sinceMillis] (première révision = intervalle avant 0). */
    @Query(
        "SELECT COUNT(*) FROM review_log l " +
            "INNER JOIN flashcards f ON f.id = l.flashcardId " +
            "INNER JOIN subjects s ON s.id = f.subjectId " +
            "WHERE l.studentId = :studentId AND l.intervalBefore = 0 AND l.reviewedAt >= :sinceMillis " +
            "AND s.filiere = :levelId"
    )
    suspend fun countIntroducedSince(studentId: String, sinceMillis: Long, levelId: String): Int

    /** Dernière fois qu'une nouvelle carte a été découverte, par matière. */
    @Query(
        "SELECT f.subjectId AS subjectId, MAX(l.reviewedAt) AS lastIntroducedAt " +
            "FROM review_log l INNER JOIN flashcards f ON f.id = l.flashcardId " +
            "WHERE l.studentId = :studentId AND l.intervalBefore = 0 " +
            "GROUP BY f.subjectId"
    )
    suspend fun lastIntroductionBySubject(studentId: String): List<SubjectActivity>

    // ----- Synchronisation cloud -----

    @Upsert
    suspend fun upsertProgress(items: List<CardProgressEntity>)

    /** Révisions plus récentes que [since], de la plus ancienne à la plus récente. */
    @Query(
        "SELECT * FROM card_progress WHERE studentId = :studentId AND lastReviewedAt > :since " +
            "ORDER BY lastReviewedAt ASC LIMIT :limit"
    )
    suspend fun progressReviewedSince(studentId: String, since: Long, limit: Int): List<CardProgressEntity>

    /** Rejeu complet idempotent : aucun élément ne saute si plusieurs cartes ont le même horodatage. */
    @Query(
        "SELECT * FROM card_progress WHERE studentId = :studentId AND lastReviewedAt IS NOT NULL " +
            "ORDER BY lastReviewedAt ASC, flashcardId ASC"
    )
    suspend fun allReviewedProgress(studentId: String): List<CardProgressEntity>

    /**
     * Cartes révisées après [since], en une seule requête SANS limite : un envoi par lots avec « > » sautait
     * des cartes partageant le même horodatage. Sert l'envoi incrémental vers le cloud.
     */
    @Query(
        "SELECT * FROM card_progress WHERE studentId = :studentId AND lastReviewedAt IS NOT NULL " +
            "AND lastReviewedAt > :since ORDER BY lastReviewedAt ASC, flashcardId ASC"
    )
    suspend fun reviewedProgressAfter(studentId: String, since: Long): List<CardProgressEntity>

    @Query("SELECT * FROM card_progress WHERE studentId = :studentId AND flashcardId IN (:ids)")
    suspend fun progressByIds(studentId: String, ids: List<String>): List<CardProgressEntity>

    @Query("SELECT id FROM flashcards WHERE id IN (:ids)")
    suspend fun existingFlashcardIds(ids: List<String>): List<String>

    // ----- Historique des révisions -----

    /** Révisions enregistrées après [afterId] (identifiant local croissant), de la plus ancienne à la plus récente. */
    @Query(
        "SELECT * FROM review_log WHERE studentId = :studentId AND logId > :afterId " +
            "ORDER BY logId ASC LIMIT :limit"
    )
    suspend fun logsAfter(studentId: String, afterId: Long, limit: Int): List<ReviewLogEntity>

    /** Doublons ignorés grâce à l'index unique (élève, carte, instant). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLogs(items: List<ReviewLogEntity>)
}
