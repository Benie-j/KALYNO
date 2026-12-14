package ci.kalyno.app.data.dojo

/**
 * Cartes qui résistent : revoir la même question encore et encore ne suffit pas, c'est la notion qu'il faut
 * relire dans la leçon. Après [STRUGGLE_LAPSES] oublis, l'élève est renvoyé vers le passage concerné.
 * Pur Kotlin : testable sur JVM.
 */
object StruggleHelp {

    /** Nombre d'oublis à partir duquel une carte est considérée comme résistante. */
    const val STRUGGLE_LAPSES = 3

    /**
     * Faut-il proposer de relire la leçon ? Oui si la carte a déjà été oubliée [STRUGGLE_LAPSES] fois, ou si
     * elle vient d'être ratée alors qu'elle l'avait déjà été une fois de moins (cet échec compte aussi).
     * [lapsesBefore] est le nombre d'oublis connus avant la réponse en cours.
     */
    fun shouldOffer(lapsesBefore: Int, wrongNow: Boolean): Boolean =
        lapsesBefore >= STRUGGLE_LAPSES || (wrongNow && lapsesBefore >= STRUGGLE_LAPSES - 1)
}
