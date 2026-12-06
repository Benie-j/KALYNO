package ci.kalyno.app.data.dashboard

/** Décide si l'Accueil peut lancer une synchro d'arrière-plan : une seule à la fois, et un délai minimum après la fin de la précédente. */
object SyncGate {
    fun shouldLaunch(running: Boolean, now: Long, lastEndedAt: Long, minGapMs: Long): Boolean =
        !running && now - lastEndedAt >= minGapMs
}
