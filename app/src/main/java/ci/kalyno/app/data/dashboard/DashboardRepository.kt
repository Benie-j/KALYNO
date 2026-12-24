package ci.kalyno.app.data.dashboard

import android.content.Context
import androidx.room.withTransaction
import ci.kalyno.app.data.LearningCard
import ci.kalyno.app.data.LearningChapter
import ci.kalyno.app.data.LearningSubject
import ci.kalyno.app.data.AppPrefs
import ci.kalyno.app.data.ContentGate
import ci.kalyno.app.data.SupabaseLearningRepository
import ci.kalyno.app.data.cloud.CloudSync
import ci.kalyno.app.data.cloud.CloudSyncScheduler
import ci.kalyno.app.data.dojo.DojoStagePolicy
import ci.kalyno.app.data.dojo.SessionRetry
import ci.kalyno.app.data.lessons.LessonProgressRepository
import ci.kalyno.app.data.srs.CardProgressEntity
import ci.kalyno.app.data.srs.ExamReadiness
import ci.kalyno.app.data.srs.WeeklyReport
import ci.kalyno.app.data.srs.WeeklyReports
import ci.kalyno.app.data.srs.ExamReadinessReport
import ci.kalyno.app.data.srs.FlashcardEntity
import ci.kalyno.app.data.srs.ReviewLogEntity
import ci.kalyno.app.data.srs.ReviewRating
import ci.kalyno.app.data.srs.LearningBehavior
import ci.kalyno.app.data.srs.LoadBalancer
import ci.kalyno.app.data.srs.CardRescheduler
import ci.kalyno.app.data.srs.DailyQuota
import ci.kalyno.app.data.srs.DaySlots
import ci.kalyno.app.data.srs.RetentionTuner
import ci.kalyno.app.data.srs.SrsEngine
import ci.kalyno.app.data.srs.SubjectEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder

class DashboardRepository(context: Context) {

    private val flags = context.applicationContext.getSharedPreferences("kalyno_srs_flags", Context.MODE_PRIVATE)

    private val db = KalynoDatabase.get(context)
    private val srs = db.srsDao()
    private val dao = db.dashboardDao()
    private val remote = SupabaseLearningRepository()
    private val gate = ContentGate(context)
    private val cloud = CloudSync(context)
    private val exams = ExamSchedule(context)
    private val prefs = AppPrefs(context)
    private val lessonProgress = LessonProgressRepository.get(context)

    data class Snapshot(
        val mission: MissionUi?,
        val missionStatus: MissionStatus,
        val urgentTotal: Int,
        /** Message du prochain créneau quand des cartes attendent ; null sinon. */
        val waiting: String? = null,
        val urgentTopics: List<UrgentTopic>,
        val urgentItems: List<ReviewItem>,
        /** Jours restants avant l'examen publié par l'admin (null si aucune date). */
        val examDaysLeft: Int?,
        /** Nombre de notions (chapitres) maitrisees = masteredNotions.size (differente du nombre de cartes maitrisees). */
        val masteredCount: Int,
        /** Detail des notions maitrisees (regroupees par chapitre), pour l'ecran "Ma progression". */
        val masteredNotions: List<MasteredNotion>,
        /** Cartes maitrisees une a une (au moins MasteryCalculator.MASTERED_REPETITIONS repetitions reussies). */
        val masteredCards: List<MasteredCard> = emptyList(),
        /** Probabilite moyenne de retention (courbe de l'oubli FSRS), null si aucune carte revisee. */
        val retentionScore: Float?,
        /** Derniere lecon ouverte dans l'Explorer ("Reprendre l'aventure"), null si aucune encore. */
        val lastLesson: LastLessonUi?,
        /** Score de préparation à l'examen (null tant qu'aucune date d'examen n'est publiée). */
        val readiness: ExamReadinessReport? = null,
        /** Bilan des 7 derniers jours (jours étudiés, révisions, réussite). */
        val weekly: WeeklyReport? = null
    )

