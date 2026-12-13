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
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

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
    onTodoChanged: () -> Unit,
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
        PanelContent(state, onTodoChanged, onClose)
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

    /** Rich content (chart / code / todo) irundha service konjam neram jaasthi open vaikkalaam */
    fun hasRichContent(): Boolean =
        state.chart != null || state.code != null || state.todos.isNotEmpty()

    // ---------------------------------------------------------------
    // Core helper: main thread la panel attach panni, block run panni, show pannum
    // ---------------------------------------------------------------
    private fun ui(block: () -> Unit) {
        handler.post {
            if (!canShow()) return@post
            handler.removeCallbacks(hideRunnable)
            attach()
            block()
            state.visible = true
        }
    }

    // ---------------------------------------------------------------
    // Transcript / lifecycle
    // ---------------------------------------------------------------
    fun setTranscript(text: String) = ui { state.transcript = text }

    fun clearCards() { handler.post { state.clearCards() } }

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

    // ---------------------------------------------------------------
    // Flowchart
    // ---------------------------------------------------------------
    fun showChart(chart: FlowChart): Boolean {
        if (!canShow()) return false
        ui { state.chart = chart }
        return true
    }

    // ---------------------------------------------------------------
    // Mission steps (tools run aagumbodhu ovvonnum log pannum)
    // ---------------------------------------------------------------
    fun logStep(label: String, ok: Boolean) = ui { state.mission.add(MissionStep(label, ok)) }

    // ---------------------------------------------------------------
    // Todo (disk la save aagum, overlay permission illa na kooda)
    // ---------------------------------------------------------------
    fun addTodos(items: List<String>): Int {
        val cur = TodoStore.load(context).toMutableList()
        items.forEach { t -> if (cur.none { it.text.equals(t, true) }) cur.add(TodoItem(t)) }
        TodoStore.save(context, cur)
        ui { state.todos.clear(); state.todos.addAll(cur) }
        return cur.size
    }

    fun showTodos(): Int {
        val cur = TodoStore.load(context)
        ui { state.todos.clear(); state.todos.addAll(cur) }
        return cur.size
    }

    fun completeTodo(query: String): String? {
        val cur = TodoStore.load(context).toMutableList()
        val i = cur.indexOfFirst { query.lowercase() in it.text.lowercase() }
        if (i < 0) return null
        cur[i] = cur[i].copy(done = true)
        TodoStore.save(context, cur)
        ui { state.todos.clear(); state.todos.addAll(cur) }
        return cur[i].text
    }

    // ---------------------------------------------------------------
    // Code viewer (FenceSplitter idhai call pannum)
    // ---------------------------------------------------------------
    fun beginCode(language: String) = ui { state.code = CodeBlockState(language) }

    fun appendCode(chunk: String) {
        handler.post { state.code?.let { it.code += chunk } }
    }

    fun endCode() {
        handler.post { state.code?.done = true }
    }

    // ---------------------------------------------------------------
    // Overlay window attach / detach
    // ---------------------------------------------------------------
    private fun attach() {
        if (view != null) return
        val o = OverlayOwner()
        val cv = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent {
                FridayPanelUI(
                    state = state,
                    onTodoChanged = { TodoStore.save(context, state.todos.toList()) },
                    onClose = { hide() }
                )
            }
        }
        o.start()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,   // touchable (✕, todo tap ku), keyboard focus edukkaadhu
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }                  // Gravity.TOP / BOTTOM um try pannalaam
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
        state.transcript = ""
        state.clearCards()
    }
}