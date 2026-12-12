package com.example.friday

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.*
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

class PanelState {
    var visible by mutableStateOf(false)
    var transcript by mutableStateOf("")
    var chart by mutableStateOf<FlowChart?>(null)
}

// Activity illa, so Compose ku thevaiyaana owners naamae kudukkanum
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    init { controller.performAttach(); controller.performRestore(null) }
    fun start() { registry.currentState = Lifecycle.State.RESUMED }
    fun stop() { registry.currentState = Lifecycle.State.DESTROYED; viewModelStore.clear() }
}

enum class PanelCorner(val origin: TransformOrigin) {
    TOP_LEFT(TransformOrigin(0f, 0f)),
    TOP_RIGHT(TransformOrigin(1f, 0f)),
    BOTTOM_LEFT(TransformOrigin(0f, 1f)),
    BOTTOM_RIGHT(TransformOrigin(1f, 1f))
}

@Composable
fun FridayPanelUI(
    state: PanelState,
    corner: PanelCorner = PanelCorner.TOP_LEFT,   // indha corner anchor, angirundhu pull aagum
    onClose: () -> Unit
) {
    // first composition la false -> true pogum bodhu thaan enter animation guaranteed ah play aagum
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = state.visible

    AnimatedVisibility(
        visibleState = visibleState,
        enter = scaleIn(
            initialScale = 0.05f,
            transformOrigin = corner.origin,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
        ) + fadeIn(tween(150)),
        exit = scaleOut(
            targetScale = 0.05f,
            transformOrigin = corner.origin,
            animationSpec = tween(250, easing = FastOutLinearInEasing)
        ) + fadeOut(tween(200))
    ) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth()
                .background(Color(0x99101114), RoundedCornerShape(28.dp))
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    "FRIDAY", modifier = Modifier.weight(1f),
                    style = TextStyle(color = Color(0xFF8AB4F8), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                )
                BasicText(
                    "✕", modifier = Modifier.clickable { onClose() }.padding(8.dp),
                    style = TextStyle(color = Color.White, fontSize = 18.sp)
                )
            }
            Spacer(Modifier.height(8.dp))
            BasicText(state.transcript, style = TextStyle(color = Color.White, fontSize = 20.sp))

            state.chart?.let { chart ->
                Spacer(Modifier.height(16.dp))
                BasicText(chart.title, style = TextStyle(color = Color(0xFF8AB4F8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(14.dp))
                FlowchartView(chart)
            }
        }
    }
}

class FridayPanel(private val context: Context) {

    val state = PanelState()
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val hideRunnable = Runnable { hide() }

    fun canShow() = Settings.canDrawOverlays(context)

    fun setTranscript(text: String) {
        handler.post {
            if (!canShow()) return@post
            handler.removeCallbacks(hideRunnable)
            attach()
            state.transcript = text
            state.visible = true
        }
    }

    fun showChart(chart: FlowChart): Boolean {
        if (!canShow()) return false
        handler.post {
            handler.removeCallbacks(hideRunnable)
            attach()
            state.chart = chart
            state.visible = true
        }
        return true
    }

    fun clearChart() { handler.post { state.chart = null } }

    fun hideAfter(ms: Long) {
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, ms)
    }

    fun hide() {
        handler.post {
            handler.removeCallbacks(hideRunnable)
            state.visible = false
            handler.postDelayed({ if (!state.visible) detach() }, 400)   // exit animation mudiya
        }
    }

    private fun attach() {
        if (view != null) return
        val o = OverlayOwner()
        val cv = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent { FridayPanelUI(state) { hide() } }
        }
        o.start()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,     // touchable (✕ button ku), keyboard focus edukkaadhu
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }                    // Gravity.TOP / BOTTOM try pannalaam
        try {
            wm.addView(cv, lp)
            view = cv; owner = o
        } catch (e: Exception) {
            Log.e("FridayPanel", "addView failed", e)
            o.stop()
        }
    }

    private fun detach() {
        view?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        owner?.stop()
        view = null; owner = null
        state.chart = null
    }
}