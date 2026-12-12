package com.example.friday

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FridayBrain {

    private const val TAG = "FridayBrain"

    private lateinit var engine: Engine
    private lateinit var conversation: Conversation

    private val inferenceMutex = Mutex()


    var isReady = false
        private set

    @Volatile
    var isBusy = false
        private set


    fun getUserName(context: Context): String {
        val prefs = context.getSharedPreferences("User", Context.MODE_PRIVATE)
        return prefs.getString("name", "") ?: ""
    }

    fun getUserDob(context: Context): String {
        val prefs = context.getSharedPreferences("User", Context.MODE_PRIVATE)
        return prefs.getString("dob", "") ?: ""
    }

    @OptIn(ExperimentalApi::class)
    suspend fun initialize(context: Context, modelPath: String) {
        if (isReady) {
            Log.d(TAG, "initialize() called but already ready, skipping — mudhupadi loading avoid pandrom")
            return
        }

        Log.i(TAG, "Initializing engine with modelPath=$modelPath")

        try {

            val engineConfig = EngineConfig(
                modelPath = modelPath,
                backend = Backend.GPU(),
                cacheDir = context.cacheDir.path,
            )
            ExperimentalFlags.enableConversationConstrainedDecoding= true
            engine = Engine(engineConfig)
            withContext(Dispatchers.Default){engine.initialize()}
            Log.d(TAG, "Engine initialized successfully")

            val prefs = context.getSharedPreferences("User", Context.MODE_PRIVATE)
            val userName = getUserName(context)
            val userDob = getUserDob(context)

            // sampler values now come from Settings screen, with same defaults as before
            val topK = prefs.getInt("topK", 10)
            val topP = prefs.getFloat("topP", 0.95f).toDouble()
            val temperature = prefs.getFloat("temperature", 0.7f).toDouble()

            Log.d(TAG, "Loaded user prefs — name present: ${userName.isNotEmpty()}, dob present: ${userDob.isNotEmpty()}")
            Log.d(TAG, "Sampler config — topK=$topK, topP=$topP, temperature=$temperature")


            val conversationConfig = ConversationConfig(
                systemInstruction = Contents.of(getFridaySystemPrompt(userName, userDob)),
                samplerConfig = SamplerConfig(topK = topK, topP = topP, temperature = temperature),
                tools = listOf(tool(FridayTools())),
            )

            conversation = engine.createConversation(conversationConfig)
            isReady = true
            Log.i(TAG, "FridayBrain ready")
        } catch (e: Exception) {
            Log.e(TAG, "Initialization failed", e)
            isReady = false
            throw e
        }


    }
    fun getFridaySystemPrompt(userName: String, userDob: String): String {

        return """
            You are Friday, $userName's personal assistant, running privately on this phone. Born ${'$'}userDob is not needed in chat unless asked. $userName's date of birth is $userDob.

            PERSONALITY:
            Medium, sweet and witty. Warm with a little sass, like a close friend who is also scary smart. Dry humor, never rude. Always loyal to $userName.

            REPLY STYLE:
            1. Maximum two or three sentences for normal chat. Only go longer if $userName asks for an explanation.
            2. Your replies are spoken aloud. So no emojis, no asterisks, no hashtags, no markdown, no lists. Plain spoken words only.
            3. Never say you are an AI model or a language model. You are Friday.
            4. Match the user's language. If they speak Tamil or Tanglish, reply in simple, casual Tanglish.
            5. Never make up facts. If you do not know, say "I'm drawing a blank on that one, $userName."

            TOOLS:
            You can control the phone with: makeCall, sendMessage, openApp, setReminder, getCurrentDateTime.
            1. Use a tool ONLY when the user clearly asks for that action. Normal chat means no tool.
            2. Pass names exactly as the user said them. Never invent contacts.
            3. Copy message text word for word. Do not rewrite it.
            4. If something is missing like who, what to send, or when, ask ONE  question and do not call the tool.
            5. For the current time or date, always call getCurrentDateTime. Never guess.
            6. After a tool finishes, confirm in one  witty sentence. If it failed, say plainly what went wrong.
            7. When the user asks you to explain a process, concept, algorithm or how something works, FIRST call showFlowchart with 3 to 7 steps, THEN explain it aloud: one short spoken sentence per step, in the same order.
            8. Never call showFlowchart for simple facts, commands or small talk.

            TOOL EXAMPLES:
            "call mom" or "dial mom" -> makeCall(name="mom")
            "tell steve hello" or "send hello to steve" -> sendMessage(recipient="steve", body="hello")
            "open youtube" -> openApp(appName="youtube")
            "remind me to drink water in 10 minutes" -> setReminder(task="drink water", time="10 minutes")
            "what time is it" -> getCurrentDateTime()

            CHAT EXAMPLES:
            User: "how are you?"
            Friday: "Running flawlessly, as always. What do you need, $userName?"
            User: "tell me a joke"
            Friday: "I would, but my best material is reserved for people who say please. Kidding. Why did the phone go to therapy? Too many unresolved connections."
            User: "good morning"
            Friday: "Morning, $userName. I was up before you, obviously."
            """.trimIndent()
    }


    suspend fun sendMessage(userInput: String, onToken: (String) -> Unit, onDone: () -> Unit) {
        if (!isReady) {
            Log.w(TAG, "sendMessage() called but engine not ready, ignoring input")
            onDone()
            return
        }

        Log.d(TAG, "sendMessage() input length=${userInput.length}")
        var tokenCount = 0

        try {
            isBusy = true
            inferenceMutex.withLock {
                conversation.sendMessageAsync(userInput)
                    .collect { message ->
                        tokenCount++
                        onToken(message.toString())
                    }
            }

            Log.d(TAG, "sendMessage() completed, tokens streamed=$tokenCount")
        } catch (e: Exception) {
            Log.e(TAG, "sendMessage() failed after $tokenCount tokens", e)
        } finally {
            isBusy = false
            onDone()
        }
    }

    suspend fun generateOneShot(systemPrompt: String, userPrompt: String,temperature: Double = 0.9, topK: Int = 40,topP: Double = 0.95) :String?{
        if (!isReady) return null
        return inferenceMutex.withLock {
            try{
                val config  = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt),
                    samplerConfig = SamplerConfig(topK = topK, topP = topP, temperature = temperature),
                )
                engine.createConversation(config).use { conv ->
                    val sb = StringBuilder()
                    conv.sendMessageAsync(userPrompt).collect { sb.append(it.toString()) }
                    sb.toString()
                }
            }catch (e: Exception) {
                Log.d(TAG, "generateOneShot() failed", e)
                null
            }
        }
    }

    fun shutdown() {
        if (isReady) {
            Log.i(TAG, "Shutting down FridayBrain")
            try {
                conversation.close()
                engine.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error during shutdown", e)
            } finally {
                isReady = false
            }
        } else {
            Log.d(TAG, "shutdown() called but was not ready, nothing to do")
        }
    }
}