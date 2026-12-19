package com.example.friday

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.SpeakerModel
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File

class WakeWordManager(
    private val context: Context,
    private val listener: WakeWordListener
) {

    interface WakeWordListener {
        fun onWakeWordDetected(detected: String, text: String)
        fun onError(error: String)
    }

    interface EnrollListener {
        fun onEnrollStep(done: Int, total: Int)
        fun onEnrollHint(message: String)
        fun onEnrollFinished(success: Boolean)
    }

    companion object {
        private const val TAG = "WakeWord"
        private const val SAMPLE_RATE = 16000.0f

        /** assets/model-spk/ la vosk-model-spk-0.4 content irukkanum */
        private const val SPK_ASSET = "model-spk"

        /** Idhula irukkura edhavadhu sonnaa wake aagum. Unga wake word vera na maathunga. */
        private val WAKE_WORDS = setOf("friday")

        /** Recognizer ku theriyaum vaarthaigal. Grammar work aagala na free-form la odum. */
        private const val GRAMMAR = "[\"friday\", \"hey friday\", \"[unk]\"]"

        private const val ENROLL_TARGET = 5
        private const val ENROLL_TIMEOUT_MS = 120_000L
        private const val MAX_RESTART_ERRORS = 5

    }

    private val main = Handler(Looper.getMainLooper())

    private var model: Model? = null

    private var INTRUDER_TRY = 0
    private var spkModel: SpeakerModel? = null
    @Volatile private var modelsReady = false
    @Volatile private var loading = false
    @Volatile private var released = false

    /** FridayService idhai paakkum: null na mic free, restart pannalaam */
    @Volatile var speechService: SpeechService? = null
        private set

    private var errorCount = 0

    // ---------------- enrollment state ----------------
    @Volatile var isEnrolling = false
        private set
    private var enrollListener: EnrollListener? = null
    private val samples = ArrayList<DoubleArray>()
    private var enrollInvalid = 0
    private val enrollTimeout = Runnable { finishEnroll(false) }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    // ================================================================
    // Init
    // ================================================================
    fun initVOSK() {
        if (modelsReady || loading) return
        loading = true
        released = false
        Thread {
            try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)

                val mainAsset = findMainModelAsset()
                    ?: throw IllegalStateException("No Vosk model folder found in assets")
                val mainDir = File(context.filesDir, "vosk/$mainAsset")
                AssetCopier.ensure(context, mainAsset, mainDir)
                val m = Model(mainDir.absolutePath)

                var s: SpeakerModel? = null
                if (assetExists(SPK_ASSET)) {
                    try {
                        val spkDir = File(context.filesDir, "vosk/$SPK_ASSET")
                        AssetCopier.ensure(context, SPK_ASSET, spkDir)
                        s = SpeakerModel(spkDir.absolutePath)
                        Log.d(TAG, "speaker model loaded")
                    } catch (e: Throwable) {
                        Log.w(TAG, "speaker model failed, verification disabled", e)
                    }
                } else {
                    Log.w(TAG, "assets/$SPK_ASSET illa, speaker verification off")
                }

                main.post {
                    if (released) { m.close(); s?.close(); return@post }
                    model = m
                    spkModel = s
                    modelsReady = true
                    loading = false
                    startListening()
                }
            } catch (e: Throwable) {
                Log.e(TAG, "init failed", e)
                main.post {
                    loading = false
                    listener.onError("Vosk init failed: ${e.message}")
                }
            }
        }.start()
    }

    private fun assetExists(name: String) =
        context.assets.list("")?.contains(name) == true

    /** Main model folder: 'am' subfolder irukkura asset folder (spk model ah skip pannum) */
    private fun findMainModelAsset(): String? {
        val root = context.assets.list("") ?: return null
        return root.firstOrNull { name ->
            name != SPK_ASSET && context.assets.list(name)?.contains("am") == true
        }
    }

    // ================================================================
    // Listening control (FridayService idhai call pannum)
    // ================================================================
    fun restartWakeWord() = onMain { startListening() }

    /** TTS pesumbodhu / command kekkumbodhu mic ah vidu */
    fun stopForHandsOff() = onMain { releaseService() }

    /** Service destroy aagumbodhu */
    fun stopRecognizer() = onMain {
        released = true
        main.removeCallbacks(enrollTimeout)
        releaseService()
        try { spkModel?.close() } catch (_: Throwable) {}
        try { model?.close() } catch (_: Throwable) {}
        spkModel = null; model = null
        modelsReady = false
    }

    private fun startListening() {
        if (released || !modelsReady || speechService != null) return
        val m = model ?: return
        try {
            val sm = spkModel
            val rec = if (sm != null) Recognizer(m, SAMPLE_RATE, sm) else Recognizer(m, SAMPLE_RATE)
            try {
                rec.setGrammar(GRAMMAR)
            } catch (t: Throwable) {
                Log.w(TAG, "grammar not applied, free-form mode", t)
            }
            val s = SpeechService(rec, SAMPLE_RATE)
            s.startListening(recognitionListener)
            speechService = s
            errorCount = 0
            Log.d(TAG, "listening (enroll=$isEnrolling, speakerModel=${sm != null})")
        } catch (e: Throwable) {
            speechService = null
            Log.e(TAG, "start failed", e)
            scheduleRetry(e.message)
        }
    }

    private fun releaseService() {
        val s = speechService ?: return
        speechService = null
        try { s.stop() } catch (_: Throwable) {}
        try { s.shutdown() } catch (_: Throwable) {}
    }

    private fun scheduleRetry(reason: String?) {
        if (++errorCount > MAX_RESTART_ERRORS) {
            listener.onError("Wake word stopped: $reason")
            return
        }
        main.postDelayed({ startListening() }, 2000)
    }

    // ================================================================
    // Vosk callbacks (main thread la varum)
    // ================================================================
    private val recognitionListener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {}

        override fun onResult(hypothesis: String?) {
            if (hypothesis.isNullOrBlank()) return
            handleResult(hypothesis)
        }

        // stop() pannumbodhu varum, ignore (illana TTS ku appuram thappa trigger aagum)
        override fun onFinalResult(hypothesis: String?) {}

        override fun onError(exception: Exception?) {
            Log.e(TAG, "vosk error", exception)
            releaseService()
            scheduleRetry(exception?.message)
        }

        override fun onTimeout() {
            releaseService()
            startListening()
        }
    }

    private fun containsWakeWord(text: String): Boolean =
        text.split(" ").any { it in WAKE_WORDS }

    private fun handleResult(json: String) {
        val obj = try { JSONObject(json) } catch (_: Exception) { return }
        val text = obj.optString("text").trim()
        if (text.isEmpty()) return

        if (isEnrolling) {
            handleEnrollResult(obj, text)
            return
        }

        if (!containsWakeWord(text)) return

        if (!SpeakerVerifier.verify(context, obj)) {
            INTRUDER_TRY++
            if(INTRUDER_TRY == 3){
                INTRUDER_TRY = 0
                listener.onWakeWordDetected("intruder", "")
            }
            Log.d(TAG, "wake word '$text' ignored (not the owner)")
            return                                  // listening continue aagum
        }

        Log.d(TAG, "wake word accepted: '$text'")
        releaseService()                            // double trigger aagaama mic ah udane vidu
        listener.onWakeWordDetected("owner", text)
    }

    // ================================================================
    // Voice enrollment
    // ================================================================
    fun startEnrollment(l: EnrollListener) = onMain {
        if (spkModel == null) {
            Log.w(TAG, "enroll: speaker model illa")
            l.onEnrollFinished(false)
            return@onMain
        }
        enrollListener = l
        samples.clear()
        enrollInvalid = 0
        isEnrolling = true
        main.removeCallbacks(enrollTimeout)
        main.postDelayed(enrollTimeout, ENROLL_TIMEOUT_MS)
        // mic ah inga start pannala. Service TTS intro mudinja restartWakeWord() call pannum.
    }

    fun cancelEnrollment() = onMain { finishEnroll(false, notify = false) }

    private fun handleEnrollResult(obj: JSONObject, text: String) {
        val vec = if (containsWakeWord(text))
            SpeakerVerifier.vectorOf(obj, SpeakerVerifier.MIN_ENROLL_FRAMES) else null

        if (vec == null) {
            enrollInvalid++
            Log.d(TAG, "enroll: invalid sample #$enrollInvalid ('$text')")
            if (enrollInvalid % 3 == 0) {
                releaseService()
                enrollListener?.onEnrollHint("I did not catch that clearly. Say hey Friday, a little slower.")
            }
            return
        }

        samples.add(vec)
        releaseService()                            // service TTS la count solla, mudinja restart aagum
        if (samples.size >= ENROLL_TARGET) {
            SpeakerVerifier.saveProfile(context, samples)
            finishEnroll(true)
        } else {
            enrollListener?.onEnrollStep(samples.size, ENROLL_TARGET)
        }
    }

    private fun finishEnroll(success: Boolean, notify: Boolean = true) {
        main.removeCallbacks(enrollTimeout)
        val l = enrollListener
        isEnrolling = false
        enrollListener = null
        samples.clear()
        if (notify) l?.onEnrollFinished(success)
    }
}