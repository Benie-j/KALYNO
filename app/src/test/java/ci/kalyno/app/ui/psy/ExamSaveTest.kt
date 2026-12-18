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