    // ----- Synchronisation en arrière-plan -----
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null
    @Volatile private var lastSyncEndedAt = 0L

    /**
     * Appelé (thread quelconque) quand une synchro lancée par un chargement a rapatrié de nouvelles données
     * (cartes ou leçons venues d'un autre téléphone) : l'écran peut se recalculer en silence.
     */
    @Volatile var onBackgroundSyncChanged: (() -> Unit)? = null

    /**
     * Lance la synchro sans l'attendre : sur une connexion lente (chaque requête peut durer jusqu'à 15 s),
     * l'Accueil s'affiche tout de suite avec la base locale. Une seule synchro à la fois, et pas de nouvelle
     * tentative dans les [SYNC_MIN_GAP_MS] qui suivent la fin de la précédente (évite de boucler hors ligne).
     */
    private fun launchBackgroundSync(studentId: String) {
        if (!SyncGate.shouldLaunch(syncJob?.isActive == true, System.currentTimeMillis(), lastSyncEndedAt, SYNC_MIN_GAP_MS)) return
        syncJob = syncScope.launch {
            try {
                val before = syncFingerprint(studentId)
                cloud.syncProgress(studentId)
                cloud.pushProfile()
                if (syncFingerprint(studentId) != before) onBackgroundSyncChanged?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Hors ligne ou erreur serveur : la progression reste locale et partira plus tard.
            } finally {
                lastSyncEndedAt = System.currentTimeMillis()
            }
        }
    }

    /** Empreinte légère de ce que la synchro peut rapatrier : nombre de cartes suivies et de leçons terminées. */
    private suspend fun syncFingerprint(studentId: String): Pair<Int, Int> =
        dao.progressedCardIds(studentId).size to db.lessonProgressDao().completedLessonIds(studentId).size

    /** Libellés des séances connus au dernier chargement (sert aussi au rafraîchissement de « Reprendre l'aventure »). */
    @Volatile private var sessionLabelsCache: Map<String, SessionLabel> = emptyMap()

    /**
     * 1) charge le contenu publié par l'admin (Supabase) et le synchronise dans Room,
     * 2) calcule les révisions urgentes avec le moteur SRS (fonctionne aussi hors ligne),
     * 3) choisit la mission du jour (nécessite le contenu en ligne).
     */
    suspend fun load(levelId: String, studentId: String): Snapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()

        // La date d'examen se charge en parallèle du contenu
        val examLookup = async { exams.refresh(levelId) }

        var content: List<LearningSubject>? = null
        var coefficients: Map<String, Float> = emptyMap()
        try {
            val result = gate.load(levelId)
            val loaded = result.subjects
            if (result.changed || syncedLevels.add(levelId)) {
                // Contenu modifié, ou premier chargement de cette session : mise à jour de la base locale
                coefficients = fetchCoefficients(levelId)
                sync(levelId, loaded, coefficients)
            } else {
                // Rien n'a changé : les coefficients déjà enregistrés restent valables
                coefficients = dao.subjectsForLevel(levelId).associate { it.id to it.coefficient }
            }
            content = loaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Hors ligne ou erreur serveur : on continue avec la base locale.
        }

        // Les exercices libres n'existent plus : on retire les copies restees dans Room sur cet appareil
        purgeLegacyFreeExercises()

        val cardIndex: Map<String, Triple<LearningSubject, LearningChapter, LearningCard>> =
            content.orEmpty().flatMap { s ->
                s.chapters.flatMap { ch -> ch.cards.map { c -> c.id to Triple(s, ch, c) } }
            }.toMap()

        // ----- Synchronisation du compte (si connecté) : en arrière-plan, l'écran n'attend jamais le réseau -----
        replanForRetentionOnce(studentId, levelId)
        launchBackgroundSync(studentId)

        // ----- Révisions urgentes (SRS) -----
        val levelSubjects = dao.subjectsForLevel(levelId)
        val levelSubjectIds = levelSubjects.map { it.id }.toSet()
        val subjectNames = levelSubjects.associate { it.id to it.name }

