package ci.kalyno.app.data.srs

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Résultat brut d'une jointure carte + progression + coefficient matière.
 * Utilisé pour calculer le score d'urgence côté Kotlin (pas en SQL),
 * car la formule mélange plusieurs règles métier qui évoluent souvent.
 */
data class CardWithContext(
    val flashcardId: String,
    val subjectId: String,
    val coefficient: Float,
    val dueDate: Long,
    val easeFactor: Float,
    val intervalDays: Int,
    val repetitions: Int,
    val stability: Double = 0.0,
    val lastReviewedAt: Long? = null,
    val lapses: Int = 0,
    val relearnLeft: Int = 0
)

@Dao
interface SrsDao {

    @Upsert
    suspend fun upsertSubjects(subjects: List<SubjectEntity>)

    @Upsert
    suspend fun upsertFlashcards(cards: List<FlashcardEntity>)

    /**
     * Crée une ligne de progression par défaut pour une nouvelle carte
     * synchronisée, si elle n'existe pas déjà pour cet élève.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun initProgress(progress: CardProgressEntity)

    @Update
    suspend fun updateProgress(progress: CardProgressEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun logReview(log: ReviewLogEntity)

    /** Nombre de cartes différentes révisées depuis [sinceMs] : sert à la charge du jour ([DailyQuota]). */
    @Query("SELECT COUNT(DISTINCT flashcardId) FROM review_log WHERE studentId = :studentId AND reviewedAt >= :sinceMs")
    suspend fun cardsReviewedSince(studentId: String, sinceMs: Long): Int

    /** Dernières révisions de l'élève (les plus récentes d'abord) : sert à régler la rétention visée ([RetentionTuner]). */
    @Query("SELECT * FROM review_log WHERE studentId = :studentId ORDER BY reviewedAt DESC LIMIT :limit")
    suspend fun recentReviews(studentId: String, limit: Int): List<ReviewLogEntity>

    /**
     * Toutes les cartes d'un élève avec leur contexte (coefficient, échéance),
     * toutes matières confondues. Le tri final par score se fait en Kotlin.
     */
    @Query(
        """
        SELECT 
            f.id AS flashcardId,
            f.subjectId AS subjectId,
            s.coefficient AS coefficient,
            p.dueDate AS dueDate,
            p.easeFactor AS easeFactor,
            p.intervalDays AS intervalDays,
            p.lapses AS lapses,
            p.relearnLeft AS relearnLeft,
            p.repetitions AS repetitions,
            p.stability AS stability,
            p.lastReviewedAt AS lastReviewedAt
        FROM card_progress p
        INNER JOIN flashcards f ON f.id = p.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE p.studentId = :studentId
        """
    )
    fun observeAllProgress(studentId: String): Flow<List<CardWithContext>>

    /**
     * Raccourci SQL : uniquement les cartes déjà en retard (dueDate dépassée).
     * Utile pour l'alerte "Zone de Sauvetage" sans recharger toute la base.
     */
    @Query(
        """
        SELECT 
            f.id AS flashcardId,
            f.subjectId AS subjectId,
            s.coefficient AS coefficient,
            p.dueDate AS dueDate,
            p.easeFactor AS easeFactor,
            p.intervalDays AS intervalDays,
            p.lapses AS lapses,
            p.relearnLeft AS relearnLeft,
            p.repetitions AS repetitions,
            p.stability AS stability,
            p.lastReviewedAt AS lastReviewedAt
        FROM card_progress p
        INNER JOIN flashcards f ON f.id = p.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE p.studentId = :studentId AND p.dueDate <= :nowMillis
        """
    )
    suspend fun getDueCards(studentId: String, nowMillis: Long): List<CardWithContext>

