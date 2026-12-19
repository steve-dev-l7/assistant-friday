package com.example.friday

import android.content.Context
import android.util.Log
import org.json.JSONObject
import kotlin.math.sqrt
import androidx.core.content.edit

/**
 * Vosk speaker model (vosk-model-spk) tharra voice vector ah compare pannum.
 * Profile SharedPreferences la save aagum. Profile illa na gate THIRANDHU irukkum (yaaru sonnaalum wake aagum).
 */
object SpeakerVerifier {

    private const val TAG = "SpeakerVerifier"
    private const val PREFS = "speaker"

    // Idhu ellam GUESS values. Logcat la frames/dist paathu calibrate pannunga.
    const val MIN_ENROLL_FRAMES = 50
    const val MIN_VERIFY_FRAMES = 30
    const val DEFAULT_MAX_DISTANCE = 0.65f

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- settings ----------------
    fun isEnabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, on: Boolean) = prefs(c).edit { putBoolean("enabled", on) }

    fun maxDistance(c: Context): Double =
        prefs(c).getFloat("maxDistance", DEFAULT_MAX_DISTANCE).toDouble()

    fun setMaxDistance(c: Context, d: Float) = prefs(c).edit { putFloat("maxDistance", d) }

    fun hasProfile(c: Context) = loadProfile(c) != null
    fun clear(c: Context) = prefs(c).edit { remove("profile") }

    // ---------------- vector helpers ----------------
    private fun normalize(v: DoubleArray): DoubleArray {
        var n = 0.0
        for (x in v) n += x * x
        n = sqrt(n) + 1e-9
        return DoubleArray(v.size) { v[it] / n }
    }

    /** Vosk final result JSON la irundhu vector. Romba short na null. */
    fun vectorOf(obj: JSONObject, minFrames: Int): DoubleArray? {
        val arr = obj.optJSONArray("spk") ?: return null
        val frames = obj.optInt("spk_frames", 0)
        if (frames < minFrames) {
            Log.d(TAG, "too short: frames=$frames (need $minFrames)")
            return null
        }
        return normalize(DoubleArray(arr.length()) { arr.getDouble(it) })
    }

    fun cosineDistance(a: DoubleArray, b: DoubleArray): Double {
        var dot = 0.0
        for (i in a.indices) dot += a[i] * b[i]
        return 1.0 - dot            // rendum normalized, so idhu podhum
    }

    // ---------------- profile ----------------
    fun saveProfile(c: Context, samples: List<DoubleArray>) {
        val dim = samples[0].size
        val avg = normalize(DoubleArray(dim) { i -> samples.sumOf { it[i] } / samples.size })
        prefs(c).edit { putString("profile", avg.joinToString(",")) }

        // calibration ku: ovvoru sample um profile kooda evvalavu distance
        val ds = samples.map { cosineDistance(it, avg) }
        Log.d(TAG, "profile saved. sample distances=${ds.map { "%.3f".format(it) }} max=${"%.3f".format(ds.max())}")
    }

    fun loadProfile(c: Context): DoubleArray? =
        prefs(c).getString("profile", null)
            ?.split(",")?.mapNotNull { it.toDoubleOrNull() }?.toDoubleArray()
            ?.takeIf { it.isNotEmpty() }

    /** true = wake aagalaam */
    fun verify(c: Context, resultJson: JSONObject): Boolean {
        if (!isEnabled(c)) return true
        val profile = loadProfile(c) ?: return true           // enroll aagala -> gate open
        val vec = vectorOf(resultJson, MIN_VERIFY_FRAMES) ?: return false
        if (vec.size != profile.size) return false
        val d = cosineDistance(vec, profile)
        val ok = d <= maxDistance(c)
        Log.d(TAG, "frames=${resultJson.optInt("spk_frames")} dist=${"%.3f".format(d)} max=${maxDistance(c)} -> ${if (ok) "OWNER" else "REJECTED"}")
        return ok
    }
}