        // Règle stricte : le Dojo ne propose que les cartes des leçons que l'élève a marquées « terminées »
        val unlockedCardIds = lessonProgress.unlockedCardIds(studentId)

        var due = SrsEngine.prioritize(
            srs.getDueCards(studentId, now),
            now,
            srs.subjectExposure(studentId).associate { it.subjectId to it.lastStudiedAt }
        )
            .filter { it.subjectId in levelSubjectIds && it.flashcardId in unlockedCardIds }
        if (content != null) due = due.filter { it.flashcardId in cardIndex }
        // Charge du jour : le retard complet bloque les nouvelles cartes, mais on n'en affiche qu'une partie
        val backlog = due.size
        due = DailyQuota.forNow(due, now) { srs.cardsReviewedSince(studentId, it) }
        val waiting = if (backlog > due.size) {
            DaySlots.nextMessage(java.time.LocalTime.now().hour)
        } else null

        val entities: Map<String, FlashcardEntity> = due.map { it.flashcardId }
            .chunked(500)
            .flatMap { dao.flashcardsByIds(it) }
            .associateBy { it.id }

        val urgentItems = due.mapNotNull { d ->
            cardIndex[d.flashcardId]?.let { (s, ch, c) -> itemFrom(c, s.name, ch.title) }
                ?: entities[d.flashcardId]?.let { e ->
                    val storedIndices = ci.kalyno.app.data.dojo.parseIndexList(e.correctIndices)
                    ReviewItem(
                        cardId = e.id,
                        subjectName = subjectNames[d.subjectId].orEmpty(),
                        chapterTitle = e.chapitre,
                        front = e.question,
                        choices = choicesFromJson(e.choicesJson),
                        correctIndex = storedIndices.firstOrNull(),
                        answer = e.reponse,
                        explanation = e.explanation,
                        kind = e.kind,
                        correctIndices = storedIndices
                    )
                }
        }

        val topics = due
            .groupBy { (entities[it.flashcardId]?.chapitre ?: "") to it.subjectId }
            .filterKeys { it.first.isNotBlank() }
            .map { (key, list) ->
                UrgentTopic(
                    label = "${subjectNames[key.second].orEmpty()} · ${key.first}".trim(' ', '·'),
                    count = list.size
                )
            }
            .take(SrsConfig.MAX_TOPICS)

        // ----- Mission du jour -----
        val startOfToday = SrsEngine.startOfDay(now)
        val introducedToday = dao.countIntroducedSince(studentId, startOfToday, levelId)
        val allowedToday = SrsConfig.newCardQuota(backlog)
        val introduced = dao.progressedCardIds(studentId).toSet()
        val lastIntroduced = dao.lastIntroductionBySubject(studentId).associate { it.subjectId to it.lastIntroducedAt }

        val remainingQuota = (allowedToday - introducedToday).coerceAtLeast(0)
        val mission = content?.let {
            buildMission(
                subjects = it,
                coefficients = coefficients,
                introduced = introduced,
                lastIntroduced = lastIntroduced,
                unlocked = unlockedCardIds,
                now = now,
                remainingQuota = remainingQuota,
                doneToday = introducedToday,
                targetToday = maxOf(allowedToday, introducedToday)
            )
        }
        val status = when {
            content == null -> MissionStatus.EMPTY
            introducedToday > 0 && remainingQuota == 0 -> MissionStatus.DONE_TODAY
            allowedToday == 0 -> MissionStatus.BACKLOG
            mission != null && mission.items.isNotEmpty() -> MissionStatus.READY
            introducedToday > 0 -> MissionStatus.DONE_TODAY
            else -> MissionStatus.EMPTY
        }

