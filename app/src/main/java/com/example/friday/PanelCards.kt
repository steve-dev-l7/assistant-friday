package com.example.friday

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Accent = Color(0xFF8AB4F8)

@Composable
private fun CardBox(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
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
            .background(Color(0x99101114), RoundedCornerShape(28.dp))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(28.dp))
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "FRIDAY", modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = Accent, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                )
            )
            BasicText(
                "✕",
                modifier = Modifier.clickable { onClose() }.padding(8.dp),
                style = TextStyle(color = Color.White, fontSize = 18.sp)
            )
        }
        Spacer(Modifier.height(8.dp))
        BasicText(state.transcript, style = TextStyle(color = Color.White, fontSize = 20.sp))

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
                color = if (s.ok) Color(0xFF81C995) else Color(0xFFF28B82),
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
                style = TextStyle(color = Color.White, fontSize = 18.sp)
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                item.text,
                style = TextStyle(
                    color = if (item.done) Color.Gray else Color.White,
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
            .background(Color(0xFF0B0C0F), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        BasicText(
            c.code,
            softWrap = false,
            style = TextStyle(
                color = Color(0xFFD7DAE0),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        )
    }
}