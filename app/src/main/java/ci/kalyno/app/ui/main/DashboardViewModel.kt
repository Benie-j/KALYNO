package ci.kalyno.app.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ci.kalyno.app.data.StreakStore
import ci.kalyno.app.data.widget.KalynoWidget
import ci.kalyno.app.data.cloud.StreakRecorder
import ci.kalyno.app.data.badges.BadgesRepository
import ci.kalyno.app.data.dashboard.DashboardRepository
import ci.kalyno.app.data.dashboard.DashboardUiState
import ci.kalyno.app.data.dashboard.ReviewItem
import ci.kalyno.app.data.dashboard.SessionBudget
import ci.kalyno.app.data.dashboard.ReviewSession
import ci.kalyno.app.data.dashboard.StudentId
import ci.kalyno.app.data.srs.ReviewRating
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import ci.kalyno.app.data.srs.DaySlots
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ci.kalyno.app.data.dashboard.DailyQuote
import ci.kalyno.app.data.dashboard.DailyQuotes
import ci.kalyno.app.data.dashboard.FavoriteQuote
import ci.kalyno.app.data.dashboard.KalynoDatabase
import ci.kalyno.app.data.dashboard.QuoteFavoriteEntity
import ci.kalyno.app.data.dashboard.favoriteKey
import ci.kalyno.app.data.dashboard.ExamSchedule
import ci.kalyno.app.data.dashboard.HomeMessages
import ci.kalyno.app.data.srs.SrsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = DashboardRepository(app)
    private val streakStore = StreakStore(app)
    private val badges = BadgesRepository(app)
    private val studentId = StudentId.get(app)
    private val exams = ExamSchedule(app)
    private val quotes = DailyQuotes(app)
    private val homeMessages = HomeMessages(app)
    private val favoritesDao = KalynoDatabase.get(app).quoteFavoriteDao()

    private val _state = MutableStateFlow(
        DashboardUiState(
            sessionMinutes = ci.kalyno.app.data.AppPrefs(app).sessionMinutes,
            streak = streakStore.current(),
            streakDoneToday = streakStore.doneToday(),
            streakShields = streakStore.shields(),
            shieldEvent = streakStore.peekShieldEvent()
        )
    )
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    init {
        // Quand la synchro d'arrière-plan rapatrie des données, l'Accueil se recalcule en silence (sans écran de chargement).
        repository.onBackgroundSyncChanged = {
            viewModelScope.launch { loadedLevel?.let { refresh(it, silent = true) } }
        }
        // Les favoris viennent de Room : la liste se met à jour toute seule (cœur, bottom sheet).
        viewModelScope.launch {
            favoritesDao.observeAll().collect { rows ->
                _state.update { s ->
                    s.copy(favoriteQuotes = rows.map { FavoriteQuote(it.quoteKey, DailyQuote(it.content, it.author)) })
                }
            }
        }
    }

    private var loadedLevel: String? = null
    private var loadJob: Job? = null

    // Les évaluations sont écrites dans l'ordre, avant tout rafraîchissement
    private val writeLock = Mutex()

    fun load(levelId: String, nickname: String) {
        _state.update { it.copy(nickname = nickname) }
        if (loadedLevel == levelId) return
        loadedLevel = levelId
        // Séance interrompue par la fermeture de l'application : on la rouvre
        ci.kalyno.app.data.dashboard.SessionStore.load(getApplication<Application>(), levelId)
            ?.let { saved -> _state.update { it.copy(session = saved) } }
        // Affichage immédiat avec ce que le téléphone connaît déjà (marche hors connexion)
        val cachedQuote = quotes.cached(levelId)
        _state.update {
            it.copy(
                examDaysLeft = cachedExamDays(levelId),
                examLabel = exams.label(levelId),
                dailyQuote = cachedQuote,
                heroMessage = homeMessages.today(levelId),
                shuffledQuote = null,
                quoteWeek = quotes.week(levelId)
            )
        }
        refresh(levelId)
        refreshQuote(levelId)
        refreshHomeMessage(levelId)
        watchSlots()
    }

    private var slotJob: Job? = null

    /** Recharge les cartes quand un nouveau créneau (ou un nouveau jour) commence, application ouverte. */
    private fun watchSlots() {
        if (slotJob != null) return
        slotJob = viewModelScope.launch {
            fun slot() = java.time.LocalDateTime.now().let { it.toLocalDate() to DaySlots.currentStart(it.hour) }
            var last = slot()
            while (true) {
                delay(60_000)
                val current = slot()
                if (current != last) {
                    last = current
                    loadedLevel?.let { refresh(it, silent = true) }
                }
            }
        }
    }

    /** L'élève a vu l'annonce de bouclier : on la retire pour ne plus la remontrer. */
    fun consumeShieldEvent() {
        streakStore.consumeShieldEvent()
        _state.update { it.copy(shieldEvent = null) }
    }

    fun retry() {
        loadedLevel?.let {
            refresh(it)
            refreshQuote(it)
            refreshHomeMessage(it)
        }
    }

    /** Recharge en silence ; renvoie la tâche pour que le balayage sache quand s'arrêter. */
    fun reload(): Job? {
        val level = loadedLevel ?: return null
        if (loadJob?.isActive == true) return loadJob // un chargement est déjà en cours : on le laisse finir
        refresh(level, silent = true)
        refreshQuote(level)
        refreshHomeMessage(level)
        return loadJob
    }

    override fun onCleared() {
        repository.onBackgroundSyncChanged = null
        super.onCleared()
    }

    private fun cachedExamDays(levelId: String): Int? =
        exams.cached(levelId)
            ?.let { SrsEngine.daysUntil(System.currentTimeMillis(), it) }
            ?.takeIf { it >= 0 }

    private fun refreshQuote(levelId: String) {
        viewModelScope.launch {
            val (quote, week) = withContext(Dispatchers.IO) { quotes.refresh(levelId) to quotes.week(levelId) }
            _state.update { it.copy(dailyQuote = quote, quoteWeek = week, quoteReady = true) }
        }
    }

    private fun refreshHomeMessage(levelId: String) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) { homeMessages.refresh(levelId) }
            _state.update { it.copy(heroMessage = message) }
        }
    }

    private fun refresh(levelId: String, silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _state.update {
                    it.copy(
                        loading = true,
                        error = null,
                        streak = streakStore.current(),
                        streakDoneToday = streakStore.doneToday(),
                        streakShields = streakStore.shields(),
                        shieldEvent = streakStore.peekShieldEvent()
                    )
                }
            }
            // 1) Cache du téléphone : affichage sans attendre le réseau
            if (!silent && withContext(Dispatchers.IO) { repository.hasCache(levelId) }) {
                runCatching { repository.load(levelId, studentId, network = false) }
                    .onFailure { if (it is CancellationException) throw it }
                    .onSuccess { local ->
                        _state.update {
                            it.copy(
                                loading = false,
                                mission = local.mission,
                                missionStatus = local.missionStatus,
                                urgentTotal = local.urgentTotal,
                                waiting = local.waiting,
                                urgentTopics = local.urgentTopics,
                                urgentItems = local.urgentItems,
                                examDaysLeft = local.examDaysLeft,
                                examLabel = exams.label(levelId),
                                masteredCount = local.masteredCount,
                                masteredNotions = local.masteredNotions,
                                masteredCards = local.masteredCards,
                                retentionScore = local.retentionScore,
                                lastLesson = local.lastLesson,
                                readiness = local.readiness,
                                weekly = local.weekly
                            )
                        }
                    }
            }
            // 2) Réseau : nouveautés
            try {
                val snapshot = repository.load(levelId, studentId)
                KalynoWidget.saveUrgent(getApplication<Application>(), snapshot.urgentTotal)
                val goals = runCatching { badges.streakGoalStates(studentId, streakStore.current()) }
                    .getOrDefault(emptyList())
                _state.update {
                    it.copy(
                        streakGoals = goals,
                        loading = false,
                        error = null,
                        streak = streakStore.current(),
                        streakDoneToday = streakStore.doneToday(),
                        streakShields = streakStore.shields(),
                        shieldEvent = streakStore.peekShieldEvent(),
                        mission = snapshot.mission,
                        missionStatus = snapshot.missionStatus,
                        urgentTotal = snapshot.urgentTotal,
                        waiting = snapshot.waiting,
                        urgentTopics = snapshot.urgentTopics,
                        urgentItems = snapshot.urgentItems,
                        examDaysLeft = snapshot.examDaysLeft,
                        examLabel = exams.label(levelId),
                        masteredCount = snapshot.masteredCount,
                        masteredNotions = snapshot.masteredNotions,
                        masteredCards = snapshot.masteredCards,
                        retentionScore = snapshot.retentionScore,
                        lastLesson = snapshot.lastLesson,
                        readiness = snapshot.readiness,
                        weekly = snapshot.weekly
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (silent) return@launch
                _state.update {
                    it.copy(
                        loading = false,
                        error = e.message?.takeIf { m -> m.isNotBlank() }
                            ?: "Impossible de charger ton tableau de bord."
                    )
                }
            }
        }
    }

    /** Recalcule « Reprendre l'aventure » à chaque retour sur l'Accueil : la dernière leçon a pu changer dans l'Explorer. */
    fun refreshLastLesson() {
        val level = loadedLevel ?: return
        viewModelScope.launch {
            val lesson = try {
                repository.currentLastLesson(level, studentId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            _state.update { it.copy(lastLesson = lesson ?: it.lastLesson) }
        }
    }

    /** Pioche une autre citation que celle affichée, parmi celles gardées sur le téléphone. */
    fun shuffleQuote() {
        val level = loadedLevel ?: return
        val current = _state.value.shuffledQuote ?: _state.value.dailyQuote
        val pool = quotes.all(level).filter { it != current }
        if (pool.isEmpty()) return
        _state.update { it.copy(shuffledQuote = pool.random()) }
    }

    /** Épingle ou retire une citation des favoris (écriture Room hors du thread principal). */
    fun toggleFavorite(quote: DailyQuote) {
        val key = quote.favoriteKey()
        val alreadyFavorite = _state.value.favoriteQuotes.any { it.key == key }
        viewModelScope.launch(Dispatchers.IO) {
            if (alreadyFavorite) {
                favoritesDao.delete(key)
            } else {
                favoritesDao.upsert(QuoteFavoriteEntity(key, quote.text, quote.author, System.currentTimeMillis()))
            }
        }
    }

    /** Change la durée des sessions (5, 10 ou 20 minutes) : elle est gardée sur le téléphone. */
    fun setSessionMinutes(minutes: Int) {
        val value = SessionBudget.normalize(minutes)
        ci.kalyno.app.data.AppPrefs(getApplication<Application>()).sessionMinutes = value
        _state.update { it.copy(sessionMinutes = value) }
    }

    private fun saveSession() {
        val level = loadedLevel ?: return
        val session = _state.value.session ?: return
        ci.kalyno.app.data.dashboard.SessionStore.save(getApplication<Application>(), level, session)
    }

    fun startMission() {
        val mission = _state.value.mission ?: return
        if (mission.items.isEmpty()) return
        val cards = SessionBudget.cardsFor(_state.value.sessionMinutes)
        _state.update {
            it.copy(
                session = ReviewSession(
                    id = UUID.randomUUID().toString(),
                    title = "${mission.subjectEmoji} ${mission.chapterTitle}".trim(),
                    items = mission.items.take(cards)
                )
            )
        }
        saveSession()
    }

    /** Lance une session sur une sélection de cartes (ex. un chapitre choisi dans Explorer). */
    fun startCustomSession(title: String?, items: List<ReviewItem>) {
        if (items.isEmpty()) return
        _state.update {
            it.copy(session = ReviewSession(id = UUID.randomUUID().toString(), title = title, items = items))
        }
        saveSession()
    }

    fun startUrgentReview() {
        val items = _state.value.urgentItems.take(SessionBudget.cardsFor(_state.value.sessionMinutes))
        if (items.isEmpty()) return
        _state.update {
            it.copy(session = ReviewSession(id = UUID.randomUUID().toString(), title = null, items = items))
        }
        saveSession()
    }

    fun rate(cardId: String, rating: ReviewRating) {
        viewModelScope.launch {
            writeLock.withLock {
                try {
                    repository.rate(studentId, cardId, rating, loadedLevel)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // une évaluation perdue ne doit pas bloquer la session
                }
            }
        }
    }

    /** Ferme la session ; [completed] = vrai si l'élève est allé jusqu'au bout (met à jour la série). */
    fun closeSession(completed: Boolean) {
        ci.kalyno.app.data.dashboard.SessionStore.clear(getApplication<Application>())
        viewModelScope.launch {
            writeLock.withLock { }
            // Enregistrement local immédiat, puis synchronisation cloud (en attente si hors ligne)
            if (completed) StreakRecorder.complete(getApplication<Application>(), studentId)
            _state.update { it.copy(session = null) }
            loadedLevel?.let { refresh(it) }
            runCatching { badges.refresh(studentId) } // recalcule en silence ; la modale vit dans BadgesViewModel (écran Profil)
            // Relit les objectifs de série : un objectif tout juste atteint apparaît avec sa date
            val goals = runCatching { badges.streakGoalStates(studentId, streakStore.current()) }
                .getOrDefault(emptyList())
            _state.update { it.copy(streakGoals = goals) }
        }
    }
}
