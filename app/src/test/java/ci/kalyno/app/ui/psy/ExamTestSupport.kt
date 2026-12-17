package ci.kalyno.app.ui.psy

/** Stockage en mémoire pour les tests. `fail` simule une écriture qui échoue ; `disk` survit à une « fermeture ». */
internal class MemoryStorage(val disk: MutableMap<String, String> = HashMap()) : ExamStorage {
    override fun read(key: String): String? = disk[key]
    override fun write(key: String, value: String): Boolean { disk[key] = value; return true }
}

internal class FakeNow(var ms: Long = 1_000_000L) { operator fun invoke() = ms }

internal const val MIN = 60_000L
