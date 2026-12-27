package ci.kalyno.app.data.teach

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Conversation vocale en direct (API Live) : le micro part en PCM 16 kHz, la voix revient en PCM 24 kHz.
 * Les consignes de KALYNO sont verrouillées dans le jeton côté serveur : l'appli n'envoie que le modèle.
 * Tous les rappels arrivent sur des threads d'arrière-plan : le ViewModel republie sur son StateFlow.
 */
class LiveVoiceClient(context: Context, private val listener: Listener) {

    interface Listener {
        fun onReady()
        /** Transcription cumulée d'un tour (fromStudent = true pour l'élève) ; `key` est unique par tour. */
        fun onTranscript(fromStudent: Boolean, key: String, text: String)
        fun onSpeaking(speaking: Boolean)
        fun onClosed(error: String?)
        /** Jetons facturés pendant la séance, envoyés par Google. */
        fun onUsage(model: String, durationMs: Long, usage: JSONObject)
    }

    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var routed = false
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeaker = false

    private var socket: WebSocket? = null
    private val running = AtomicBoolean(false)
    private val setupDone = AtomicBoolean(false)
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var micThread: Thread? = null
    private var playThread: Thread? = null
    private val playQueue = LinkedBlockingQueue<ByteArray>()
    private val effects = mutableListOf<android.media.audiofx.AudioEffect>()

    @Volatile private var modelSpeaking = false

