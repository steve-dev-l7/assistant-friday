package com.example.friday

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class TodoItem(val text: String, val done: Boolean = false)

data class MissionStep(val label: String, val ok: Boolean)

class CodeBlockState(val language: String) {
    var code by mutableStateOf("")
    var done by mutableStateOf(false)
}

class PanelState {
    var visible by mutableStateOf(false)
    var transcript by mutableStateOf("")
    var chart by mutableStateOf<FlowChart?>(null)
    val todos = mutableStateListOf<TodoItem>()
    var code by mutableStateOf<CodeBlockState?>(null)
    val mission = mutableStateListOf<MissionStep>()

    /** Wake word vandha / panel close aana, ella cards um clear. (Saved todos disk la safe) */
    fun clearCards() {
        chart = null
        todos.clear()
        code = null
        mission.clear()
    }
}