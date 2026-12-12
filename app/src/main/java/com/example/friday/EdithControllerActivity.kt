package com.example.friday   // <-- unga package name ku maathunga

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Edith remote controller.
 * - D-pad: button pidichi vechirukkum bodhu mattum Edith pogum, vittaa stop.
 * - Expression buttons: eyes maathalaam.
 * - "Auto roam" switch: ON na Edith thaane roam pannum, OFF na neenga control.
 */
class EdithControllerActivity : AppCompatActivity() {

    private lateinit var client: EdithClient
    private lateinit var statusText: TextView
    private lateinit var switchRoam: SwitchCompat
    private var holdJob: Job? = null

    private val controlIds = listOf(
        R.id.btnForward, R.id.btnBack, R.id.btnLeft, R.id.btnRight, R.id.btnStop
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edith_controller)

        client = EdithClient(this)
        statusText = findViewById(R.id.edithStatusText)
        switchRoam = findViewById(R.id.switchRoam)

        // D-pad (hold to move)
        bindHold(R.id.btnForward, EdithMove.FORWARD)
        bindHold(R.id.btnBack, EdithMove.BACK)
        bindHold(R.id.btnLeft, EdithMove.LEFT)
        bindHold(R.id.btnRight, EdithMove.RIGHT)
        findViewById<View>(R.id.btnStop).setOnClickListener { stopHold(sendStop = true) }

        // Expressions
        bindExpression(R.id.exprNormal, EdithExpression.NORMAL)
        bindExpression(R.id.exprHappy, EdithExpression.HAPPY)
        bindExpression(R.id.exprSurprised, EdithExpression.SURPRISED)
        bindExpression(R.id.exprScared, EdithExpression.SCARED)
        bindExpression(R.id.exprSleepy, EdithExpression.SLEEPY)

        // Auto roam switch
        switchRoam.setOnCheckedChangeListener { _, roam ->
            stopHold(sendStop = true)
            setControlsEnabled(!roam)
            lifecycleScope.launch { client.setMode(manual = !roam) }
        }

        findViewById<View>(R.id.btnEdithIp).setOnClickListener { showIpDialog() }
        statusText.setOnClickListener { lifecycleScope.launch { connectAndTakeControl() } }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { connectAndTakeControl() }
    }

    override fun onStop() {
        super.onStop()
        stopHold(sendStop = false)
        // Screen close aanaalum Edith ah nikka vechi, thirumba roam mode ku maathidum
        EdithClient.appScope.launch {
            client.move(EdithMove.STOP, 0)
            client.setMode(manual = false)
        }
    }

    // ---------- connection ----------

    private suspend fun connectAndTakeControl() {
        statusText.text = "Connecting to ${client.host} ..."
        val ok = client.isConnected()
        if (ok) {
            client.setMode(manual = !switchRoam.isChecked)
            statusText.text = "Connected ✓   ${client.host}"
        } else {
            statusText.text = "Not connected ✗   (tap to retry)"
        }
        setControlsEnabled(ok && !switchRoam.isChecked)
    }

    private fun setControlsEnabled(enabled: Boolean) {
        controlIds.forEach {
            findViewById<View>(it).apply {
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.4f
            }
        }
    }

    // ---------- controls ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun bindHold(viewId: Int, move: EdithMove) {
        findViewById<View>(viewId).setOnTouchListener { v, ev ->
            if (!v.isEnabled) return@setOnTouchListener true
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.alpha = 0.6f
                    startHold(move)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    if (ev.action == MotionEvent.ACTION_UP) v.performClick()
                    stopHold(sendStop = true)
                }
            }
            true
        }
    }

    /** Pidichi irukkum varaikum every 200ms command anuppum. App hang aanaalum Edith 300ms la thaane stop aagum. */
    private fun startHold(move: EdithMove) {
        holdJob?.cancel()
        holdJob = lifecycleScope.launch {
            while (isActive) {
                client.move(move, 300)
                delay(200)
            }
        }
    }

    private fun stopHold(sendStop: Boolean) {
        holdJob?.cancel()
        holdJob = null
        if (sendStop) lifecycleScope.launch { client.move(EdithMove.STOP, 0) }
    }

    private fun bindExpression(viewId: Int, expr: EdithExpression) {
        findViewById<View>(viewId).setOnClickListener {
            lifecycleScope.launch { client.expression(expr) }
        }
    }

    private fun showIpDialog() {
        val input = EditText(this).apply {
            setText(client.host)
            hint = "192.168.x.x"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle("Edith IP address")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                client.host = input.text.toString()
                lifecycleScope.launch { connectAndTakeControl() }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}