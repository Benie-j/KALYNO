package ci.kalyno.app.data

/** Ce qui vient d'arriver au bouclier de série de l'élève, à lui annoncer une fois. */
enum class ShieldEvent {
    /** Un jour manqué a été pardonné : un bouclier a été consommé. */
    USED,

    /** Un nouveau bouclier vient d'être gagné (série multiple de 7). */
    EARNED,

    /** Un bouclier a sauvé la série et la série atteinte en offre un nouveau. */
    USED_AND_EARNED;

    companion object {
        fun of(used: Boolean, earned: Boolean): ShieldEvent? = when {
            used && earned -> USED_AND_EARNED
            used -> USED
            earned -> EARNED
            else -> null
        }

        fun parse(name: String?): ShieldEvent? = entries.firstOrNull { it.name == name }
    }
}

/** Textes de l'annonce : ton familier ivoirien, motivant, jamais vulgaire, sans émoji. */
object ShieldMessages {

    fun title(event: ShieldEvent): String = when (event) {
        ShieldEvent.USED -> "Ton bouclier t'a sauvé"
        ShieldEvent.EARNED -> "Bouclier gagné"
        ShieldEvent.USED_AND_EARNED -> "Bouclier utilisé, bouclier regagné"
    }

    fun body(event: ShieldEvent, streak: Int, seed: Long): String {
        val jours = if (streak == 1) "1 jour" else "$streak jours"
        val pick = Math.floorMod(seed, 2L).toInt()
        return when (event) {
            ShieldEvent.USED -> if (pick == 0) {
                "Tu as raté un jour, mais ton bouclier a gardé ta série de $jours. On ne compte pas dessus à chaque fois, on reste sérieux !"
            } else {
                "Doucement, ça a failli casser ! Ton bouclier a sauvé ta série de $jours. Reviens demain pour la protéger."
            }
            ShieldEvent.EARNED -> if (pick == 0) {
                "$jours d'affilée, tu es en feu ! Un bouclier est à toi : il sauvera ta série si tu rates un jour."
            } else {
                "Tu tiens bon depuis $jours, c'est du sérieux. Tu gagnes un bouclier pour protéger ta série."
            }
            ShieldEvent.USED_AND_EARNED ->
                "Ton bouclier a sauvé ta série, et tes $jours de série t'en offrent un nouveau. On avance !"
        }
    }
}