        // ----- KPI : score de rétention (niveau fiche, moyenne globale) -----
        val masteryRows = srs.masteryRowsForLevel(studentId, levelId)
        val retentionScore = masteryRows
            .mapNotNull { row ->
                val last = row.lastReviewedAt ?: return@mapNotNull null
                val stability = row.stability.takeIf { it > 0.0 } ?: return@mapNotNull null
                // Courbe de l'oubli FSRS-6, la même que celle du moteur SRS.
                val elapsedDays = (now - last) / DAY_MS.toDouble()
                SrsEngine.retrievability(elapsedDays, stability)
            }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()

        // ----- Cartes et notions maîtrisées -----
        // Une carte est maîtrisée dès MASTERED_REPETITIONS répétitions réussies. Une "notion" = un chapitre
        // contenant au moins une carte maîtrisée : masteredCount compte les notions, la liste détaillée
        // affiche les cartes une à une (les deux chiffres sont volontairement distincts).
        val masteredRows = srs.masteredDetails(studentId, MasteryCalculator.MASTERED_REPETITIONS, levelId)
        // Séance de chaque carte : « Séance N · titre », tirée du contenu publié (ancien cache si hors ligne)
        val sessionLabels: Map<String, SessionLabel> = content
            ?.flatMap { s -> s.chapters }
            ?.flatMap { ch ->
                ch.sessions.mapIndexed { index, session ->
                    val number = index + 1
                    val title = session.title.trim()
                    val label = when {
                        title.isEmpty() -> "Séance $number"
                        title.startsWith("séance", ignoreCase = true) -> title
                        else -> "Séance $number · $title"
                    }
                    session.id to SessionLabel(number, label)
                }
            }
            ?.toMap()
            ?: sessionLabelsCache
        sessionLabelsCache = sessionLabels
        val masteredNotions = MasteryCalculator.notions(masteredRows, now, sessionLabels)
        val masteredCards = MasteryCalculator.cards(masteredRows, now)
        val masteredCount = masteredNotions.size

        // ----- Score de préparation : la probabilité de se souvenir de chaque carte le jour de l'examen -----
        val examDaysLeft = examLookup.await()
            ?.let { SrsEngine.daysUntil(now, it) }
            ?.takeIf { it >= 0 }
        val readiness = examDaysLeft?.let { left ->
            ExamReadiness.report(srs.readinessRows(studentId, levelId).map { it.toCard() }, now, left)
        }

        // ----- Bilan de la semaine : 7 jours glissants, aujourd'hui inclus, et les 7 précédents pour comparer -----
        val weekly = WeeklyReports.compute(
            srs.weeklyReviewRows(studentId, SrsEngine.startOfDay(now) - 13 * DAY_MS, levelId),
            now
        )

