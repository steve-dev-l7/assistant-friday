package com.example.friday

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// ---- DOOM palette ----
private val DoomGreen = Color(0xFF2ECC71)
private val DoomGlow = Color(0xFF7CFFB2)
private val DoomPanel = Color(0xFF0F2A18)
private val DoomBorder = Color(0xFF1F5A38)
private val DoomText = Color(0xFFC8F0D2)
private val DoomOnGreen = Color(0xFF04120A)
private val ArrowColor = Color(0xFF2ECC71).copy(alpha = 0.75f)

private val NodeShape = CutCornerShape(topStart = 0.dp, topEnd = 12.dp, bottomEnd = 0.dp, bottomStart = 12.dp)

data class FlowNode(val id: String, val label: String)
data class FlowChart(val title: String, val nodes: List<FlowNode>, val edges: List<Pair<String, String>>)

private val NODE_H = 44.dp
private val GAP_V = 26.dp
private data class Slot(val cx: Dp, val top: Dp, val w: Dp)

// longest-path leveling; cycle vandha kooda hang aagaadhu
private fun layoutLevels(chart: FlowChart): List<List<FlowNode>> {
    val level = HashMap<String, Int>()
    chart.nodes.forEach { level[it.id] = 0 }
    val maxLevel = chart.nodes.size - 1
    repeat(chart.nodes.size) {
        chart.edges.forEach { (a, b) ->
            val next = (level[a] ?: 0) + 1
            if (next <= maxLevel && next > (level[b] ?: 0)) level[b] = next
        }
    }
    return chart.nodes.groupBy { level[it.id] ?: 0 }.toSortedMap().values.toList()
}

private fun buildSlots(levels: List<List<FlowNode>>, width: Dp): Map<String, Slot> {
    val out = HashMap<String, Slot>()
    levels.forEachIndexed { li, row ->
        val cell = width / row.size
        row.forEachIndexed { ci, n ->
            out[n.id] = Slot(cell * (ci + 0.5f), (NODE_H + GAP_V) * li, minOf(cell - 12.dp, 150.dp))
        }
    }
    return out
}

@Composable
fun FlowchartView(chart: FlowChart, stepDelayMs: Long = 900L) {
    val levels = remember(chart) { layoutLevels(chart) }
    val index = remember(chart) { chart.nodes.mapIndexed { i, n -> n.id to i }.toMap() }
    var revealed by remember(chart) { mutableIntStateOf(0) }

    LaunchedEffect(chart) {
        delay(400)                                   // panel open animation mudiya wait
        for (i in 1..chart.nodes.size) { revealed = i; delay(stepDelayMs) }
    }

    val totalH = (NODE_H + GAP_V) * levels.size - GAP_V
    BoxWithConstraints(Modifier.fillMaxWidth().height(totalH)) {
        val slots = remember(chart, maxWidth) { buildSlots(levels, maxWidth) }

        Canvas(Modifier.fillMaxSize()) {
            chart.edges.forEach { (a, b) ->
                val sa = slots[a]; val sb = slots[b]
                val ia = index[a]; val ib = index[b]
                if (sa != null && sb != null && ia != null && ib != null && ia < revealed && ib < revealed) {
                    drawArrow(
                        Offset(sa.cx.toPx(), (sa.top + NODE_H).toPx()),
                        Offset(sb.cx.toPx(), sb.top.toPx()),
                        ArrowColor
                    )
                }
            }
        }

        chart.nodes.forEachIndexed { i, n ->
            val s = slots[n.id]
            if (s != null) {
                FlowNodeBox(
                    label = n.label, visible = i < revealed, active = i == revealed - 1,
                    modifier = Modifier.offset(x = s.cx - s.w / 2, y = s.top).width(s.w).height(NODE_H)
                )
            }
        }
    }
}

@Composable
private fun FlowNodeBox(label: String, visible: Boolean, active: Boolean, modifier: Modifier) {
    val p by animateFloatAsState(if (visible) 1f else 0f, tween(350), label = "node")
    val bg by animateColorAsState(if (active) DoomGreen else DoomPanel, tween(300), label = "bg")
    val border by animateColorAsState(if (active) DoomGlow else DoomBorder, tween(300), label = "border")
    val textColor = if (active) DoomOnGreen else DoomText

    Box(
        modifier
            .graphicsLayer { alpha = p; scaleX = 0.8f + 0.2f * p; scaleY = 0.8f + 0.2f * p }
            .background(bg, NodeShape)
            .border(1.dp, border, NodeShape),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label, maxLines = 2, modifier = Modifier.padding(horizontal = 8.dp),
            style = TextStyle(
                color = textColor, fontSize = 13.sp, textAlign = TextAlign.Center,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, color: Color) {
    val sw = 3.dp.toPx()
    drawLine(color, from, to, strokeWidth = sw, cap = StrokeCap.Round)
    val angle = atan2(to.y - from.y, to.x - from.x)
    val len = 10.dp.toPx()
    for (da in listOf(Math.PI * 5 / 6, -Math.PI * 5 / 6)) {
        val a = angle + da
        drawLine(color, to, Offset(to.x + len * cos(a).toFloat(), to.y + len * sin(a).toFloat()), strokeWidth = sw, cap = StrokeCap.Round)
    }
}