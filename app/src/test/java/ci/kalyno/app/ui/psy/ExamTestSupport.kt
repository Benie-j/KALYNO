package ci.kalyno.app.ui.psy

/** Stockage en mémoire pour les tests ; `disk` survit à une « fermeture » de l'application. */
internal class MemoryStorage(val disk: MutableMap<String, String> = HashMap()) : ExamStorage {
    override fun read(key: String): String? = disk[key]
    override fun write(key: String, value: String): Boolean { disk[key] = value; return true }
}

internal class FakeNow(var ms: Long = 1_000_000L)

internal const val MIN = 60_000L

/** Définition minimale : `count` affirmations, q1 et q2 opposées. La durée vient de l'argument, comme de la base. */
internal fun testDefinition(count: Int = 3, durationMs: Long = 90 * MIN, id: String = "t1", pass: Int = 90) = ExamDefinition(
    testId = id, title = "Test", instructions = "", durationMs = durationMs, passPercent = pass,
    statements = (1..count).map { ExamStatement("q$it", "Affirmation $it.") },
    relations = listOf(Relation(RelationType.NEGATION, "q1", "q2"))
)

internal fun examSession(storage: ExamStorage, now: FakeNow, definition: ExamDefinition = testDefinition()) =
    ExamSession(storage, definition) { now.ms }
