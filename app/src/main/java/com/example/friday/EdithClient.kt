package com.example.friday   // <-- unga package name ku maathunga

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Edith firmware support pannura commands (whitelist) */
enum class EdithMove(val key: String) {
    FORWARD("forward"), BACK("back"), LEFT("left"), RIGHT("right"), STOP("stop")
}

/** OLED eyes expressions */
enum class EdithExpression(val key: String) {
    NORMAL("normal"), HAPPY("happy"), SURPRISED("surprised"), SCARED("scared"), SLEEPY("sleepy")
}

/**
 * Edith kooda local WiFi (HTTP) la pesura class.
 * Internet ku edhuvum pogaadhu, ellame local network dhaan.
 *
 * Firmware endpoints:
 *   GET /status                 -> JSON (connected check)
 *   GET /cmd?c=forward&ms=300   -> move (ms kulla auto stop)
 *   GET /expr?e=happy           -> eyes expression
 *   GET /mode?m=manual | roam   -> remote control / auto roam
 *   GET /capture                -> JPEG photo (camera)
 */
class EdithClient(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("edith_prefs", Context.MODE_PRIVATE)

    /** Edith-oda IP (illa hostname). Controller screen la maathikalaam. */
    var host: String
        get() = prefs.getString("host", DEFAULT_HOST) ?: DEFAULT_HOST
        set(value) {
            prefs.edit().putString("host", value.trim()).apply()
        }

    private val baseUrl: String get() = "http://$host"

    // ---------- public API ----------

    /** null = Edith reach aagala. Illana status JSON (empty aanaalum connected dhaan). */
    suspend fun status(): JSONObject? {
        val body = get("/status", 1200) ?: return null
        return runCatching { JSONObject(body) }.getOrDefault(JSONObject())
    }

    suspend fun isConnected(): Boolean = status() != null

    /** ms = idhukku apparam Edith thaane stop aagum (safety). */
    suspend fun move(move: EdithMove, ms: Int = 300): Boolean =
        get("/cmd?c=${move.key}&ms=${ms.coerceIn(0, 1500)}") != null

    suspend fun expression(expr: EdithExpression): Boolean =
        get("/expr?e=${expr.key}") != null

    /** manual = true -> remote control mode, false -> Edith thaane roam pannum */
    suspend fun setMode(manual: Boolean): Boolean =
        get("/mode?m=${if (manual) "manual" else "roam"}") != null

    /** Face / object detection ku photo venumna (camera firmware add aanadhum) */
    suspend fun captureJpeg(): ByteArray? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = open("/capture", 3000)
            if (conn.responseCode == 200) conn.inputStream.use { it.readBytes() } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ---------- internal ----------

    private fun open(path: String, timeoutMs: Int): HttpURLConnection =
        (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
        }

    private suspend fun get(path: String, timeoutMs: Int = 800): String? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = open(path, timeoutMs)
                if (conn.responseCode == 200) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else null
            } catch (e: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    companion object {
        const val DEFAULT_HOST = "192.168.4.1"   // Edith AP mode default. Router/hotspot na Edith-oda IP podunga.

        /** Activity close aanaalum "stop" command anuppa use pannalaam */
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}