    fun start(token: String, model: String, systemInstruction: String? = null) {
        if (!running.compareAndSet(false, true)) return
        modelName = model
        startedAt = System.currentTimeMillis()
        synchronized(usage) { usage.clear() }
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta." +
            "GenerativeService.BidiGenerateContentConstrained?access_token=$token"
        socket = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setup = JSONObject().put(
                    "setup", JSONObject()
                        .put("model", "models/$model")
                        .put("generationConfig", JSONObject().put("responseModalities", org.json.JSONArray().put("AUDIO")))
                        .put("inputAudioTranscription", JSONObject())
                        .put("outputAudioTranscription", JSONObject())
                )
                if (systemInstruction != null) {
                    setup.getJSONObject("setup").put(
                        "systemInstruction",
                        JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", systemInstruction)))
                    )
                }
                webSocket.send(setup.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) = handle(text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = handle(bytes.utf8())

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                finish("Connexion perdue. Vérifie ta connexion et réessaie.")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                finish(if (code == 1000 || code == 1005) null else "La conversation s'est arrêtée.")
            }
        })
    }

    private var studentText = StringBuilder()
    private var kofiText = StringBuilder()
    private var studentSeq = 0
    private var kofiSeq = 0

    private var modelName = ""
    private var startedAt = 0L
    private val usage = HashMap<String, Long>() // cumul de la séance

    private fun addUsage(u: JSONObject) = synchronized(usage) {
        fun add(key: String, value: Long) { usage[key] = (usage[key] ?: 0L) + value }
        add("messages", 1)
        add("input", u.optLong("promptTokenCount"))
        add("output", u.optLong("responseTokenCount"))
        add("thoughts", u.optLong("thoughtsTokenCount"))
        add("total", u.optLong("totalTokenCount"))
        // Détail audio / texte : les deux n'ont pas le même prix
        listOf("promptTokensDetails" to "input_", "responseTokensDetails" to "output_").forEach { (field, prefix) ->
            u.optJSONArray(field)?.let { a ->
                for (i in 0 until a.length()) a.optJSONObject(i)?.let {
                    add(prefix + it.optString("modality").lowercase(), it.optLong("tokenCount"))
                }
            }
        }
    }

    private fun handle(raw: String) {
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return
        msg.optJSONObject("usageMetadata")?.let { addUsage(it) }
        if (msg.has("setupComplete")) {
            if (setupDone.compareAndSet(false, true)) {
                startAudio()
                listener.onReady()
                // KALYNO parle en premier : on lui donne le signal de départ.
                socket?.send(JSONObject().put("realtimeInput", JSONObject().put("text", "Commence la conversation.")).toString())
            }
            return
        }
        val sc = msg.optJSONObject("serverContent") ?: return
        if (sc.optBoolean("interrupted")) {
            playQueue.clear()
            track?.let { runCatching { it.pause(); it.flush(); it.play() } }
            setSpeaking(false)
        }
        sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
            for (i in 0 until parts.length()) {
                val data = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data").orEmpty()
                if (data.isNotEmpty()) {
                    playQueue.offer(Base64.decode(data, Base64.DEFAULT))
                    setSpeaking(true)
                }
            }
        }
        sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
            studentText.append(it)
            listener.onTranscript(true, "s$studentSeq", studentText.toString())
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
            // Dès que KALYNO reprend la parole, le tour de l'élève est clos.
            if (kofiText.isEmpty() && studentText.isNotEmpty()) {
                studentText = StringBuilder()
                studentSeq++
            }
            kofiText.append(it)
            listener.onTranscript(false, "k$kofiSeq", kofiText.toString())
        }
        if (sc.optBoolean("turnComplete") && kofiText.isNotEmpty()) {
            kofiText = StringBuilder()
            kofiSeq++
        }
    }

    private fun setSpeaking(value: Boolean) {
        if (modelSpeaking != value) {
            modelSpeaking = value
            listener.onSpeaking(value)
        }
    }

    @SuppressLint("MissingPermission") // RECORD_AUDIO est demandé par l'écran avant start()
    private fun startAudio() {
        val minIn = AudioRecord.getMinBufferSize(IN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, IN_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, CHUNK * 4)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            finish("Le micro n'est pas disponible.")
            return
        }
        // Réduit l'écho quand la voix de KALYNO sort du haut-parleur
        if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.let { it.enabled = true; effects.add(it) }
        if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.let { it.enabled = true; effects.add(it) }
        record = rec

        routeToSpeaker()
        val minOut = AudioTrack.getMinBufferSize(OUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val out = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(OUT_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            )
            .setBufferSizeInBytes(maxOf(minOut, OUT_RATE))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = out
        out.play()
        rec.startRecording()

        micThread = Thread({
            val buf = ByteArray(CHUNK)
            while (running.get()) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                    val m = JSONObject().put(
                        "realtimeInput", JSONObject().put(
                            "audio", JSONObject().put("data", b64).put("mimeType", "audio/pcm;rate=$IN_RATE")
                        )
                    )
                    socket?.send(m.toString())
                } else if (n < 0) break
            }
        }, "kalyno-mic").also { it.start() }

        playThread = Thread({
            while (running.get()) {
                val chunk = runCatching { playQueue.poll(150, TimeUnit.MILLISECONDS) }.getOrNull()
                if (chunk != null) {
                    out.write(chunk, 0, chunk.size)
                } else if (modelSpeaking && playQueue.isEmpty()) {
                    // File vide depuis 150 ms : KALYNO a fini de parler
                    setSpeaking(false)
                }
            }
        }, "kalyno-play").also { it.start() }
    }

    /** Mode « appel » + haut-parleur, sauf si des écouteurs (filaires, Bluetooth, USB) sont branchés. */
    private fun routeToSpeaker() {
        previousMode = audioManager.mode
        previousSpeaker = audioManager.isSpeakerphoneOn
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        routed = true
        val headsetTypes = intArrayOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET
        )
        val headset = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in headsetTypes }
        if (headset) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?.let { audioManager.setCommunicationDevice(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
        }
    }

    private fun restoreRouting() {
        if (!routed) return
        routed = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = previousSpeaker
        }
        audioManager.mode = previousMode
    }

    /** Ferme proprement la conversation (idempotent). */
    fun stop() = finish(null, notify = false)

    private fun finish(error: String?, notify: Boolean = true) {
        if (!running.compareAndSet(true, false)) return
        runCatching { socket?.close(1000, null) }
        socket = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        effects.forEach { runCatching { it.release() } }
        effects.clear()
        runCatching { track?.stop() }
        runCatching { track?.release() }
        track = null
        playQueue.clear()
        restoreRouting()
        val report = synchronized(usage) {
            if (usage.isEmpty()) null else JSONObject().also { j -> usage.forEach { (k, v) -> j.put(k, v) } }.also { usage.clear() }
        }
        report?.let { listener.onUsage(modelName, System.currentTimeMillis() - startedAt, it) }
        if (notify) listener.onClosed(error)
    }

    private companion object {
        const val IN_RATE = 16_000
        const val OUT_RATE = 24_000
        const val CHUNK = 1_280 // 40 ms de PCM 16 bits mono à 16 kHz
    }
}
