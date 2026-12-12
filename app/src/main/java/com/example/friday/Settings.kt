package com.example.friday

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.ProgressDialog
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.util.Calendar

class Settings : AppCompatActivity() {

    companion object {
        // recommended single-set values for Gemma + tool calling
        private const val DEF_TEMP = 0.5f
        private const val DEF_TOP_P = 0.9f
        private const val DEF_TOP_K = 40
    }

    // one helper instead of three copy-pasted listeners
    private fun bindSeek(seek: SeekBar, label: TextView, format: (Int) -> String) {
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = format(progress)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        label.text = format(seek.progress)
    }

    @SuppressLint("MissingInflatedId", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val prefs = getSharedPreferences("User", MODE_PRIVATE)

        val etName = findViewById<EditText>(R.id.etName)
        val etMobile = findViewById<EditText>(R.id.etMobile)
        val etDob = findViewById<EditText>(R.id.etDob)

        val seekTemp = findViewById<SeekBar>(R.id.seekTemperature)
        val seekTopP = findViewById<SeekBar>(R.id.seekTopP)
        val seekTopK = findViewById<SeekBar>(R.id.seekTopK)
        val tvTemp = findViewById<TextView>(R.id.tvTempLabel)
        val tvTopP = findViewById<TextView>(R.id.tvTopPLabel)
        val tvTopK = findViewById<TextView>(R.id.tvTopKLabel)

        // ===== load user data =====
        etName.setText(prefs.getString("name", ""))
        etMobile.setText(prefs.getString("mobile", ""))
        etDob.setText(prefs.getString("dob", ""))

        etDob.setOnClickListener {
            val cal = Calendar.getInstance()
            DatePickerDialog(this, { _, y, m, d ->
                etDob.setText("%02d/%02d/%d".format(d, m + 1, y))
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                datePicker.maxDate = System.currentTimeMillis() // no future birthdays
            }.show()
        }

        // ===== sliders =====
        // set progress first, then bind, so labels show correct values on load
        seekTemp.progress = (prefs.getFloat("temperature", DEF_TEMP) * 100).toInt()
        seekTopP.progress = (prefs.getFloat("topP", DEF_TOP_P) * 100).toInt()
        seekTopK.progress = prefs.getInt("topK", DEF_TOP_K)

        bindSeek(seekTemp, tvTemp) { "Temperature: %.2f".format(it / 100f) }
        bindSeek(seekTopP, tvTopP) { "Top-P: %.2f".format(it / 100f) }
        bindSeek(seekTopK, tvTopK) { "Top-K: $it" }

        // ===== reset to recommended =====
        findViewById<TextView>(R.id.btnReset).setOnClickListener {
            seekTemp.progress = (DEF_TEMP * 100).toInt()
            seekTopP.progress = (DEF_TOP_P * 100).toInt()
            seekTopK.progress = DEF_TOP_K
        }

        // ===== save =====
        val btnSave = findViewById<TextView>(R.id.btnSave)
        btnSave.setOnClickListener {

            val name = etName.text.toString().trim()
            val mobile = etMobile.text.toString().trim()
            val dob = etDob.text.toString().trim()

            // validate BEFORE showing the dialog
            if (name.isEmpty()) {
                Toast.makeText(this, "Please enter your name", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (mobile.isNotEmpty() && mobile.length != 10) {
                Toast.makeText(this, "Mobile number is wrong", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            btnSave.isEnabled = false // stop double taps

            val dialog = ProgressDialog(this).apply {
                setTitle("Please wait")
                setMessage("Making changes")
                setCancelable(false)
                show()
            }

            prefs.edit {
                putString("name", name)
                putString("mobile", mobile)
                putString("dob", dob)
                putFloat("temperature", (seekTemp.progress / 100f).coerceIn(0.1f, 1.0f))
                putFloat("topP", (seekTopP.progress / 100f).coerceIn(0.1f, 1.0f))
                putInt("topK", seekTopK.progress.coerceAtLeast(1))
            }

            lifecycleScope.launch {
                try {
                    val modelPath = ModelAssetManager.getModelPath(applicationContext) { _, message ->
                        dialog.setMessage(message)
                    }

                    // restart Friday so new settings take effect
                    if (FridayBrain.isReady) {
                        FridayBrain.shutdown()
                    }
                    FridayBrain.initialize(applicationContext, modelPath)

                    dialog.dismiss()
                    startActivity(Intent(this@Settings, HomePage::class.java))
                    finish()
                } catch (e: Exception) {
                    dialog.dismiss()
                    btnSave.isEnabled = true
                    Toast.makeText(this@Settings, "Failed to save: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            // NO finish() here, it was cancelling the coroutine
        }
    }
}