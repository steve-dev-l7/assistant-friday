package com.example.friday

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- DOOM palette ----
private val Accent = Color(0xFF3DDC84)
private val DoomGreen = Color(0xFF2ECC71)
private val DoomGlow = Color(0xFF7CFFB2)
private val DoomBorder = Color(0xFF1F5A38)
private val DoomText = Color(0xFFC8F0D2)
private val DoomMuted = Color(0xFF4F7D60)
private val Danger = Color(0xFFFF5252)   // failure ku red thaan clear ah theriyum

// angular cut corners = armor look
private val PanelShape = CutCornerShape(topStart = 0.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 28.dp)
private val CardShape = CutCornerShape(topStart = 0.dp, topEnd = 14.dp, bottomEnd = 0.dp, bottomStart = 14.dp)

@Composable
private fun CardBox(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(DoomGreen.copy(alpha = 0.07f), CardShape)
            .border(1.dp, DoomBorder, CardShape)
            .padding(14.dp)
    ) {
        BasicText(
            title.uppercase(),
            style = TextStyle(
                color = Accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
            )
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** Panel kulla irukkura ella content. FridayPanelUI idhai call pannum. */
@Composable
fun PanelContent(
    state: PanelState,
    onTodoChanged: () -> Unit,
    onClose: () -> Unit
) {
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.75f).dp

    Column(
        Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color(0xE60F2A18), Color(0xEE050A07))),
                PanelShape
            )
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(DoomGlow, DoomGreen, DoomBorder)),
                PanelShape
            )
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "FRIDAY  ·  DOOM EDITION", modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = Accent, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                )
            )
            BasicText(
                "✕",
                modifier = Modifier.clickable { onClose() }.padding(8.dp),
                style = TextStyle(color = DoomMuted, fontSize = 18.sp)
            )
        }
        Spacer(Modifier.height(8.dp))
        BasicText(state.transcript, style = TextStyle(color = DoomText, fontSize = 20.sp))

        // cards romba neelamaana scroll aagum
        Column(
            Modifier
                .heightIn(max = maxH)
                .verticalScroll(rememberScrollState())
        ) {
            if (state.mission.size >= 2) MissionCardUI(state.mission)
            state.chart?.let { c -> CardBox(c.title) { FlowchartView(c) } }
            if (state.todos.isNotEmpty()) TodoCardUI(state, onTodoChanged)
            state.code?.let { CodeCardUI(it) }
        }
    }
}

@Composable
private fun MissionCardUI(steps: List<MissionStep>) = CardBox("Mission") {
    steps.forEach { s ->
        BasicText(
            (if (s.ok) "✓  " else "✗  ") + s.label,
            modifier = Modifier.padding(vertical = 3.dp),
            style = TextStyle(
                color = if (s.ok) Accent else Danger,
                fontSize = 15.sp
            )
        )
    }
}

@Composable
private fun TodoCardUI(state: PanelState, onChanged: () -> Unit) = CardBox("To-do") {
    state.todos.forEachIndexed { i, item ->
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    state.todos[i] = item.copy(done = !item.done)
                    onChanged()                      // tap panna disk la save aagum
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                if (item.done) "☑" else "☐",
                style = TextStyle(color = Accent, fontSize = 18.sp)
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                item.text,
                style = TextStyle(
                    color = if (item.done) DoomMuted else DoomText,
                    fontSize = 15.sp,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null
                )
            )
        }
    }
}

@Composable
private fun CodeCardUI(c: CodeBlockState) = CardBox(c.language.ifBlank { "code" }) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .background(Color(0xFF030705), CardShape)
            .border(1.dp, DoomBorder, CardShape)
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        BasicText(
            c.code,
            softWrap = false,
            style = TextStyle(
                color = Color(0xFFB8F5C8),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        )
    }
}