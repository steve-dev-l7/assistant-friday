package com.example.friday

import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet

// FridayBrain service kku munnaadi init aagum, so executor ah later set pannuvom
object FridayActions {
    @Volatile var executor: UserCommandExecutor? = null
    @Volatile var panel: FridayPanel? = null

    @Volatile var music: MusicPlayer? = null
}

class FridayTools : ToolSet {

    private fun ex() = FridayActions.executor
    private fun notReady(): Map<String, Any> = mapOf("status" to "error", "reason" to "phone controls not ready yet")

    @Tool(description = "Place a phone call to a contact. Use for: call, dial, ring, phone, contact someone to talk.")
    fun makeCall(
        @ToolParam(description = "Contact name exactly as the user said it, e.g. mom, steve, priya, dad") name: String
    ):Map<String, Any> = ex()?.toolMakeCall(name) ?: notReady()

    @Tool(description = "Send a text message (SMS). Use for: send, text, message, tell, let someone know. The message can come before or after the name.")
    fun sendMessage(
        @ToolParam(description = "Contact name only, e.g. steve") recipient: String,
        @ToolParam(description = "The exact message, copied word for word, without words like send, text or to") body: String
    ): Map<String, Any> = ex()?.toolSendMessage(recipient, body) ?: notReady()

    @Tool(description = "Open an app installed on the phone, e.g. youtube, whatsapp, camera.")
    fun openApp(
        @ToolParam(description = "App name, e.g. youtube") appName: String
    ): Map<String, Any> = ex()?.toolOpenApp(appName) ?: notReady()

    @Tool(description = "Set a reminder, alarm or timer.")
    fun setReminder(
        @ToolParam(description = "What to remind about, e.g. drink water. Use 'alarm' or 'timer' for those") task: String,
        @ToolParam(description = "When, as the user said it, e.g. '10 minutes' or '5 pm'") time: String
    ): Map<String, Any> = ex()?.toolSetReminder(task, time) ?: notReady()

    @Tool(description = "Get the current local date and time. Always use this when the user asks the time or date.")
    fun getCurrentDateTime(): Map<String, Any> = ex()?.toolGetDateTime() ?: notReady()

    @Tool(description = "Show a visual flowchart panel on screen while you explain. Use when the user asks you to explain a process, concept, algorithm or how something works. Use 3 to 7 steps with very short labels.")
    fun showFlowchart(
        @ToolParam(description = "Short title, max 5 words") title: String,
        @ToolParam(description = "Ordered step labels, each max 4 words") steps: List<String>,
        @ToolParam(description = "Optional. Only for branching flows: ALL connections as 'from->to' using 1-based step numbers, e.g. '1->2', '2->4'. Leave empty for a simple linear flow.") links: List<String>? = null
    ): Map<String, Any> {
        val panel = FridayActions.panel ?: return notReady()

        val labels = steps.map { it.trim().take(32) }.filter { it.isNotEmpty() }.take(7)
        if (labels.size < 2) return mapOf("status" to "error", "reason" to "Need at least 2 steps")
        val nodes = labels.mapIndexed { i, l -> FlowNode((i + 1).toString(), l) }
        val ids = nodes.map { it.id }.toSet()

        val custom = LinkedHashSet<Pair<String, String>>()
        links?.forEach { s ->
            val m = Regex("(\\d+)\\s*->\\s*(\\d+)").find(s) ?: return@forEach
            val a = m.groupValues[1]; val b = m.groupValues[2]
            if (a != b && a in ids && b in ids) custom += a to b
        }
        val edges = if (custom.isNotEmpty()) custom.toList()
        else (1 until nodes.size).map { nodes[it - 1].id to nodes[it].id }   // linear chain

        val shown = panel.showChart(FlowChart(title.trim().take(40), nodes, edges))
        return if (shown)
            mapOf("status" to "shown", "steps" to nodes.size,
                "next" to "Now explain each step aloud in order, one short spoken sentence per step.")
        else
            mapOf("status" to "error", "reason" to "Overlay permission missing. Just explain verbally.")
    }

    @Tool(description = "Add one or more tasks to the user's saved to-do list and show the list on screen. Use for: add to my to-do list, note down, put on my list, make a checklist.")
    fun addTodo(
        @ToolParam(description = "Task texts, each max 8 words") items: List<String>
    ): Map<String, Any> {
        val panel = FridayActions.panel ?: return notReady()
        val clean = items.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(10)
        if (clean.isEmpty()) return mapOf("status" to "error", "reason" to "No tasks given")
        val total = panel.addTodos(clean)
        panel.logStep("Added ${clean.size} to to-do", true)
        return mapOf("status" to "saved", "added" to clean.size, "total" to total)
    }

    @Tool(description = "Show the user's saved to-do list on screen.")
    fun showTodo(): Map<String, Any> {
        val panel = FridayActions.panel ?: return notReady()
        val n = panel.showTodos()
        return if (n == 0) mapOf("status" to "empty") else mapOf("status" to "shown", "count" to n)
    }

    @Tool(description = "Mark a saved to-do item as done.")
    fun completeTodo(
        @ToolParam(description = "A few words from the task") item: String
    ): Map<String, Any> {
        val panel = FridayActions.panel ?: return notReady()
        val done = panel.completeTodo(item)
        return if (done != null) mapOf("status" to "done", "task" to done)
        else mapOf("status" to "error", "reason" to "No task matches '$item'")
    }

    @Tool(description = "Play music from the phone. With an empty query, shuffle all music or resume. With a query, play that song, artist or album.")
    fun playMusic(
        @ToolParam(description = "Song, artist or album name. Empty string to shuffle everything") query: String

    ): Map<String, Any> {
        android.util.Log.d("FridayMusic", "FridayTools.playMusic triggered with query='$query'")
        return ex()?.toolPlayMusic(query) ?: notReady()
    }

    @Tool(description = "Control music playback.")
    fun musicControl(
        @ToolParam(description = "Exactly one of: play, pause, stop, next, previous, shuffle") action: String
    ): Map<String, Any> = ex()?.toolMusicControl(action) ?: notReady()

}