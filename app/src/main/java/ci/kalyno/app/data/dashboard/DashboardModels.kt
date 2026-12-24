package ci.kalyno.app.data.dashboard

data class ReviewItem(
    val cardId: String,
    val subjectName: String,
    val chapterTitle: String,
    val front: String,
    val choices: List<String>,
    val correctIndex: Int?,
    val answer: String,
    val explanation: String?,
    /** Indice optionnel affiché dans un bloc orange (null tant que le back-end n'en fournit pas). */
    val hint: String? = null,
    /** Type d'exercice publié par l'admin (SINGLE_CHOICE, MULTIPLE_CHOICE, FREE_TEXT) ; null = déduit des données. */
    val kind: String? = null,
    /** Indices des bonnes réponses (plusieurs possibles) ; vide = on utilise [correctIndex]. */
    val correctIndices: List<Int> = emptyList()
)

enum class MissionStatus {
    /** Des cartes à découvrir aujourd'hui. */
    READY,

    /** Quota du jour atteint. */
    DONE_TODAY,

    /** Trop de révisions en retard : on rattrape d'abord. */
    BACKLOG,

    /** Rien à proposer (aucun contenu publié ou tout est déjà découvert). */
    EMPTY
}

/** Mission du jour choisie par l'algorithme. [items] est vide quand le quota du jour est atteint. */
data class MissionUi(
    val subjectName: String,
    val subjectEmoji: String,
    val chapterTitle: String,
    val doneToday: Int,
    val targetToday: Int,
    val items: List<ReviewItem>
) {
    val progress: Float
        get() = if (targetToday <= 0) 0f else (doneToday.toFloat() / targetToday).coerceIn(0f, 1f)

    /** Nombre de cartes de CET exercice (jamais le nombre de blocs de la leçon). */
    val questionCount: Int get() = items.size

    /**
     * Durée estimée de RÉSOLUTION de l'exercice (≈35 s/carte), pas la durée de lecture
     * de la leçon dont ces cartes sont issues. Null si l'exercice est vide.
     */
    val estimatedMinutes: Int?
        get() = items.size.takeIf { it > 0 }
            ?.let { kotlin.math.ceil(it * SECONDS_PER_CARD / 60.0).toInt().coerceAtLeast(1) }

    private companion object {
        const val SECONDS_PER_CARD = 35.0
    }
}

data class UrgentTopic(val label: String, val count: Int)

/**
 * Palier de maîtrise d'une notion, calculé par le moteur SRS à partir du nombre de
 * répétitions réussies d'affilée. Purement dérivé des données : jamais saisi à la main.
 */
enum class MasteryTier {
    /** Notion tout juste validée par le moteur (seuil de maîtrise franchi). */
    SOLIDE,

    /** Notion revue avec succès à plusieurs reprises : la mémorisation se consolide. */
    AVANCEE,

    /** Notion ancrée durablement : haut niveau de répétitions réussies. */
    EXPERTE
}

/**
 * Une notion (regroupée par chapitre) que le moteur a jugée maîtrisée par l'élève.
 * [masteredCards] est le nombre de cartes de ce chapitre validées par le moteur ;
 * [score] est la probabilité de rétention moyenne (courbe de l'oubli FSRS), 0..1.
 */
data class MasteredNotion(
    val key: String,
    val label: String,
    val domain: String,
    val masteredCards: Int,
    val tier: MasteryTier,
    val score: Float?,
    /** Séances où des cartes de cette leçon sont maîtrisées (vide si la leçon n'a pas de séances). */
    val sessions: List<MasteredNotionSession> = emptyList()
)

/** Une séance d'une notion maîtrisée : [label] null = cartes de la leçon sans séance connue. */
data class MasteredNotionSession(val label: String?, val order: Int, val masteredCards: Int)

/** Libellé et rang d'une séance (« Séance 2 · Les fractions »), tiré du contenu publié. */
data class SessionLabel(val order: Int, val label: String)

/**
 * Une carte individuelle jugée maîtrisée par le moteur (au moins MasteryCalculator.MASTERED_REPETITIONS
 * répétitions réussies). À ne pas confondre avec [MasteredNotion], qui regroupe les cartes par chapitre.
 * [score] est la probabilité de rétention (0..1), null si la carte n'a pas de stabilité connue.
 */
data class MasteredCard(
    val cardId: String,
    val question: String,
    val subjectName: String,
    val chapterTitle: String,
    val repetitions: Int,
    val tier: MasteryTier,
    val score: Float?
)

/** Ce que le Dojo doit savoir d'une carte pour choisir son interface : niveau de l'élève et référence admin. */
data class DojoCardMeta(
    val stage: Int,
    val adminReference: String?,
    /** Leçon parente de la carte (relation Room), pour l'historique de progression. */
    val lessonTitle: String? = null,
    /** Leçon parente (pour « Revoir le passage »), null si inconnue. */
    val lessonId: String? = null,
    /** Nombre d'oublis de l'élève sur cette carte avant la séance. */
    val lapses: Int = 0
)

data class ReviewSession(
    val id: String,
    val title: String?,
    val items: List<ReviewItem>
)

