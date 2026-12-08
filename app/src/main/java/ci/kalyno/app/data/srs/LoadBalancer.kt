package ci.kalyno.app.data.srs

import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Répartition de la charge de révision.
 *
 * Les cartes apprises le même jour reviennent toutes ensemble aux mêmes dates : des pics de révisions
 * puis des creux. Un pic décourage, et un élève qui décroche laisse un retard qui dégrade la rétention.
 * Plutôt qu'un flou aléatoire, on choisit, dans une petite fenêtre autour de l'intervalle FSRS, le jour
 * déjà le moins chargé. La fenêtre reste étroite pour ne pas altérer la rétention visée.
 *
 * Pur Kotlin : aucune dépendance Android, testable sur JVM.
 */
object LoadBalancer {

    /** En dessous, l'intervalle est laissé tel quel (réapprentissage et jours très courts). */
    const val MIN_INTERVAL = 3

    /** Demi-largeur de la fenêtre de choix, en jours. */
    fun halfWindow(interval: Int): Int = when {
        interval >= 60 -> 4
        interval >= 30 -> 3
        interval >= 14 -> 2
        interval >= MIN_INTERVAL -> 1
        else -> 0
    }

    /** Dernier jour (décalage depuis aujourd'hui) à connaître pour décider d'un intervalle. */
    fun horizon(interval: Int): Int = interval + halfWindow(interval)

    /**
     * Intervalle retenu autour de [interval], sans dépasser [cap] (plafond d'examen).
     * [loadOf] donne le nombre de cartes déjà dues au décalage donné (en jours depuis aujourd'hui).
     * À charge égale : le jour le plus proche de la cible, puis le plus tôt (meilleure rétention).
     */
    fun pick(interval: Int, cap: Int, loadOf: (Int) -> Int): Int {
        val half = halfWindow(interval)
        if (half == 0) return interval
        val candidates = (interval - half..interval + half).filter { it in 1..cap }
        if (candidates.isEmpty()) return interval
        return candidates.minWithOrNull(
            compareBy<Int>({ loadOf(it) }, { abs(it - interval) }, { it })
        ) ?: interval
    }

    /** Nombre de cartes dues par décalage de jours depuis aujourd'hui, à partir des dates d'échéance. */
    fun loadsByOffset(dueDates: List<Long>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Map<Int, Int> {
        val today = SrsEngine.dateOf(now, zone)
        return dueDates
            .groupingBy { ChronoUnit.DAYS.between(today, SrsEngine.dateOf(it, zone)).toInt() }
            .eachCount()
    }
}
