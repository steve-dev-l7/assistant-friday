package com.example.friday

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.util.Log

class UserCommandExecutor(private val context: Context, private val listener: ExecutorFeedbackListener) {

    private val TAG = "UserCommandExecutor"

    private val deactivateRegex =
        Regex("^(hey\\s+)?(friday\\s+)?(deactivate|shut\\s*down|go\\s+to\\s+sleep|stop\\s+listening)\\b")

    private val enrollRegex = Regex("^(enroll|enrol|and roll|register|learn|train)\\s+(my\\s+)?voice")
    private val forgetRegex = Regex("^(forget|reset|delete|clear|remove)\\s+(my\\s+)?voice")

    private val reminderHandler = Handler(Looper.getMainLooper())

    private val contactsMap = HashMap<String, String>()

    interface ExecutorFeedbackListener {
        fun commandExecutorOnSpeak(text: String)
        fun commandExecutorOnUnknownQuery(rawCommand: String)
        fun commandExecutorOnDeactivate()
        fun commandExecutorOnEnrollVoice()
    }

    init {
        loadContactsToHashMap()
    }

    private fun loadContactsToHashMap(){
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)

        context.contentResolver.query(uri, projection, null, null, null)?.use {cursor ->
                val nameIndex =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext()) {
                    if (nameIndex != -1 && numberIndex != -1) {
                        val name =
                            cursor.getString(nameIndex)?.lowercase()?.replace("\\s+".toRegex(), "")
                                ?: ""
                        val number =
                            cursor.getString(numberIndex)?.replace("\\s+".toRegex(), "") ?: ""
                        if (name.isNotEmpty() && number.isNotEmpty()) {
                            contactsMap[name] = number
                        }
                    }
                }
        }
    }

    fun executeCommand(rawCommand: String) {
        val clean = rawCommand.lowercase().trim()

        // 1. Deactivate instant check
        if (deactivateRegex.containsMatchIn(clean)) {
            listener.commandExecutorOnDeactivate()
            return
        }

        val said = rawCommand.lowercase().trim().replace(Regex("[.!?,]+$"), "")
        if (enrollRegex.containsMatchIn(said)) { listener.commandExecutorOnEnrollVoice(); return }
        if (forgetRegex.containsMatchIn(said)) {
            SpeakerVerifier.clear(context)
            listener.commandExecutorOnSpeak("Voice profile deleted. I will wake up for anyone now.")
            return
        }



        // 4. Everything else -> LLM + tools
        listener.commandExecutorOnUnknownQuery(rawCommand)
    }
    fun toolMakeCall(name: String): Map<String, Any> {
        val number = getContactNumberByName(name)
            ?: return mapOf("status" to "error", "reason" to "No contact found for '$name'")
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                tm.placeCall(Uri.fromParts("tel", number, null), Bundle())
            } catch (e: SecurityException) {
                listener.commandExecutorOnSpeak("Call permission denied")
            } catch (e: Exception) {
                listener.commandExecutorOnSpeak("Something went wrong while trying to call")
            }
        }, 3500)   // model confirmation pesi mudiya time kudukkurom
        return mapOf("status" to "calling", "contact" to name)
    }

    fun toolSendMessage(recipient: String, body: String): Map<String, Any> {
        if (body.isBlank()) return mapOf("status" to "error", "reason" to "Message is empty")
        val number = getContactNumberByName(recipient)
            ?: return mapOf("status" to "error", "reason" to "No contact found for '$recipient'")
        return try {
            val sms = context.getSystemService(SmsManager::class.java)
            sms.sendMultipartTextMessage(number, null, sms.divideMessage(body), null, null)
            mapOf("status" to "sent", "recipient" to recipient)
        } catch (e: Exception) {
            Log.e(TAG, "SMS error: ${e.message}")
            mapOf("status" to "error", "reason" to "Could not send the SMS")
        }
    }

    fun toolOpenApp(appName: String): Map<String, Any> {
        val pkg = resolvePackage(appName)
            ?: return mapOf("status" to "error", "reason" to "Unknown app '$appName'")
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return mapOf("status" to "error", "reason" to "$appName is not installed")
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            mapOf("status" to "opened", "app" to appName)
        } catch (e: Exception) {
            mapOf("status" to "error", "reason" to "Failed to open $appName")
        }
    }

    fun toolSetReminder(task: String, time: String): Map<String, Any> {
        val absolute = Regex("(am|pm|:)", RegexOption.IGNORE_CASE).containsMatchIn(time)
        val trigger = (if (absolute) calculateAbsoluteTime(time) else calculateRelativeTime(time))
            ?: return mapOf("status" to "error", "reason" to "Could not understand the time '$time'")
        if (trigger - System.currentTimeMillis() <= 0)
            return mapOf("status" to "error", "reason" to "That time has already passed")
        scheduleAlarm(task, trigger)
        return mapOf("status" to "set", "task" to task, "time" to time)
    }

    fun toolGetDateTime(): Map<String, Any> {
        val now = java.util.Date()
        val loc = java.util.Locale.getDefault()
        return mapOf(
            "time" to java.text.SimpleDateFormat("hh:mm a", loc).format(now),
            "date" to java.text.SimpleDateFormat("EEEE, MMMM dd, yyyy", loc).format(now)
        )
    }

    private fun resolvePackage(appName: String): String? = when (appName.lowercase()) {
        // Social / Communication
        "whatsapp" -> "com.whatsapp"
        "instagram" -> "com.instagram.android"
        "facebook" -> "com.facebook.katana"
        "messenger" -> "com.facebook.orca"
        "twitter", "x" -> "com.twitter.android"
        "snapchat" -> "com.snapchat.android"
        "telegram" -> "org.telegram.messenger"
        "discord" -> "com.discord"
        "linkedin" -> "com.linkedin.android"
        "reddit" -> "com.reddit.frontpage"
        "pinterest" -> "com.pinterest"

        // Browsers / Google apps
        "chrome" -> "com.android.chrome"
        "youtube" -> "com.google.android.youtube"
        "gmail" -> "com.google.android.gm"
        "maps", "google maps" -> "com.google.android.apps.maps"
        "calendar" -> "com.google.android.calendar"
        "google docs", "docs" -> "com.google.android.apps.docs"

        // Music / Entertainment
        "spotify" -> "com.spotify.music"
        "netflix" -> "com.netflix.mediaclient"
        "prime video", "amazon prime" -> "com.amazon.avod.thirdpartyclient"
        "hotstar", "disney hotstar" -> "in.startv.hotstar"
        "youtube music" -> "com.google.android.apps.youtube.music"

        // Shopping / Food / Travel
        "amazon" -> "com.amazon.mShop.android.shopping"
        "flipkart" -> "com.flipkart.android"
        "zomato" -> "com.application.zomato"
        "swiggy" -> "in.swiggy.android"
        "uber" -> "com.ubercab"
        "ola" -> "com.olacabs.customer"
        "paytm" -> "net.one97.paytm"
        "phonepe" -> "com.phonepe.app"
        "google pay", "gpay" -> "com.google.android.apps.nbu.paisa.user"

        // Games
        "free fire" -> "com.dts.freefireth"
        "free fire max" -> "com.dts.freefiremax"
        "pubg", "pubg mobile" -> "com.tencent.ig"
        "bgmi" -> "com.pubg.imobile"
        "call of duty", "cod mobile" -> "com.activision.callofduty.shooter"
        "clash of clans" -> "com.supercell.clashofclans"
        "clash royale" -> "com.supercell.clashroyale"
        "minecraft" -> "com.mojang.minecraftpe"
        "roblox" -> "com.roblox.client"
        "genshin impact", "genshin" -> "com.miHoYo.GenshinImpact"

        // Utility
        "calculator" -> "com.android.calculator2"
        "gallery" -> "com.android.gallery3d"
        "camera" -> "com.android.camera2"

        else -> null
    }

    fun getContactNumberByName(targetName: String): String? {
        val rawTarget = targetName.lowercase().replace("\\s+".toRegex(), "")
        val phoneticTarget = phoneticNormalize(targetName)

        var bestMatchNumber: String? = null
        var highestScore = 0.0

        for ((originalName, number) in contactsMap) {
            val rawContact = originalName.lowercase().replace("\\s+".toRegex(), "")

            // TIER 1: Direct Raw Match (Exact spelling check)
            val rawScore = calculateSimilarity(rawTarget, rawContact)

            if (rawScore >= 0.8 && rawScore > highestScore) {
                highestScore = rawScore
                bestMatchNumber = number
                continue // 80% mela kedaichiduchu, so next contact check poga move aagalam
            }

            // TIER 2: Phonetic Match (Spelling thappa iruntha mattum ithu vela seiyum)
            // Kadir vs Kathir mathiri cases-kku ithu kaappathum
            val phoneticContact = phoneticNormalize(originalName)
            val phoneticScore = calculateSimilarity(phoneticTarget, phoneticContact)

            // Phonetic pandrathala strict ah 85% mela iruntha mattum edukkalam
            if (phoneticScore >= 0.85 && phoneticScore > highestScore) {
                highestScore = phoneticScore
                bestMatchNumber = number
            }
        }

        return bestMatchNumber
    }

    // 1. THE PHONETIC NORMALIZER (Sound Flattening)
    private fun phoneticNormalize(name: String): String {
        var str = name.lowercase().replace("\\s+".toRegex(), "") // Space and caps remove pandrom

        // Tamil/Indian English spelling confusions ah replace pandrom
        str = str.replace("sh", "s")
        str = str.replace("th", "t")
        str = str.replace("d", "t")   // kadir -> katir, kathir -> katir
        str = str.replace("g", "k")   // ganesh -> kanesh
        str = str.replace("b", "p")   // balu -> palu
        str = str.replace("ph", "f")
        str = str.replace("ee", "i")
        str = str.replace("oo", "u")

        // Double letters ah single letter ah aakurom (ex: sasi vs sassi -> sasi)
        str = str.replace(Regex("(.)\\1+"), "$1")

        return str
    }

    private fun calculateSimilarity(s1: String, s2: String) : Double {

        if (s1 == s2) return 1.0
        val maxLength = Math.max(s1.length, s2.length)

        if (maxLength == 0) return 1.0

        val costs = IntArray(s2.length + 1)
        for (i in 0..s1.length) {
            var lastValue = i
            for (j in 0..s2.length) {
                if (i == 0) {
                    costs[j] = j
                } else {
                    if (j > 0) {
                        var newValue = costs[j - 1]
                        if (s1[i - 1] != s2[j - 1]) {
                            newValue = Math.min(Math.min(newValue, lastValue), costs[j]) + 1
                        }
                        costs[j - 1] = lastValue
                        lastValue = newValue
                    }
                }
            }
            if (i > 0) costs[s2.length] = lastValue

        }
        val distance = costs[s2.length]
        return (maxLength - distance).toDouble() / maxLength.toDouble()
    }

    private fun normalizeName(name: String): String {
        val emojiRegex = Regex(
            "[\\p{So}\\p{Sk}\\p{Cn}\uD83C-\uDBFF\uDC00-\uDFFF\u200D\uFE0F]"
        )
        return name
            .replace(emojiRegex, "")
            .trim()
            .replace("\\s+".toRegex(), " ")
            .lowercase()
    }

    private fun scheduleAlarm(taskText: String, triggerTimeMillis: Long) {
        val delayMillis = triggerTimeMillis - System.currentTimeMillis()

        if (delayMillis <= 0) {
            listener.commandExecutorOnSpeak("That time already crossed, Sir!")
            return
        }

        val readableTime = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(triggerTimeMillis))

        reminderHandler.postDelayed({
            listener.commandExecutorOnSpeak("Hey sir, reminder: $taskText at $readableTime")
        }, delayMillis)

        Log.d(TAG, "Reminder set for '$taskText' after ${delayMillis}ms (at $readableTime)")
    }

    private fun calculateRelativeTime(timeText: String): Long? {
        val regex = Regex("(\\d+)\\s*(second|sec|minute|min|hour|hr)s?", RegexOption.IGNORE_CASE)
        val match = regex.find(timeText) ?: return null

        val value = match.groupValues[1].toLongOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()

        val millis = when {
            unit.startsWith("sec") -> value * 1000L
            unit.startsWith("min") -> value * 60 * 1000L
            unit.startsWith("hour") || unit.startsWith("hr") -> value * 60 * 60 * 1000L
            else -> return null
        }

        return System.currentTimeMillis() + millis
    }

    private fun calculateAbsoluteTime(timeText: String): Long? {
        val cleanText = timeText.trim().lowercase()
        val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?")
        val match = timeRegex.find(cleanText) ?: return null

        val hourStr = match.groupValues[1]
        val minuteStr = match.groupValues[2]
        val meridiem = match.groupValues[3].replace(".", "")

        var hour = hourStr.toIntOrNull() ?: return null
        val minute = if (minuteStr.isNotEmpty()) minuteStr.toIntOrNull() ?: 0 else 0

        if (meridiem == "pm" && hour != 12) {
            hour += 12
        } else if (meridiem == "am" && hour == 12) {
            hour = 0
        }

        if (hour !in 0..23 || minute !in 0..59) return null

        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }

        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }

        return calendar.timeInMillis
    }

    fun toolPlayMusic(query: String): Map<String, Any> {
        val music = FridayActions.music
            ?: return mapOf("status" to "error", "reason" to "player not ready")
        Log.d("FridayMusic", "toolPlayMusic called: query='$query', music=$music")
        val lib = MusicLibrary.tracks(context)
        Log.d("FridayMusic", "Tracks found: ${lib.size}")
        if (lib.isEmpty()) return mapOf("status" to "error",
            "reason" to "No music found. Check storage permission or music folders.")

        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            if (music.hasQueue) music.resume() else music.playShuffled(lib)
        } else {
            val byTitle = lib.firstOrNull { it.title.lowercase().contains(q) }
            val byMeta = lib.filter { q in it.artist.lowercase() || q in it.album.lowercase() }
            when {
                byTitle != null -> music.playShuffled(lib, first = byTitle)
                byMeta.isNotEmpty() -> music.playShuffled(byMeta)
                else -> {

                    return mapOf("status" to "error", "reason" to "No song, artist or album matches '$query'")
                }
            }
        }
        val t = music.current

        return mapOf("status" to "playing")
    }

    fun toolMusicControl(action: String): Map<String, Any> {
        val music = FridayActions.music
            ?: return mapOf("status" to "error", "reason" to "player not ready")
        when (action.lowercase().trim()) {
            "play" -> music.resume()
            "pause" -> music.pause()
            "stop" -> music.stop()
            "next" -> music.next()
            "previous", "prev" -> music.previous()
            "shuffle" -> music.playShuffled(MusicLibrary.tracks(context))
            else -> return mapOf("status" to "error", "reason" to "Unknown action '$action'")
        }
        return mapOf("status" to "ok", "action" to action)
    }
}