    /** Toutes les cartes du programme de l'élève avec leur mémoire FSRS : sert au score de préparation à l'examen. */
    @Query(
        """
        SELECT
            f.subjectId AS subjectId,
            s.name AS subjectName,
            s.coefficient AS coefficient,
            f.chapitre AS chapter,
            p.stability AS stability,
            p.lastReviewedAt AS lastReviewedAt,
            p.repetitions AS repetitions,
            p.intervalDays AS intervalDays
        FROM card_progress p
        INNER JOIN flashcards f ON f.id = p.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE p.studentId = :studentId AND s.filiere = :levelId
        """
    )
    suspend fun readinessRows(studentId: String, levelId: String): List<ReadinessRow>

    /** Révisions depuis [sinceMs] avec la matière de la carte : bilan de la semaine. */
    @Query(
        """
        SELECT l.reviewedAt AS reviewedAt, l.rating AS rating, s.name AS subjectName
        FROM review_log l
        INNER JOIN flashcards f ON f.id = l.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE l.studentId = :studentId AND l.reviewedAt >= :sinceMs AND s.filiere = :levelId
        """
    )
    suspend fun weeklyReviewRows(studentId: String, sinceMs: Long, levelId: String): List<WeeklyReviewRow>

    /** Niveau Dojo de plusieurs cartes d'un coup (cartes jamais révisées : absentes du résultat = niveau 0). */
    @Query("SELECT flashcardId, dojoStage FROM card_progress WHERE studentId = :studentId AND flashcardId IN (:ids)")
    suspend fun stagesFor(studentId: String, ids: List<String>): List<CardStageRow>

    /** Nombre d'oublis de plusieurs cartes d'un coup : repère les cartes qui résistent. */
    @Query("SELECT flashcardId, lapses FROM card_progress WHERE studentId = :studentId AND flashcardId IN (:ids)")
    suspend fun lapsesFor(studentId: String, ids: List<String>): List<CardLapsesRow>

    /** Échéances des autres cartes sur une plage : sert à répartir la charge de révision. */
    @Query(
        "SELECT dueDate FROM card_progress WHERE studentId = :studentId AND flashcardId != :excludeCardId " +
            "AND dueDate >= :fromMs AND dueDate < :toMs"
    )
    suspend fun dueDatesBetween(studentId: String, excludeCardId: String, fromMs: Long, toMs: Long): List<Long>

    @Query("SELECT * FROM card_progress WHERE studentId = :studentId AND flashcardId = :flashcardId")
    suspend fun getProgress(studentId: String, flashcardId: String): CardProgressEntity?

    /** Interleaving : dernier passage et volume de révisions par matière (depuis l'historique). */
    @Query(
        """
        SELECT f.subjectId AS subjectId, MAX(l.reviewedAt) AS lastStudiedAt, COUNT(*) AS reviewCount
        FROM review_log l
        INNER JOIN flashcards f ON f.id = l.flashcardId
        WHERE l.studentId = :studentId
        GROUP BY f.subjectId
        """
    )
    suspend fun subjectExposure(studentId: String): List<SubjectExposureRow>

    /** Cartes deja revisees au moins une fois, pour calculer maitrise et retention. */
    @Query(
        "SELECT repetitions, stability, lastReviewedAt FROM card_progress " +
            "WHERE studentId = :studentId AND repetitions > 0"
    )
    suspend fun masteryRows(studentId: String): List<MasteryRow>

    /** Chaque carte de la classe avec sa matière : avancement par matière. */
    @Query(
        "SELECT f.id AS cardId, s.name AS subjectName FROM flashcards f " +
            "INNER JOIN subjects s ON s.id = f.subjectId WHERE s.filiere = :levelId"
    )
    suspend fun subjectCardRows(levelId: String): List<SubjectCardRow>

    /** Toutes les cartes étudiées, oubliées comprises : sert à la rétention. */
    @Query(
        "SELECT repetitions, stability, lastReviewedAt FROM card_progress " +
            "WHERE studentId = :studentId AND lastReviewedAt IS NOT NULL"
    )
    suspend fun studiedRows(studentId: String): List<MasteryRow>