        Snapshot(
            mission = when (status) {
                MissionStatus.READY -> mission
                MissionStatus.DONE_TODAY -> mission ?: MissionUi(
                    subjectName = "",
                    subjectEmoji = "",
                    chapterTitle = "",
                    doneToday = introducedToday,
                    targetToday = maxOf(allowedToday, introducedToday),
                    items = emptyList()
                )
                else -> null
            },
            missionStatus = status,
            urgentTotal = urgentItems.size,
            waiting = waiting,
            urgentTopics = topics,
            urgentItems = urgentItems.take(SessionBudget.MAX_CARDS),
            examDaysLeft = examDaysLeft,
            masteredCount = masteredCount,
            masteredNotions = masteredNotions,
            masteredCards = masteredCards,
            retentionScore = retentionScore,
            lastLesson = lastLessonOf(studentId, subjectNames, introduced, sessionLabels),
            readiness = readiness,
            weekly = weekly
        )
    }

    /**
     * Leçon à reprendre, calculée en direct : la dernière ouverte par cet élève, retrouvée dans Room
     * (titre, matière, cartes) puis comparée à ses cartes déjà introduites. Null si la leçon n'existe
     * plus (dépubliée), n'est pas de sa classe, ou si l'élève n'en a encore ouvert aucune.
     * Les élèves qui avaient déjà ouvert une leçon avant cette version sont retrouvés par son titre.
     */
    private suspend fun lastLessonOf(
        studentId: String,
        subjectNames: Map<String, String>,
        introduced: Set<String>,
        sessionLabels: Map<String, SessionLabel> = emptyMap()
    ): LastLessonUi? {
        val ref = prefs.lastLessonId(studentId)?.let { dao.lessonRef(it) }
            ?: prefs.lastLessonChapterTitle?.let { title ->
                dao.lessonRefsByTitle(title).firstOrNull { it.subjectId in subjectNames }
            }
            ?: return null
        val subjectName = subjectNames[ref.subjectId] ?: return null
        val cardIds = dao.flashcardIdsOfLesson(ref.id)
        val discovered = cardIds.count { it in introduced }
        return LastLessonUi(
            lessonId = ref.id,
            subjectName = subjectName,
            chapterTitle = ref.title,
            progress = if (cardIds.isEmpty()) 0f else (discovered.toFloat() / cardIds.size).coerceIn(0f, 1f),
            discoveredCards = discovered,
            totalCards = cardIds.size,
            completed = ref.id in lessonProgress.completedIds(studentId),
            sessionTitle = prefs.lastSessionId(studentId, ref.id)?.let { sessionLabels[it]?.label }
        )
    }

    /** Dernière leçon consultée, recalculée à la demande (retour sur l'Accueil) sans relancer toute la synchronisation. */
    suspend fun currentLastLesson(levelId: String, studentId: String): LastLessonUi? = withContext(Dispatchers.IO) {
        val subjectNames = dao.subjectsForLevel(levelId).associate { it.id to it.name }
        val introduced = dao.progressedCardIds(studentId).toSet()
        lastLessonOf(studentId, subjectNames, introduced, sessionLabelsCache)
    }

    /**
     * Les exercices libres ont ete supprimes : retire de Room les matieres techniques `libre_<classe>` et leurs cartes
     * (la progression associee part avec elles). Sans effet, et quasi gratuit, une fois la purge faite.
     */
    private suspend fun purgeLegacyFreeExercises() {
        try {
            val subjectIds = dao.legacyFreeSubjectIds()
            if (subjectIds.isEmpty()) return
            for (subjectId in subjectIds) {
                dao.flashcardIdsForSubject(subjectId).chunked(500).forEach { dao.deleteFlashcardsByIds(it) }
            }
            dao.deleteSubjectsByIds(subjectIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // La purge reessaiera au prochain chargement
        }
    }

    /**
     * Une seule fois par élève : réétale les cartes déjà programmées avec l'ancien rythme, trop serré
     * (voir [CardRescheduler]). Sans carte révisée (appareil neuf, données pas encore reçues), on attend le prochain passage.
     */
    private suspend fun replanForRetentionOnce(studentId: String, levelId: String?) {
        val flag = "replan_spread_v2_$studentId"
        if (flags.getBoolean(flag, false)) return
        try {
            val now = System.currentTimeMillis()
            val cards = dao.allReviewedProgress(studentId)
            if (cards.isEmpty()) return
            val examDate = levelId?.let { exams.cached(it) }
            val params = RetentionTuner.paramsFor(
                srs.recentReviews(studentId, RetentionTuner.WINDOW),
                daysToExam = examDate?.let { SrsEngine.daysUntil(now, it) }
            )
            val moves = CardRescheduler.plan(cards, now, params, SrsEngine.examIntervalCap(now, examDate))
            if (moves.isNotEmpty()) {
                val byId = cards.associateBy { it.flashcardId }
                db.withTransaction {
                    for (move in moves) {
                        val card = byId[move.flashcardId] ?: continue
                        srs.updateProgress(card.copy(dueDate = move.dueDate, intervalDays = move.intervalDays))
                    }
                }
                cloud.requestFullPush()
            }
            flags.edit().putBoolean(flag, true).apply()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Le recalcul reessaiera au prochain chargement
        }
    }

    /**
     * Enregistre l'évaluation de l'élève et fait avancer la carte dans le moteur SRS.
     * La date d'examen de la classe ([levelId]) plafonne l'intervalle : aucune carte ne
     * sera programmée après le jour J.
     */
    suspend fun rate(
        studentId: String,
        cardId: String,
        rating: ReviewRating,
        levelId: String?,
        latencyMs: Long = 0L,
        retryToday: Boolean = false
    ) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val examDate = levelId?.let { exams.cached(it) }
            val cap = SrsEngine.examIntervalCap(now, examDate)

            // Progression et historique s'écrivent ensemble ou pas du tout
            db.withTransaction {
                val current = srs.getProgress(studentId, cardId)
                    ?: CardProgressEntity(studentId = studentId, flashcardId = cardId, dueDate = now)
                        .also { srs.initProgress(it) }

                // FSRS replanifie la carte ; la politique Dojo fait évoluer son niveau (QCM -> saisie libre)
                val sameDay = current.lastReviewedAt?.let { SrsEngine.dateOf(it) == SrsEngine.dateOf(now) } == true
                // Rétention visée : 92 % de base (95 % le dernier mois avant l'examen), relevée si l'élève oublie plus que prévu
                val params = RetentionTuner.paramsFor(
                    srs.recentReviews(studentId, RetentionTuner.WINDOW),
                    daysToExam = examDate?.let { SrsEngine.daysUntil(now, it) }
                )
                val next = SrsEngine.computeNextProgress(current, rating, now, maxIntervalDays = cap, params = params)
                    .let { it.copy(dojoStage = DojoStagePolicy.nextForReview(current.dojoStage, rating, sameDay)) }
                    // Latence, compteurs, réapprentissage ciblé des notions ratées
                    .let { LearningBehavior.afterReview(current, it, rating, latencyMs, now) }
                    .let {
                        if (retryToday) {
                            // Réponse incorrecte : la carte revient le jour même, quel que soit l'intervalle FSRS
                            it.copy(dueDate = SessionRetry.dueAfterFailure(now))
                        } else {
                            // Charge lissée : on choisit le jour le moins chargé autour de l'échéance FSRS
                            balanceLoad(it, rating, studentId, cardId, now, cap)
                        }
                    }
                srs.updateProgress(next)
                srs.logReview(
                    ReviewLogEntity(
                        studentId = studentId,
                        flashcardId = cardId,
                        rating = rating,
                        intervalBefore = current.intervalDays,
                        intervalAfter = next.intervalDays,
                        reviewedAt = now,
                        latencyMs = latencyMs.coerceAtLeast(0L),
                        retrievabilityBefore = LearningBehavior.retrievabilityNow(current, now)
                    )
                )

                // Délai affiché à l'élève dans la correction : 0 = la carte revient aujourd'hui
                if (retryToday) 0 else next.intervalDays
            }.also { CloudSyncScheduler.request(cloud, studentId) }
        }

    /**
     * Décale l'échéance d'un jour ou deux vers la date la moins chargée. Jamais pendant un oubli ou un
     * réapprentissage (la carte doit revenir vite), ni sous [LoadBalancer.MIN_INTERVAL] jours.
     */
    private suspend fun balanceLoad(
        next: CardProgressEntity,
        rating: ReviewRating,
        studentId: String,
        cardId: String,
        now: Long,
        cap: Int
    ): CardProgressEntity {
        if (rating == ReviewRating.OUBLIE || next.relearnLeft > 0 || next.intervalDays < LoadBalancer.MIN_INTERVAL) return next
        val from = SrsEngine.startOfDay(now)
        val to = SrsEngine.dueDateAt(now, LoadBalancer.horizon(next.intervalDays) + 1)
        val loads = LoadBalancer.loadsByOffset(srs.dueDatesBetween(studentId, cardId, from, to), now)
        val days = LoadBalancer.pick(next.intervalDays, cap) { loads[it] ?: 0 }
        return if (days == next.intervalDays) next else next.copy(intervalDays = days, dueDate = SrsEngine.dueDateAt(now, days))
    }

    /** Niveau Dojo d'un élève et référence admin pour chaque carte d'une session (une lecture Room groupée). */
    suspend fun dojoMeta(studentId: String, cardIds: List<String>): Map<String, DojoCardMeta> =
        withContext(Dispatchers.IO) {
            if (cardIds.isEmpty()) return@withContext emptyMap()
            val stages = cardIds.chunked(500)
                .flatMap { srs.stagesFor(studentId, it) }
                .associate { it.flashcardId to it.dojoStage }
            val questions = cardIds.chunked(500)
                .flatMap { dao.questionsWithLesson(it) }
                .associateBy { it.question.id }
            val lapses = cardIds.chunked(500)
                .flatMap { srs.lapsesFor(studentId, it) }
                .associate { it.flashcardId to it.lapses }
            cardIds.associateWith { id ->
                val q = questions[id]
                DojoCardMeta(
                    stage = stages[id] ?: 0,
                    adminReference = q?.question?.adminReference,
                    lessonTitle = q?.lessonTitle,
                    lessonId = q?.question?.lessonId,
                    lapses = lapses[id] ?: 0
                )
            }
        }

    private suspend fun sync(
        levelId: String,
        subjects: List<LearningSubject>,
        coefficients: Map<String, Float>
    ) {
        // Si la lecture des coefficients a échoué (hors ligne…), on garde ceux déjà en base locale
        // au lieu de les écraser par 1 : le moteur FSRS continue avec la dernière valeur de l'admin.
        val known = dao.subjectsForLevel(levelId).associate { it.id to it.coefficient }
        dao.upsertSubjects(
            subjects.map { SubjectEntity(it.id, it.name, levelId, coefficients[it.id] ?: known[it.id] ?: 1f) }
        )
        val cards = subjects.flatMap { s ->
            s.chapters.flatMap { ch ->
                // Séance de chaque bloc : une carte appartient à la séance de son bloc (null = sans bloc ou sans séance)
                val sessionOfCapsule = ch.capsules.associate { it.id to it.sessionId }
                ch.cards.mapNotNull { c ->
                    val answer = answerOf(c)
                    if (c.front.isBlank() || answer.isNullOrBlank()) null
                    else FlashcardEntity(
                        id = c.id,
                        subjectId = s.id,
                        chapitre = ch.title,
                        question = c.front,
                        reponse = answer,
                        kind = c.kind,
                        choicesJson = JSONArray(c.choices).toString(),
                        correctIndices = ci.kalyno.app.data.dojo
                            .mergeCorrectIndices(c.correctIndices, c.correctIndex)
                            .joinToString(","),
                        explanation = c.explanation,
                        adminReference = c.adminReference,
                        lessonId = ch.id,
                        sessionId = c.capsuleId?.let { sessionOfCapsule[it] }
                    )
                }
            }
        }
        // Un tableau sans réponses reçues (contenu relu depuis un ancien cache) garde les réponses déjà stockées :
        // sans elles il deviendrait injouable hors ligne.
        val missingRef = cards.filter { it.adminReference == null && ci.kalyno.app.data.dojo.TableCodec.looksLikeTable(it.question) }
        val keptRefs: Map<String, String?> = missingRef.map { it.id }.chunked(500)
            .flatMap { dao.flashcardsByIds(it) }
            .associate { it.id to it.adminReference }
        val merged = cards.map { c ->
            if (c.adminReference == null) c.copy(adminReference = keptRefs[c.id]) else c
        }
        merged.chunked(300).forEach { dao.upsertFlashcards(it) }
    }

    /**
     * Construit la mission du jour à partir des SEULES leçons terminées par l'élève :
     * - une carte n'est candidate que si elle est débloquée ([unlocked]) et pas encore découverte ;
     * - les matières sont classées par score = coefficient × (1 + jours depuis la dernière nouvelle carte) ;
     * - les cartes sont ensuite prises à tour de rôle dans chaque matière (entrelacement global),
     *   dans la limite du quota restant : une session alterne Français, SVT, Maths… au lieu d'enchaîner une matière.
     */
    private fun buildMission(
        subjects: List<LearningSubject>,
        coefficients: Map<String, Float>,
        introduced: Set<String>,
        lastIntroduced: Map<String, Long>,
        unlocked: Set<String>,
        now: Long,
        remainingQuota: Int,
        doneToday: Int,
        targetToday: Int
    ): MissionUi? {
        class Candidate(val subject: LearningSubject, val score: Float, val queue: ArrayDeque<ReviewItem>)

        val candidates = subjects.mapNotNull { s ->
            val items = s.chapters.flatMap { ch ->
                ch.cards
                    .mapNotNull { itemFrom(it, s.name, ch.title) }
                    .filter { it.cardId !in introduced && it.cardId in unlocked }
            }
            if (items.isEmpty()) return@mapNotNull null
            val last = lastIntroduced[s.id]
            val daysSince = if (last == null) SrsConfig.NEVER_STUDIED_DAYS
            else ((now - last) / DAY_MS).toInt().coerceAtLeast(0)
            Candidate(s, (coefficients[s.id] ?: 1f) * (1 + daysSince), ArrayDeque(items))
        }.sortedByDescending { it.score }
        if (candidates.isEmpty()) return null

        val items = ArrayList<ReviewItem>()
        val used = LinkedHashSet<String>()
        while (items.size < remainingQuota && candidates.any { it.queue.isNotEmpty() }) {
            for (c in candidates) {
                if (items.size >= remainingQuota) break
                val next = c.queue.removeFirstOrNull() ?: continue
                items += next
                used += c.subject.name
            }
        }

        val mixed = used.size > 1
        return MissionUi(
            subjectName = if (mixed) used.joinToString(" · ") else used.firstOrNull() ?: candidates.first().subject.name,
            subjectEmoji = if (mixed) "" else candidates.first().subject.emoji,
            chapterTitle = if (mixed) "Révision mixte" else items.firstOrNull()?.chapterTitle.orEmpty(),
            doneToday = doneToday,
            targetToday = targetToday,
            items = items
        )
    }

    private fun answerOf(card: LearningCard): String? =
        ci.kalyno.app.data.dojo.cardAnswerText(
            card.kind,
            card.front,
            card.choices,
            ci.kalyno.app.data.dojo.mergeCorrectIndices(card.correctIndices, card.correctIndex),
            card.back,
            card.adminReference
        )

    private fun choicesFromJson(json: String?): List<String> = try {
        if (json.isNullOrBlank()) {
            emptyList()
        } else {
            JSONArray(json).let { array -> List(array.length()) { array.optString(it) } }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun itemFrom(card: LearningCard, subject: String, chapter: String): ReviewItem? {
        val answer = answerOf(card)
        if (card.front.isBlank() || answer.isNullOrBlank()) return null
        return ReviewItem(
            cardId = card.id,
            subjectName = subject,
            chapterTitle = chapter,
            front = card.front,
            choices = card.choices,
            correctIndex = card.correctIndex,
            answer = answer,
            explanation = card.explanation,
            kind = card.kind,
            correctIndices = ci.kalyno.app.data.dojo.mergeCorrectIndices(card.correctIndices, card.correctIndex)
        )
    }

    /** Coefficient officiel de chaque matière (colonne `coefficient` de `subjects`, 1 si absente). */
    private fun fetchCoefficients(levelId: String): Map<String, Float> = try {
        val rows = JSONArray(
            SupabaseHttp.get(
                "subjects?select=id,coefficient&level_id=eq.${URLEncoder.encode(levelId, "UTF-8")}"
            )
        )
        buildMap {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val value = row.optDouble("coefficient", 1.0)
                put(row.getString("id"), if (value.isNaN() || value <= 0.0) 1f else value.toFloat())
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyMap()
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val SYNC_MIN_GAP_MS = 60_000L
    }
}

/** Classes déjà synchronisées vers Room depuis le lancement de l'appli (évite de refaire ce travail à chaque chargement). */
private val syncedLevels: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
