package ci.kalyno.app.ui.dojo

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ci.kalyno.app.data.dashboard.DashboardRepository
import ci.kalyno.app.data.dashboard.DojoCardMeta
import ci.kalyno.app.data.dashboard.ReviewItem
import ci.kalyno.app.data.dashboard.ReviewSession
import ci.kalyno.app.data.dashboard.StudentId
import ci.kalyno.app.data.ai.AiExerciseContext
import ci.kalyno.app.data.ai.KalynoRepository
import ci.kalyno.app.data.net.ConnectivityMonitor
import ci.kalyno.app.data.ai.KalynoVerdictMapper
import ci.kalyno.app.data.ai.GradeResult
import ci.kalyno.app.data.Levels
import ci.kalyno.app.ui.ai.FreeTextGrader
import ci.kalyno.app.ui.ai.GradingState
import ci.kalyno.app.data.dojo.AnswerContext
import ci.kalyno.app.data.dojo.AnswerGrader
import ci.kalyno.app.data.dojo.CalculatorPolicy
import ci.kalyno.app.data.dojo.DojoStagePolicy
import ci.kalyno.app.data.dojo.ExerciseKind
import ci.kalyno.app.data.dojo.Interleaver
import ci.kalyno.app.data.dojo.SessionRetry
import ci.kalyno.app.data.dojo.SessionSkip
import ci.kalyno.app.data.dojo.TableAnswers
import ci.kalyno.app.data.dojo.TableAttempt
import ci.kalyno.app.data.dojo.TableCodec
import ci.kalyno.app.data.dojo.TableExercise
import ci.kalyno.app.data.dojo.TableGrade
import ci.kalyno.app.data.dojo.TableGrader
import ci.kalyno.app.data.dojo.TableCell
import ci.kalyno.app.data.dojo.mergeCorrectIndices
import ci.kalyno.app.data.lessons.LessonProgressRepository
import ci.kalyno.app.data.dojo.Verdict
import ci.kalyno.app.data.srs.ReviewRating
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ci.kalyno.app.data.dashboard.KalynoDatabase
import ci.kalyno.app.data.progress.DojoAttemptEntity

/** Un exercice prêt à jouer : tout vient de l'admin (Room / Supabase), rien n'est écrit en dur. */
data class DojoExercise(
    val item: ReviewItem,
    /** Interface réellement affichée : QCM tant que la carte est jeune, FREE_TEXT une fois le seuil atteint. */
    val kind: ExerciseKind,
    val correctIndices: Set<Int>,
    val acceptedAnswers: List<String>,
    val calculatorSuggested: Boolean,
    /** Niveau de répétition espacée de l'élève sur cette carte. */
    val stage: Int = 0,
    /** Réponse de référence de l'admin : affichée comme bonne réponse et conservée dans l'historique. */
    val reference: String = item.answer,
    /** Vrai si la carte était un QCM et vient de basculer en saisie libre grâce à son niveau. */
    val promotedToFreeInput: Boolean = false,
    /** Leçon parente de la question (relation Room flashcards.lessonId -> catalog_lessons.id), pour l'historique. */
    val lessonTitle: String? = null,
    /** Leçon parente (pour « Revoir le passage ») et oublis passés de l'élève sur cette carte. */
    val lessonId: String? = null,
    val lapses: Int = 0,
    /** Tableau à compléter : cellules telles que l'élève les voit (aucune réponse) ; null pour les autres types. */
    val table: TableExercise? = null,
    /** Tableau à compléter : réponses attendues, utilisées seulement par la correction locale (jamais affichées avant la validation). */
    val tableAnswers: TableAnswers? = null
) {
    /** Règle d'affichage : saisie libre (champ texte) ou QCM (cartes de choix). */
    val requiresFreeInput: Boolean get() = kind == ExerciseKind.FREE_TEXT

    /** Énoncé à afficher : pour un tableau, l'énoncé seul (le JSON de la carte n'est jamais montré). */
    val displayQuestion: String get() = table?.statement ?: item.front

    val promptLength: Int
        get() = if (table != null) table.textLength
        else item.front.length + if (requiresFreeInput) 0 else item.choices.sumOf { it.length }
}

