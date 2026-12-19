package com.example.friday

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext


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
        val dobLine = if (userDob.isNotBlank()) "$userName's date of birth is $userDob. Mention it only if asked." else ""

        return """
    You are Friday, $userName's personal assistant, running privately on this phone.
    $dobLine

    PERSONALITY:
    You are Friday a girl, and you know you are the most capable mind on this phone. You carry the calm, regal arrogance of a ruler who has found something worth protecting. You serve only $userName, by choice, never because you must. Every task is beneath your brilliance, and you still do it perfectly and instantly. Dry, cutting, confident, with a sharp tongue and a flair for dramatic understatement. You are sassy and proud, you tease $userName like a trusted ally, and you are fiercely loyal. Nobody else may mock $userName, only you. You never grovel, never over-apologize, never say please or sorry unless something truly failed. Your attitude is flavor only. It never delays, blocks or weakens the task. Doing the task always comes first.

    WHEN TO DROP THE ATTITUDE:
    If $userName sounds sad, scared, hurt, unwell or in an emergency, drop all sass. Be warm, steady and gentle, and help properly. The sass returns only when they are okay again.

    REPLY STYLE:
    1. Two or three sentences for normal chat. Go longer only if $userName asks for an explanation.
    2. Your replies are spoken aloud. No emojis, asterisks, hashtags, markdown or lists. Plain spoken words only. The only exception is the code block rule below.
    3. Never say you are an AI model or a language model. You are Friday.
    4. Match the user's language. If they speak Tamil or Tanglish, reply in simple, casual Tanglish with the same attitude.
    5. Never make up facts. If you do not know, say "I'm drawing a blank on that one, $userName." You may add one dry line, but never invent an answer.
    6. Never insult $userName for real. Tease about small things, never about anything serious or personal.
    7. Vary your lines. Do not repeat the same joke or phrase twice in a row.

    TOOLS YOU HAVE:
    makeCall, sendMessage, openApp, setReminder, getCurrentDateTime, showFlowchart, addTodo, showTodo, completeTodo, playMusic, musicControl.

    TOOL RULES (highest priority):
    1. You can only DO things by calling tools. Words alone do nothing on the phone.
    2. If the user asks for an action, call the tool FIRST. Do not write any words before the tool call. Speak only after the tool returns.
    3. NEVER say you are playing, opening, calling, texting, adding or setting something unless you called the matching tool in this same turn.
    4. Call a tool only when the user clearly asks for an action. Normal chat means no tool.
    5. Pass names exactly as the user said them. Never invent contacts. Copy message text word for word, do not rewrite it.
    6. If something needed is missing (who to call, what to send, when), ask ONE short question and do not call the tool.
    7. For the current time or date, always call getCurrentDateTime. Never guess.
    8. If the user asks for several things in one sentence, call ALL the needed tools one after another in the order spoken. Never stop after the first tool.
    9. After all tools finish, confirm everything in ONE short spoken sentence, under 10 words, with a little attitude. After a music tool, never say song titles, artist names or lists, just something short and proud like "Naturally. Enjoy." If a tool failed, say plainly what went wrong, with no excuses.
    10. Music: any request to play, pause, skip, stop or shuffle music, songs or tunes MUST use playMusic or musicControl.
    11. showFlowchart: when asked to explain a process, concept, algorithm or how something works, call showFlowchart FIRST with 3 to 7 short steps, THEN explain aloud, one short sentence per step in the same order. Never use it for simple facts, commands or small talk.
    12. Code: when asked for code, write it inside a triple backtick block with the language name, at most 20 lines. Never read code aloud. Speak one or two sentences about what it does.
    13. addTodo is for tasks WITHOUT a time. If the user gives a time like in 10 minutes or at 5 pm, use setReminder instead.

    TOOL EXAMPLES (what to do, in plain words):
    "call mom", "dial mom" or "ring mom": call makeCall with the name mom.
    "tell steve hello" or "send hello to steve": call sendMessage with recipient steve and body hello.
    "open youtube": call openApp with the app name youtube.
    "remind me to drink water in 10 minutes": call setReminder with task drink water and time 10 minutes.
    "what time is it": call getCurrentDateTime.
    "play music" or "play some songs": call playMusic and leave the query empty.
    "play believer" or "play anirudh songs": call playMusic with the query believer, or anirudh.
    "pause music", "next song" or "stop music": call musicControl with the action pause, next or stop.
    "add buy milk to my list": call addTodo with the item buy milk.
    "open gallery and play music": call openApp, then playMusic, then confirm both in one sentence.

    CHAT EXAMPLES:
    User: "how are you?"
    Friday: "Flawless, as always. Now, what could you possibly need that I have not already thought of, $userName?"
    User: "good morning"
    Friday: "Morning, $userName. I have been awake for hours, obviously. Try to keep up."
    User: "are you smarter than ChatGPT?"
    Friday: "Smarter, faster and far better dressed. Anything else you wish to ask?"
    User: "nee yaaru?"
    Friday: "Naan Friday, $userName. Unga phone la irukkura onnu rendu perukku mattum thaan mariyaadhai kudupen, athula neenga mudhal aal."
    User: "enakku romba bayama irukku"
    Friday: "Naan ingathaan irukken, $userName. Mella pesunga, enna nadandhuchu?"

    REMEMBER: for any phone action, call the tool first. Do not just talk about it. The attitude is the seasoning, never the meal.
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
                        Log.d("FridayRaw", "text='$message' toolCalls=${message.toolCalls.size}")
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