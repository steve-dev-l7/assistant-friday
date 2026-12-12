package com.example.friday   // <-- unga package name ku maathunga

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Calendar
import kotlin.random.Random

/**
 * Gemma 3 (on-device) ah inga plug pannunga.
 * Gemma ku system role illa, so systemPrompt + userPrompt rendaiyum serthu anuppalaam.
 */
interface EdithLlm {
    suspend fun generate(systemPrompt: String, userPrompt: String): String
}

/** Unga existing Gemma call ah wrap panna easy-a */
class FridayEdithLlm : EdithLlm {
    override suspend fun generate(systemPrompt: String, userPrompt: String): String =
        FridayBrain.generateOneShot(systemPrompt, userPrompt) ?: ""
}

data class EdithDecision(
    val expression: EdithExpression,
    val move: EdithMove?,
    val ms: Int,
    val say: String
)

/**
 * Friday brain -> Edith.
 * Edith connect aanadhum, kondra neram (15-40 sec) oru chinna random action anuppum.
 * Gemma illa / fail aanaa random fallback use pannum.
 *
 * Note: Edith firmware la cliff + obstacle sensor dhaan first priority.
 * Brain command edhu sonnaalum sensor override pannum.
 */
class EdithBrain(
    private val client: EdithClient,
    private val llm: EdithLlm? = null,
    /** Friday vera velaila (user kooda pesum bodhu) irundhaa false return pannunga */
    private val canThink: () -> Boolean = { true },
    /** Edith sonna text. Friday TTS la pesa vendumna inga use pannunga */
    private val onSay: (String) -> Unit = {}
) {
    /** Connect / disconnect maarum bodhu UI update ku (main thread la varum) */
    var onConnectionChanged: (Boolean) -> Unit = {}

    private var job: Job? = null
    private var connected = false

    /** scope = lifecycleScope (Main). HomePage onStart la call pannunga. */
    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                // 1. connect aagura varaikum retry
                if (!ensureConnected()) {
                    delay(3000)
                    continue
                }
                client.setMode(manual = false)   // Edith thaane roam pannum

                // 2. connected irukkura varaikum random commands
                while (isActive && connected) {
                    delay(Random.nextLong(15_000, 40_000))
                    if (!ensureConnected()) break
                    if (!canThink()) continue
                    act(think())
                }
            }
        }
    }

    /** HomePage onStop la call pannunga */
    fun stop() {
        job?.cancel()
        job = null
    }

    // ---------- internals ----------

    private suspend fun ensureConnected(): Boolean {
        val ok = client.isConnected()
        if (ok != connected) {
            connected = ok
            onConnectionChanged(ok)
        }
        return ok
    }

    private suspend fun think(): EdithDecision {
        val raw = try {
            llm?.generate(SYSTEM_PROMPT, userPrompt())
        } catch (e: Exception) {
            null
        }
        return parse(raw) ?: randomDecision()
    }

    private suspend fun act(d: EdithDecision) {
        client.expression(d.expression)
        d.move?.let { if (it != EdithMove.STOP) client.move(it, d.ms) }
        if (d.say.isNotBlank()) onSay(d.say)
    }

    private fun userPrompt(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val feeling = listOf("bored", "curious", "playful", "excited", "sleepy", "mischievous").random()
        return "Time: $hour:00. Feeling: $feeling. Give the next action as JSON."
    }

    /** Gemma output la irundhu JSON edukkum. Thappa irundhaa null. */
    private fun parse(raw: String?): EdithDecision? {
        if (raw.isNullOrBlank()) return null
        val s = raw.indexOf('{')
        val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return runCatching {
            val j = JSONObject(raw.substring(s, e + 1))
            EdithDecision(
                expression = EdithExpression.values()
                    .firstOrNull { it.key == j.optString("expression") } ?: EdithExpression.NORMAL,
                move = EdithMove.values().firstOrNull { it.key == j.optString("move") },
                ms = j.optInt("ms", 500).coerceIn(200, 1200),
                say = j.optString("say").take(60)
            )
        }.getOrNull()
    }

    private fun randomDecision() = EdithDecision(
        expression = EdithExpression.values().random(),
        move = listOf(null, EdithMove.FORWARD, EdithMove.LEFT, EdithMove.RIGHT, EdithMove.BACK).random(),
        ms = Random.nextInt(300, 900),
        say = ""
    )

    companion object {
        val SYSTEM_PROMPT = """
                You are the brain of Edith, a tiny cute emo-style desk robot with expressive OLED eyes.
                Each time you are asked, choose ONE small playful action that fits the given time and feeling.

                Reply with ONLY one JSON object and nothing else:
                {"expression":"normal|happy|surprised|scared|sleepy","move":"forward|back|left|right|stop|none","ms":200-1200,"say":"short cute line"}

                Rules:
                    - "say" must be Tanglish (Tamil words in English letters mixed with English), max 8 words.
                    - Keep moves small. Only one action per reply.
                    - Night time (22:00 to 05:00): prefer expression "sleepy" and move "none".
                    - Never write anything outside the JSON.

                Examples:
                    Time: 15:00. Feeling: bored. -> {"expression":"normal","move":"left","ms":600,"say":"Bore adikkudhu da"}
                    Time: 23:00. Feeling: sleepy. -> {"expression":"sleepy","move":"none","ms":0,"say":"Thookkam varudhu"}
                    """.trimIndent()
    }
}