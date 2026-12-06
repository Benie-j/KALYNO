package ci.kalyno.app.data.cloud

import ci.kalyno.app.data.dojo.DojoStagePolicy
import ci.kalyno.app.data.srs.CardProgressEntity
import org.json.JSONObject

/**
 * Conversion carte locale <-> ligne Supabase (student_card_progress) et règles de fusion, en Kotlin pur :
 * testable sur la JVM, sans Android ni réseau.
 */
object CardSyncMapper {

    /** Ligne cloud d'une carte. [extended] = colonnes FSRS étendues (comportement, latence, niveau Dojo). */
    fun toJson(p: CardProgressEntity, userId: String, extended: Boolean): JSONObject {
        val o = JSONObject()
            .put("user_id", userId)
            .put("flashcard_id", p.flashcardId)
            .put("ease_factor", p.easeFactor.toDouble())
            .put("interval_days", p.intervalDays)
            .put("repetitions", p.repetitions)
            .put("due_date", p.dueDate)
            .put("last_reviewed_at", p.lastReviewedAt ?: 0L)
            .put("stability", p.stability)
            .put("difficulty", p.difficulty)
            .put("lapses", p.lapses)
        if (extended) {
            o.put("success_count", p.successCount)
                .put("fail_count", p.failCount)
                .put("relearn_left", p.relearnLeft)
                .put("avg_latency_ms", p.avgLatencyMs)
                .put("dojo_stage", p.dojoStage)
        }
        return o
    }

    /** Carte locale reconstruite depuis une ligne cloud ; les colonnes absentes (ancien serveur) prennent leur valeur neutre. */
    fun fromJson(r: JSONObject, studentId: String): CardProgressEntity = CardProgressEntity(
        studentId = studentId,
        flashcardId = r.getString("flashcard_id"),
        easeFactor = r.getDouble("ease_factor").toFloat(),
        intervalDays = r.getInt("interval_days"),
        repetitions = r.getInt("repetitions"),
        dojoStage = r.optInt("dojo_stage", -1).takeIf { it >= 0 }
            ?: DojoStagePolicy.fromRepetitions(r.getInt("repetitions")),
        dueDate = r.getLong("due_date"),
        lastReviewedAt = r.getLong("last_reviewed_at"),
        stability = r.optDouble("stability", 0.0),
        difficulty = r.optDouble("difficulty", 0.0),
        lapses = r.optInt("lapses", 0),
        successCount = r.optInt("success_count", 0),
        failCount = r.optInt("fail_count", 0),
        relearnLeft = r.optInt("relearn_left", 0),
        avgLatencyMs = r.optLong("avg_latency_ms", 0L)
    )

    /** Fusion à la réception : la version cloud ne remplace la carte locale que si elle est strictement plus récente. */
    fun shouldTakeRemote(local: CardProgressEntity?, remoteReviewedAt: Long): Boolean =
        local == null || (local.lastReviewedAt ?: 0L) < remoteReviewedAt

    /** Nouveau repère d'envoi : la dernière révision envoyée, jamais en arrière. */
    fun nextPushMark(sent: List<CardProgressEntity>, previous: Long): Long =
        maxOf(previous, sent.maxOfOrNull { it.lastReviewedAt ?: 0L } ?: previous)
}