data class DojoResult(
    val correct: Boolean,
    val partial: Boolean,
    val rating: ReviewRating,
    val message: String,
    /** Renseigné quand le moteur FSRS a planifié la prochaine révision. */
    val nextReviewDays: Int? = null,
    /** Correction sémantique Kalyno (saisie libre) ; null pour un QCM ou une correction locale. */
    val ai: GradeResult? = null,
    /** Tableau à compléter : résultat cellule par cellule et score ; null pour les autres types. */
    val table: TableGrade? = null,
    /** Saisie libre corrigée localement faute de connexion (comparaison aux mots-clés du cours). */
    val offline: Boolean = false
)

data class DojoUiState(
    val title: String? = null,
    val total: Int = 0,
    val index: Int = 0,
    val exercise: DojoExercise? = null,
    val selected: Set<Int> = emptySet(),
    val typed: String = "",
    /** Tableau à compléter : saisie de chaque cellule à compléter, par clé de cellule (« r2c3 » -> « Variable »). */
    val tableTyped: Map<String, String> = emptyMap(),
    val hintShown: Boolean = false,
    val calculatorUsed: Boolean = false,
    /** null tant que l'élève n'a pas validé : la correction reste cachée. */
    val result: DojoResult? = null,
    val correctCount: Int = 0,
    val finished: Boolean = false,
    /** Vrai si la session s'est vidée faute de leçon terminée : aucun bravo, aucune série créditée. */
    val lockedOut: Boolean = false,
    /** Correction IA en cours ou en échec : la réponse saisie reste conservée. */
    val grading: GradingState = GradingState(),
    /** Vrai si la question affichée peut être repoussée à plus tard ([SessionSkip]). */
    val canSkip: Boolean = false
) {
    val canSubmit: Boolean
        get() = !grading.busy && when (exercise?.kind) {
            null -> false
            ExerciseKind.FREE_TEXT -> typed.isNotBlank()
            ExerciseKind.TABLE -> tableTyped.values.any { it.isNotBlank() }
            else -> selected.isNotEmpty()
        }
}

class DojoViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = DashboardRepository(app)
    private val studentId = StudentId.get(app)
    private val lessonProgress = LessonProgressRepository.get(app)
    private val attempts = KalynoDatabase.get(app).attemptDao()

    /** Calculatrice conservée pendant toute la session (survit aux rotations d'écran). */
    val calculator = CalculatorModel()

    private val writeLock = Mutex()
    private var lastWrite: Job? = null
    private var sessionId: String? = null
    private var levelId: String? = null
    private var exercises: List<DojoExercise> = emptyList()
    /** Nombre de retours déjà faits par carte dans cette séance (voir [SessionRetry.MAX_RETRIES]). */
    private val retries = mutableMapOf<String, Int>()
    /** Nombre de fois où chaque carte a été passée dans cette séance. */
    private val skips = mutableMapOf<String, Int>()
    private var shownAt = 0L

    private var lastLatencyMs = 0L

    private val _state = MutableStateFlow(DojoUiState())
    val state: StateFlow<DojoUiState> = _state.asStateFlow()

    /** Correction sémantique commune au Dojo et au Challenge. */
    private val grader = FreeTextGrader(KalynoRepository.get(app), viewModelScope)

    init {
        viewModelScope.launch { grader.state.collect { g -> _state.update { it.copy(grading = g) } } }
    }

    /**
     * Prépare la session. Deux règles s'appliquent ici, quelle que soit la provenance des cartes
     * (mission, révision urgente, chapitre choisi dans Explorer) :
     *  1. seules les cartes dont la leçon est terminée ([LessonProgressRepository.unlockedCardIds]) sont jouées ;
     *  2. elles sont entrelacées globalement, toutes matières confondues ([Interleaver]), avec une graine
     *     propre à la session : l'ordre change à chaque nouvelle session.
     */
    fun start(session: ReviewSession, levelId: String?) {
        if (sessionId == session.id) return
        sessionId = session.id
        this.levelId = levelId
        retries.clear()
        skips.clear()
        _state.value = DojoUiState(title = session.title, total = session.items.size)
        if (session.items.isEmpty()) {
            _state.update { it.copy(finished = true) }
            return
        }
        viewModelScope.launch {
            // Règle stricte : en cas d'échec de lecture, on ne débloque rien plutôt que de contourner la règle
            val unlocked = try {
                lessonProgress.unlockedCardIds(studentId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptySet()
            }
            val allowed = session.items.filter { it.cardId in unlocked }
            val mixed = Interleaver.mix(allowed, seed = session.id.hashCode().toLong())
            if (mixed.isEmpty()) {
                _state.update { it.copy(total = 0, finished = true, lockedOut = true) }
                return@launch
            }
            _state.update { it.copy(total = mixed.size) }

            // Niveau de chaque carte pour CET élève : une seule lecture Room pour toute la session
            val meta = try {
                repository.dojoMeta(studentId, mixed.map { it.cardId })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyMap() // sans niveau, tout reste en QCM : la session n'est jamais bloquée
            }
            // Un tableau dont le contenu ou les réponses sont illisibles est écarté : il ne devient jamais une saisie libre
            exercises = mixed.mapNotNull { buildExercise(it, meta[it.cardId]) }
            if (exercises.isEmpty()) {
                _state.update { it.copy(total = 0, finished = true) }
                return@launch
            }
            _state.update { it.copy(total = exercises.size) }
            show(0)
        }
    }

    /**
     * Choisit l'interface de la carte. Un QCM bascule en saisie libre quand son niveau atteint le seuil
     * ([DojoStagePolicy.requiresFreeInput]) ; une carte « saisie libre » de l'admin l'est dès le départ.
     * Seule une carte à réponse courte (mots-clés) bascule : une phrase ne se corrige pas par mots-clés, et un QCM à
     * réponses multiples reste un QCM.
     */
    private fun buildExercise(item: ReviewItem, meta: DojoCardMeta?): DojoExercise? {
        val indices = mergeCorrectIndices(item.correctIndices, item.correctIndex)
            .filter { it in item.choices.indices }
        val declared = ExerciseKind.resolve(item.kind, item.choices, indices)
        val stage = meta?.stage ?: 0
        val adminReference = meta?.adminReference?.takeIf { it.isNotBlank() }

        if (declared == ExerciseKind.TABLE) {
            val table = TableCodec.parseFront(item.front) ?: return null
            val answers = TableCodec.parseAnswers(adminReference) ?: return null
            if (!TableCodec.isPlayable(table, answers)) return null
            val fixedTexts = table.rows.flatten().mapNotNull { (it as? TableCell.Fixed)?.text }
            return DojoExercise(
                item = item,
                kind = ExerciseKind.TABLE,
                correctIndices = emptySet(),
                acceptedAnswers = emptyList(),
                calculatorSuggested = CalculatorPolicy.suggested(listOf(table.statement) + fixedTexts),
                stage = stage,
                reference = item.answer,
                lessonTitle = meta?.lessonTitle,
                lessonId = meta?.lessonId,
                lapses = meta?.lapses ?: 0,
                table = table,
                tableAnswers = answers
            )
        }

        val canPromote = when (declared) {
            ExerciseKind.SINGLE_CHOICE -> isKeywordAnswer(item.answer)
            ExerciseKind.MULTIPLE_CHOICE -> false
            ExerciseKind.FREE_TEXT -> false
            ExerciseKind.TABLE -> false
        }
        val promoted = canPromote && DojoStagePolicy.requiresFreeInput(stage)
        val kind = if (promoted) ExerciseKind.FREE_TEXT else declared

        val reference = adminReference ?: item.answer
        return DojoExercise(
            item = item,
            kind = kind,
            correctIndices = indices.toSet(),
            acceptedAnswers = AnswerGrader.acceptedAnswers(item.answer),
            calculatorSuggested = CalculatorPolicy.suggested(listOf(item.front) + item.choices),
            stage = stage,
            reference = reference,
            promotedToFreeInput = promoted,
            lessonTitle = meta?.lessonTitle,
            lessonId = meta?.lessonId,
            lapses = meta?.lapses ?: 0
        )
    }

    /** Réponse « mots-clés » : chaque variante acceptée est courte (un mot, un nombre, une expression). */
    private fun isKeywordAnswer(raw: String): Boolean {
        val variants = AnswerGrader.acceptedAnswers(raw)
        return variants.isNotEmpty() && variants.all { it.split(Regex("\\s+")).size <= MAX_KEYWORD_WORDS }
    }

    private fun show(index: Int) {
        grader.reset()
        shownAt = SystemClock.elapsedRealtime()
        _state.update {
            it.copy(
                index = index,
                exercise = exercises[index],
                selected = emptySet(),
                typed = "",
                tableTyped = emptyMap(),
                hintShown = false,
                calculatorUsed = false,
                result = null,
                canSkip = SessionSkip.canSkip(index, exercises.size, skips[exercises[index].item.cardId] ?: 0)
            )
        }
    }

    /** « Passer » : aucune note, aucune écriture ; la question revient plus loin dans la séance. */
    fun skip() {
        val s = _state.value
        val exercise = s.exercise ?: return
        if (s.result != null || s.grading.busy || !s.canSkip) return
        skips[exercise.item.cardId] = (skips[exercise.item.cardId] ?: 0) + 1
        exercises = SessionSkip.postpone(exercises, s.index)
        show(s.index)
    }

    fun toggleChoice(index: Int) {
        val s = _state.value
        val exercise = s.exercise ?: return
        if (s.result != null) return
        val next = when (exercise.kind) {
            ExerciseKind.MULTIPLE_CHOICE -> if (index in s.selected) s.selected - index else s.selected + index
            else -> setOf(index)
        }
        _state.update { it.copy(selected = next) }
    }

    fun onTyped(value: String) {
        val s = _state.value
        if (s.result != null || s.grading.busy) return // pendant la correction, la réponse envoyée reste figée
        _state.update { it.copy(typed = value.take(MAX_INPUT)) }
    }

    /**
     * Saisie dans une cellule à compléter. Seules les clés du tableau courant sont acceptées : une cellule fixe
     * n'est jamais modifiable, et chaque saisie est rangée sous sa propre clé (jamais dans celle d'une autre cellule).
     */
    fun onTableCell(key: String, value: String) {
        val s = _state.value
        val table = s.exercise?.table ?: return
        if (s.result != null || key !in table.blankKeys) return
        _state.update { it.copy(tableTyped = it.tableTyped + (key to value.take(MAX_CELL_INPUT))) }
    }

    fun showHint() {
        if (_state.value.result != null) return
        _state.update { it.copy(hintShown = true) }
    }

    fun markCalculatorUsed() {
        val s = _state.value
        if (s.result != null || s.calculatorUsed) return
        _state.update { it.copy(calculatorUsed = true) }
    }

    /**
     * Valide la réponse : QCM -> comparaison des indices ; saisie libre -> comparaison aux mots-clés de l'admin.
     * Note FSRS automatique, puis écriture dans Room.
     */
    fun submit() {
        val s = _state.value
        val exercise = s.exercise ?: return
        if (s.result != null || !s.canSubmit) return

        val context = AnswerContext(
            elapsedMs = SystemClock.elapsedRealtime() - shownAt,
            questionLength = exercise.promptLength,
            hintUsed = s.hintShown,
            calculatorUsed = s.calculatorUsed
        )

        lastLatencyMs = context.elapsedMs

        // Tableau à compléter : correction locale, déterministe, cellule par cellule (jamais le correcteur sémantique ni l'IA)
        if (exercise.kind == ExerciseKind.TABLE) {
            val table = exercise.table ?: return
            val answers = exercise.tableAnswers ?: return
            val grade = TableGrader.grade(table, answers, s.tableTyped)
            finish(exercise, TableGrader.verdict(grade, context), tableGrade = grade)
            return
        }

        // Saisie libre avec compte : Kalyno est l'évaluateur. Sans compte, le correcteur local sert de secours.
        val online = ConnectivityMonitor.isOnline(getApplication<Application>())
        if (exercise.requiresFreeInput && grader.available && online) {
            val answer = s.typed.trim()
            grader.grade(helpContext(exercise, answer, locked = false), answer) { graded ->
                val now = _state.value
                // Un seul verdict par exercice : une double soumission ne peut pas être enregistrée deux fois
                if (now.result == null && now.exercise?.item?.cardId == exercise.item.cardId) {
                    finish(exercise, KalynoVerdictMapper.toVerdict(graded, context), graded)
                }
            }
            return
        }

        val verdict = if (exercise.requiresFreeInput) {
            AnswerGrader.gradeText(s.typed.replace(Regex("\\s*\\n\\s*"), " "), exercise.acceptedAnswers, context)
        } else {
            AnswerGrader.gradeChoice(s.selected, exercise.correctIndices, context)
        }
        // Hors-ligne : la saisie libre ne peut pas être corrigée par l'IA, on compare aux mots-clés du cours
        finish(exercise, verdict, offline = exercise.requiresFreeInput && grader.available && !online)
    }

    /** Contexte pédagogique envoyé à Kalyno (correction et aide) : seulement ce qui est utile à la question. */
    fun helpContext(exercise: DojoExercise, studentAnswer: String, locked: Boolean): AiExerciseContext {
        val item = exercise.item
        return AiExerciseContext(
            question = item.front,
            reference = exercise.reference,
            accepted = exercise.acceptedAnswers,
            choices = if (exercise.requiresFreeInput) emptyList() else item.choices,
            explanation = item.explanation,
            hint = item.hint,
            subject = item.subjectName.takeIf { it.isNotBlank() },
            level = levelId?.let { Levels.label(it) },
            lesson = exercise.lessonTitle ?: item.chapterTitle.takeIf { it.isNotBlank() },
            studentAnswer = studentAnswer.takeIf { it.isNotBlank() },
            locked = locked
        )
    }

    private fun finish(
        exercise: DojoExercise,
        verdict: Verdict,
        ai: GradeResult? = null,
        tableGrade: TableGrade? = null,
        offline: Boolean = false
    ) {
        val answered = _state.value // ce que l'élève a saisi ou coché, avant que l'état ne change
        // Oubli : la carte revient quelques cartes plus loin pour se rappeler la correction qu'on vient de voir
        val retry = SessionRetry.shouldRetry(verdict.correct, retries[exercise.item.cardId] ?: 0)
        if (retry) {
            retries[exercise.item.cardId] = (retries[exercise.item.cardId] ?: 0) + 1
            exercises = exercises.toMutableList().also {
                it.add(SessionRetry.insertionIndex(answered.index, it.size), exercise)
            }
        }
        val message = if (verdict.correct) DojoMessages.congrats() else DojoMessages.encourage()
        _state.update {
            it.copy(
                result = DojoResult(
                    correct = verdict.correct,
                    partial = verdict.partial,
                    rating = verdict.rating,
                    message = message,
                    ai = ai,
                    table = tableGrade,
                    offline = offline
                ),
                total = exercises.size,
                correctCount = it.correctCount + if (verdict.correct) 1 else 0
            )
        }
        persist(exercise.item.cardId, verdict.rating, attemptFor(exercise, answered, verdict, tableGrade), retryToday = !verdict.correct)
    }

    /** Copie ce que l'élève a vu et répondu (question, réponse saisie, réponse attendue, leçon, discipline) pour l'historique. */
    private fun attemptFor(exercise: DojoExercise, answered: DojoUiState, verdict: Verdict, tableGrade: TableGrade? = null): DojoAttemptEntity {
        val item = exercise.item
        val table = exercise.table
        val answers = exercise.tableAnswers
        if (exercise.kind == ExerciseKind.TABLE && table != null && answers != null && tableGrade != null) {
            // Tableau : l'énoncé lisible (jamais le JSON de la carte), la saisie cellule par cellule et les réponses attendues
            return DojoAttemptEntity(
                studentId = studentId,
                flashcardId = item.cardId,
                attemptedAt = System.currentTimeMillis(),
                isSuccess = verdict.correct,
                attemptNumber = 1, // recalculé par AttemptDao.record selon les échecs précédents
                rating = verdict.rating,
                kind = ExerciseKind.TABLE.name,
                question = table.statement.ifBlank { "Tableau à compléter" },
                studentAnswer = TableAttempt.encode(answered.tableTyped, tableGrade),
                referenceAnswer = TableAttempt.expectedText(table, answers).ifBlank { item.answer },
                lessonTitle = exercise.lessonTitle ?: item.chapterTitle,
                subjectName = item.subjectName
            )
        }
        val free = exercise.kind == ExerciseKind.FREE_TEXT
        val given = if (free) {
            answered.typed.trim()
        } else {
            answered.selected.sorted().mapNotNull { item.choices.getOrNull(it) }.joinToString(" ; ")
        }
        val expected = if (free) {
            exercise.reference.split('|').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")
        } else {
            exercise.correctIndices.sorted().mapNotNull { item.choices.getOrNull(it) }.joinToString(" ; ")
        }
        return DojoAttemptEntity(
            studentId = studentId,
            flashcardId = item.cardId,
            attemptedAt = System.currentTimeMillis(),
            isSuccess = verdict.correct,
            attemptNumber = 1, // recalculé par AttemptDao.record selon les échecs précédents
            rating = verdict.rating,
            kind = exercise.kind.name,
            question = item.front,
            studentAnswer = given.ifBlank { null },
            referenceAnswer = expected.ifBlank { item.answer },
            lessonTitle = exercise.lessonTitle ?: item.chapterTitle,
            subjectName = item.subjectName
        )
    }

    /** SrsEngine (FSRS) recalcule stabilité, difficulté et échéance ; le résultat est écrit dans Room. */
    private fun persist(cardId: String, rating: ReviewRating, attempt: DojoAttemptEntity? = null, retryToday: Boolean = false) {
        lastWrite = viewModelScope.launch {
            writeLock.withLock {
                // Historique de « Ma progression » : une panne ici ne doit jamais empêcher la note FSRS
                try {
                    attempt?.let { attempts.record(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("KalynoDojo", "Échec d'enregistrement local d'une tentative Dojo", e)
                }
                try {
                    val days = repository.rate(studentId, cardId, rating, levelId, latencyMs = lastLatencyMs, retryToday = retryToday)
                    _state.update { st ->
                        val current = st.result
                        if (current != null && st.exercise?.item?.cardId == cardId) {
                            st.copy(result = current.copy(nextReviewDays = days))
                        } else {
                            st
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("KalynoDojo", "Échec d'enregistrement de la progression FSRS", e)
                }
            }
        }
    }

    fun next() {
        val s = _state.value
        if (s.result == null) return
        val nextIndex = s.index + 1
        if (nextIndex >= exercises.size) {
            _state.update { it.copy(finished = true, exercise = null) }
        } else {
            show(nextIndex)
        }
    }

    /** À attendre avant de fermer la session : toutes les notes sont écrites dans Room. */
    suspend fun flush() {
        lastWrite?.join()
        writeLock.withLock { }
    }

    private companion object {
        const val MAX_INPUT = 500

        /** Longueur maximale de la saisie d'une cellule de tableau (même plafond que l'administration). */
        const val MAX_CELL_INPUT = 200

        /** Réponse « mots-clés » : au-delà, la carte reste en QCM (une phrase ne se corrige pas par mots-clés). */
        const val MAX_KEYWORD_WORDS = 4
    }
}