data class DashboardUiState(
    val loading: Boolean = true,
    val error: String? = null,
    /** Durée de session choisie par l'élève (5, 10 ou 20 minutes). */
    val sessionMinutes: Int = SessionBudget.DEFAULT_MINUTES,
    val nickname: String = "",
    val streak: Int = 0,
    /** Vrai si l'élève a déjà terminé une session aujourd'hui (la série du jour est validée). */
    val streakDoneToday: Boolean = false,
    /** Boucliers de série en réserve (un jour manqué pardonné chacun). */
    val streakShields: Int = 0,
    /** Annonce de bouclier à montrer une fois sur l'Accueil (gagné ou utilisé), puis retirée. */
    val shieldEvent: ci.kalyno.app.data.ShieldEvent? = null,
    val mission: MissionUi? = null,
    val missionStatus: MissionStatus = MissionStatus.EMPTY,
    val urgentTotal: Int = 0,
    /** Message du prochain créneau de révision quand des cartes attendent. */
    val waiting: String? = null,
    val urgentTopics: List<UrgentTopic> = emptyList(),
    val urgentItems: List<ReviewItem> = emptyList(),
    /** Jours avant l'examen publié par l'admin ; null tant qu'aucune date n'est publiée. */
    val examDaysLeft: Int? = null,
    val session: ReviewSession? = null,
    /** Message du coach publié par l'admin (table `home_messages`), message du jour. Null = rien à afficher. */
    val heroMessage: String? = null,
    /** Nombre de notions (chapitres) maitrisees = masteredNotions.size. Null = pas encore calcule. */
    val masteredCount: Int? = null,
    /** Détail des notions maîtrisées, regroupées par chapitre, piloté par le moteur SRS. */
    val masteredNotions: List<MasteredNotion> = emptyList(),
    /** Cartes maîtrisées une à une (liste détaillée de « Ma progression »). */
    val masteredCards: List<MasteredCard> = emptyList(),
    /** Score global de retention (0..1), derive de l'ease factor moyen des cartes. */
    val retentionScore: Float? = null,
    val subjectProgress: List<SubjectProgress> = emptyList(),
    /** Derniere lecon consultee dans l'Explorer, pour "Reprendre l'aventure". */
    val lastLesson: LastLessonUi? = null,
    /** Intitulé de l'examen publié par l'admin (compte à rebours de l'Accueil). */
    val examLabel: String? = null,
    /** Score de préparation à l'examen (probabilité de se souvenir le jour J) ; null sans date d'examen. */
    val readiness: ci.kalyno.app.data.srs.ExamReadinessReport? = null,
    /** Bilan des 7 derniers jours ; null avant le premier chargement. */
    val weekly: ci.kalyno.app.data.srs.WeeklyReport? = null,
    /** Citation du jour publiée par l'admin ; null tant qu'aucune n'est disponible. */
    val dailyQuote: DailyQuote? = null,
    /** Faux tant que la citation n'a pas fini de se charger (affiche un squelette). */
    val quoteReady: Boolean = false,
    /** Citation piochée par l'élève (shuffle) ; remplace celle du jour tant que l'écran reste ouvert. */
    val shuffledQuote: DailyQuote? = null,
    /** Les 7 derniers jours de citations (aujourd'hui en premier), pour la bottom sheet. */
    val quoteWeek: List<QuoteDay> = emptyList(),
    /** Citations épinglées par l'élève (Room), de la plus récente à la plus ancienne. */
    val favoriteQuotes: List<FavoriteQuote> = emptyList(),
    /** Objectifs de série (badges 1/7/30 jours) avec leur état : atteints, prochain, à venir. */
    val streakGoals: List<ci.kalyno.app.data.badges.StreakGoalState> = emptyList()
) {
    /** Cartes à réviser maintenant (rappels FSRS), pour le badge de l'onglet Dojo. */
    val dojoDueCards: Int get() = urgentTotal

    /** Nouvelles cartes à découvrir aujourd'hui dans la mission ; 0 si la mission n'est pas prête. */
    val dojoNewCards: Int
        get() = if (missionStatus == MissionStatus.READY) mission?.items?.size ?: 0 else 0

    /** Cartes révisées aujourd'hui (dernier jour du bilan des 7 jours) ; 0 tant que rien n'est chargé. */
    val reviewedToday: Int get() = weekly?.dayReviews?.lastOrNull() ?: 0

    /** Total de cartes disponibles dans le Dojo : révisions dues + nouvelles cartes. */
    val dojoCardsAvailable: Int get() = dojoDueCards + dojoNewCards
}

/**
 * Dernière leçon ouverte par l'élève, calculée en direct à partir de Room (jamais mémorisée figée) :
 * [discoveredCards] sur [totalCards] cartes déjà introduites, [completed] = validée avec « Terminer ».
 */
data class LastLessonUi(
    val lessonId: String,
    val subjectName: String,
    val chapterTitle: String,
    val progress: Float,
    val discoveredCards: Int = 0,
    val totalCards: Int = 0,
    val completed: Boolean = false,
    /** Dernière séance réellement ouverte dans cette leçon (libellé), null si aucune. */
    val sessionTitle: String? = null
)
