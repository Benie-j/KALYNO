package ci.kalyno.app.ui.teach

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ci.kalyno.app.data.teach.LiveVoiceClient
import ci.kalyno.app.data.teach.TeachDebrief
import ci.kalyno.app.data.teach.TeachException
import ci.kalyno.app.data.teach.TeachLesson
import ci.kalyno.app.data.teach.TeachRepository
import ci.kalyno.app.data.teach.TeachTurn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface TeachPhase {
    data object Intro : TeachPhase
    data object Connecting : TeachPhase
    data object Live : TeachPhase
    data object Debriefing : TeachPhase
    data class Result(val debrief: TeachDebrief) : TeachPhase
    data class Failed(val message: String, val retryable: Boolean, val canRetryDebrief: Boolean) : TeachPhase
}

data class TeachUiState(
    val phase: TeachPhase = TeachPhase.Intro,
    val kofiSpeaking: Boolean = false,
    val kofiLine: String = "",
    val studentLine: String = "",
    val seconds: Int = 0
)

class TeachViewModel(app: Application) : AndroidViewModel(app), LiveVoiceClient.Listener {

    private val repo = TeachRepository.get(app)
    private val _state = MutableStateFlow(TeachUiState())
    val state: StateFlow<TeachUiState> = _state.asStateFlow()

    private var lesson: TeachLesson? = null
    private var client: LiveVoiceClient? = null
    private var timer: Job? = null
    private val turns = LinkedHashMap<String, TeachTurn>() // clé de tour -> texte, dans l'ordre d'arrivée

    fun start(lesson: TeachLesson) {
        if (_state.value.phase == TeachPhase.Connecting || _state.value.phase == TeachPhase.Live) return
        this.lesson = lesson
        synchronized(turns) { turns.clear() }
        _state.value = TeachUiState(phase = TeachPhase.Connecting)
        viewModelScope.launch {
            try {
                val session = repo.openSession(lesson)
                client = LiveVoiceClient(getApplication<Application>(), this@TeachViewModel).also { it.start(session.token, session.model, session.systemInstruction) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TeachException) {
                fail(e.message, e.retryable)
            }
        }
    }

    /** L'élève a fini : on coupe la voix puis on prépare le bilan à partir de la transcription. */
    fun finish() {
        val l = lesson ?: return
        if (_state.value.phase != TeachPhase.Live && _state.value.phase != TeachPhase.Connecting) return
        stopLive()
        _state.update { it.copy(phase = TeachPhase.Debriefing, kofiSpeaking = false) }
        requestDebrief(l)
    }

    fun retryDebrief() {
        val l = lesson ?: return
        _state.update { it.copy(phase = TeachPhase.Debriefing) }
        requestDebrief(l)
    }

    private fun requestDebrief(l: TeachLesson) {
        val transcript = synchronized(turns) { turns.values.toList() }
        viewModelScope.launch {
            try {
                val debrief = repo.debrief(l, transcript)
                _state.update { it.copy(phase = TeachPhase.Result(debrief)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TeachException) {
                _state.update { it.copy(phase = TeachPhase.Failed(e.message, e.retryable, canRetryDebrief = true)) }
            }
        }
    }

    /** Ferme tout et revient à l'écran d'accueil de la fonctionnalité. */
    fun reset() {
        stopLive()
        synchronized(turns) { turns.clear() }
        _state.value = TeachUiState()
    }

    private fun stopLive() {
        timer?.cancel()
        timer = null
        client?.stop()
        client = null
    }

    private fun fail(message: String, retryable: Boolean) {
        stopLive()
        _state.update { it.copy(phase = TeachPhase.Failed(message, retryable, canRetryDebrief = false), kofiSpeaking = false) }
    }

    // --- LiveVoiceClient.Listener : appelé depuis des threads d'arrière-plan ---

    override fun onReady() {
        _state.update { it.copy(phase = TeachPhase.Live) }
        timer = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val s = _state.value.seconds + 1
                _state.update { it.copy(seconds = s) }
                if (s >= MAX_SECONDS) {
                    finish()
                    break
                }
            }
        }
    }

    override fun onTranscript(fromStudent: Boolean, key: String, text: String) {
        synchronized(turns) { turns[key] = TeachTurn(fromStudent, text) }
        _state.update { if (fromStudent) it.copy(studentLine = text) else it.copy(kofiLine = text) }
    }

    override fun onUsage(model: String, durationMs: Long, usage: org.json.JSONObject) {
        repo.logVoiceUsage(model, durationMs, usage)
    }

    override fun onSpeaking(speaking: Boolean) {
        _state.update { it.copy(kofiSpeaking = speaking) }
    }

    override fun onClosed(error: String?) {
        val phase = _state.value.phase
        if (phase == TeachPhase.Live || phase == TeachPhase.Connecting) {
            if (error == null) finish() else {
                // Coupure en cours de route : s'il y a déjà un échange, on propose quand même le bilan
                if (synchronized(turns) { turns.size } >= 2) finish() else fail(error, true)
            }
        }
    }

    override fun onCleared() {
        stopLive()
        super.onCleared()
    }

    private companion object {
        const val MAX_SECONDS = 5 * 60
    }
}
