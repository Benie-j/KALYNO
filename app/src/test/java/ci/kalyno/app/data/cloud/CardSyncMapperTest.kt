package ci.kalyno.app.data.cloud

import ci.kalyno.app.data.dojo.DojoStagePolicy
import ci.kalyno.app.data.srs.CardProgressEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Protège la progression de l'élève : ce qui part au cloud doit revenir identique, et une vieille version ne doit jamais écraser une récente. */
class CardSyncMapperTest {

    private fun card(reviewedAt: Long? = 1_700_000_000_000L) = CardProgressEntity(
        studentId = "eleve",
        flashcardId = "carte-1",
        easeFactor = 1.75f,
        intervalDays = 12,
        repetitions = 4,
        dueDate = 1_700_900_000_000L,
        lastReviewedAt = reviewedAt,
        stability = 18.5,
        difficulty = 6.25,
        lapses = 2,
        dojoStage = 3,
        successCount = 9,
        failCount = 3,
        relearnLeft = 1,
        avgLatencyMs = 4200L
    )

    @Test fun allerRetourComplet() {
        val original = card()
        val back = CardSyncMapper.fromJson(CardSyncMapper.toJson(original, "user", extended = true), "eleve")
        assertEquals(original, back)
    }

    @Test fun formatReduitGardeLaPlanificationEtMetLesChampsEtendusAZero() {
        val json = CardSyncMapper.toJson(card(), "user", extended = false)
        assertFalse(json.has("success_count"))
        assertFalse(json.has("dojo_stage"))
        val back = CardSyncMapper.fromJson(json, "eleve")
        assertEquals(12, back.intervalDays)
        assertEquals(18.5, back.stability, 0.0)
        assertEquals(0, back.successCount)
        assertEquals(0L, back.avgLatencyMs)
    }

    @Test fun niveauDojoAbsentEstDeduitDesRepetitions() {
        val json = CardSyncMapper.toJson(card(), "user", extended = false)
        val back = CardSyncMapper.fromJson(json, "eleve")
        assertEquals(DojoStagePolicy.fromRepetitions(4), back.dojoStage)
    }

    @Test fun carteJamaisRevisee_partAvecZero() {
        val json = CardSyncMapper.toJson(card(reviewedAt = null), "user", extended = true)
        assertEquals(0L, json.getLong("last_reviewed_at"))
    }

    @Test fun ligneCloudAvecIdentifiantUtilisateur() {
        val json: JSONObject = CardSyncMapper.toJson(card(), "user-123", extended = true)
        assertEquals("user-123", json.getString("user_id"))
        assertEquals("carte-1", json.getString("flashcard_id"))
    }

    // ----- Fusion à la réception -----

    @Test fun sansCarteLocale_onPrendLeCloud() {
        assertTrue(CardSyncMapper.shouldTakeRemote(null, 100L))
    }

    @Test fun cloudPlusRecent_remplaceLeLocal() {
        assertTrue(CardSyncMapper.shouldTakeRemote(card(reviewedAt = 100L), 200L))
    }

    @Test fun cloudPlusAncien_neRemplaceJamaisLeLocal() {
        assertFalse(CardSyncMapper.shouldTakeRemote(card(reviewedAt = 300L), 200L))
    }

    @Test fun egalite_leLocalGagne() {
        assertFalse(CardSyncMapper.shouldTakeRemote(card(reviewedAt = 200L), 200L))
    }

    @Test fun localJamaisRevise_leCloudRecentGagne() {
        assertTrue(CardSyncMapper.shouldTakeRemote(card(reviewedAt = null), 5L))
    }

    // ----- Repère d'envoi incrémental -----

    @Test fun repereAvanceJusquALaDerniereRevisionEnvoyee() {
        val sent = listOf(card(reviewedAt = 100L), card(reviewedAt = 300L), card(reviewedAt = 200L))
        assertEquals(300L, CardSyncMapper.nextPushMark(sent, previous = 50L))
    }

    @Test fun repereNeReculeJamais() {
        assertEquals(500L, CardSyncMapper.nextPushMark(listOf(card(reviewedAt = 100L)), previous = 500L))
        assertEquals(500L, CardSyncMapper.nextPushMark(emptyList(), previous = 500L))
    }
}