    /** Comme [masteryRows], mais limité aux cartes de la classe [levelId] : rien d'une autre classe ne s'y mélange. */
    @Query(
        """
        SELECT p.repetitions AS repetitions, p.stability AS stability, p.lastReviewedAt AS lastReviewedAt
        FROM card_progress p
        INNER JOIN flashcards f ON f.id = p.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE p.studentId = :studentId AND p.lastReviewedAt IS NOT NULL AND s.filiere = :levelId
        """
    )
    suspend fun masteryRowsForLevel(studentId: String, levelId: String): List<MasteryRow>

    /** Historique brut (carte, note, date), trié par carte puis par date : sert à isoler le TOUT premier passage de chaque carte. */
    @Query(
        "SELECT flashcardId, rating, reviewedAt FROM review_log " +
            "WHERE studentId = :studentId ORDER BY flashcardId ASC, reviewedAt ASC"
    )
    suspend fun reviewHistory(studentId: String): List<ReviewLogRow>

    /** Chaque carte publiée avec sa matière : sert à mesurer la progression par discipline ("Major du Canton"). */
    @Query("SELECT id, subjectId FROM flashcards")
    suspend fun allFlashcardSubjects(): List<FlashcardSubjectRow>

    /**
     * Détail des cartes jugées maîtrisées par le moteur (repetitions >= seuil), avec leur
     * contexte pédagogique (matière, chapitre). Sert l'écran "Ma progression" : le moteur
     * décide seul de ce qui est maîtrisé, l'UI ne fait qu'afficher.
     */
    @Query(
        """
        SELECT 
            f.id AS flashcardId,
            f.subjectId AS subjectId,
            s.name AS subjectName,
            f.chapitre AS chapitre,
            f.question AS question,
            f.sessionId AS sessionId,
            p.repetitions AS repetitions,
            p.stability AS stability,
            p.lastReviewedAt AS lastReviewedAt
        FROM card_progress p
        INNER JOIN flashcards f ON f.id = p.flashcardId
        INNER JOIN subjects s ON s.id = f.subjectId
        WHERE p.studentId = :studentId AND p.repetitions >= :minRepetitions AND s.filiere = :levelId
        ORDER BY p.lastReviewedAt DESC
        """
    )
    suspend fun masteredDetails(studentId: String, minRepetitions: Int, levelId: String): List<MasteredCardRow>
}

data class CardLapsesRow(val flashcardId: String, val lapses: Int)
data class CardStageRow(val flashcardId: String, val dojoStage: Int)
data class ReviewLogRow(val flashcardId: String, val rating: ReviewRating, val reviewedAt: Long)
data class FlashcardSubjectRow(val id: String, val subjectId: String)

/** Une carte jugée maîtrisée par le moteur, avec son contexte pédagogique complet. */
data class MasteredCardRow(
    val flashcardId: String,
    val subjectId: String,
    val subjectName: String,
    val chapitre: String,
    val question: String,
    val repetitions: Int,
    val stability: Double,
    val lastReviewedAt: Long?,
    /** Séance de la carte (null = carte sans séance). */
    val sessionId: String? = null
)

/** Carte du programme pour le calcul du score de préparation à l'examen. */
data class ReadinessRow(
    val subjectId: String,
    val subjectName: String,
    val coefficient: Float,
    val chapter: String,
    val stability: Double,
    val lastReviewedAt: Long?,
    val repetitions: Int,
    val intervalDays: Int
) {
    fun toCard() = ReadinessCard(subjectId, subjectName, coefficient, chapter, stability, lastReviewedAt, repetitions, intervalDays)
}

/** Ligne minimale pour le calcul de la grille KPI (notions maitrisees, retention). */
data class MasteryRow(
    val repetitions: Int,
    val stability: Double,
    val lastReviewedAt: Long?
)

data class SubjectCardRow(val cardId: String, val subjectName: String)

/** Exposition de l'élève à une matière : sert à espacer les disciplines dans le Dojo. */
data class SubjectExposureRow(val subjectId: String, val lastStudiedAt: Long, val reviewCount: Int)
