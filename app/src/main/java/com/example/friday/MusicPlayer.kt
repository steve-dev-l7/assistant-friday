package com.example.friday

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import androidx.core.content.ContextCompat
import android.graphics.RadialGradient
import android.graphics.Shader

class MusicPlayer(private val context: Context) {

    companion object {
        private const val TAG = "FridayMusic"
        private const val CHANNEL_ID = "friday_music"
        private const val NOTIF_ID = 102
        private const val ACT_TOGGLE = "com.example.friday.MUSIC_TOGGLE"
        private const val ACT_NEXT = "com.example.friday.MUSIC_NEXT"
        private const val ACT_PREV = "com.example.friday.MUSIC_PREV"
        private const val ACT_STOP = "com.example.friday.MUSIC_STOP"
        private const val PUBLISH_DEBOUNCE_MS = 80L
    }

    private val main = Handler(Looper.getMainLooper())
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    private var mp: MediaPlayer? = null
    @Volatile private var queue = emptyList<Track>()
    @Volatile private var index = 0
    private var prepared = false
    private var wantPlay = false        // user pause pannala
    private var voiceActive = false     // wake word vandha temporary hold
    private var focusHold = false       // call / vera app transient focus
    private var errors = 0

    private var session: MediaSession? = null
    private var receiverRegistered = false
    private var artBitmap: Bitmap? = null

    val current: Track? get() = queue.getOrNull(index)
    val hasQueue: Boolean get() = queue.isNotEmpty()
    val isPlaying: Boolean get() = wantPlay

    // Art illaadha songs ku kooda ELLA SIVA update la bitmap kudukkanum.
    // Illa na system pazhaya song oda photo ah vechukkum.
    private val placeholderArt: Bitmap by lazy {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF050A07.toInt())

        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                256f, 256f, 260f,
                intArrayOf(0x552ECC71, 0x00050A07), null, Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(256f, 256f, 260f, glow)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = 0xFF2ECC71.toInt()
        }
        c.drawCircle(256f, 256f, 190f, ring)

        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3DDC84.toInt()
            textSize = 240f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("\u266A", 256f, 340f, p)
        bmp
    }
    private fun art(): Bitmap = artBitmap ?: placeholderArt

    // ---------------------------------------------------------------
    // Notification buttons -> idhukku varum
    // ---------------------------------------------------------------
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                ACT_TOGGLE -> if (wantPlay) pause() else resume()
                ACT_NEXT -> next()
                ACT_PREV -> previous()
                ACT_STOP -> stop()
            }
        }
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener { change ->
            onMain {
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> { wantPlay = false; applyState(); requestPublish() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { focusHold = true; applyState(); requestPublish() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> mp?.setVolume(0.25f, 0.25f)
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        focusHold = false; mp?.setVolume(1f, 1f); applyState(); requestPublish()
                    }
                }
            }
        }.build()

    // ONE place la play/pause decide aagum
    private fun applyState() {
        val p = mp ?: return
        if (!prepared) return
        val shouldPlay = wantPlay && !voiceActive && !focusHold
        try {
            if (shouldPlay && !p.isPlaying) p.start()
            else if (!shouldPlay && p.isPlaying) p.pause()
        } catch (_: IllegalStateException) {}
    }

    private fun playAt(i: Int) {
        if (queue.isEmpty()) return
        index = ((i % queue.size) + queue.size) % queue.size
        mp?.release(); prepared = false
        wantPlay = true
        artBitmap = null                       // PAZHAYA photo ah FIRST clear pannunga
        am.requestAudioFocus(focusRequest)
        ensureSession()
        val track = queue[index]
        try {
            mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setOnPreparedListener {
                    prepared = true; errors = 0
                    applyState(); updateMetadata(); requestPublish()
                }
                setOnCompletionListener { playAt(index + 1) }
                setOnErrorListener { _, _, _ ->
                    if (++errors < 3) playAt(index + 1) else stop()
                    true
                }
                setDataSource(context, track.uri)
                prepareAsync()
            }
            updateMetadata()                   // pudhu title + placeholder art, udane
            requestPublish()
            loadArt(track)
        } catch (e: Exception) {
            Log.w(TAG, "playAt failed", e)
            if (++errors < 3) playAt(index + 1) else stop()
        }
    }

    // ---------------------------------------------------------------
    // Public controls
    // ---------------------------------------------------------------
    fun playShuffled(tracks: List<Track>, first: Track? = null) {
        val rest = tracks.filter { it != first }.shuffled()
        queue = if (first != null) listOf(first) + rest else rest
        index = 0
        onMain { playAt(0) }
    }

    fun resume() = onMain {
        if (mp == null) {                       // stop aanadhukku appuram resume
            if (queue.isNotEmpty()) playAt(index)
            return@onMain
        }
        wantPlay = true
        am.requestAudioFocus(focusRequest)
        applyState(); requestPublish()
    }

    fun pause() = onMain { wantPlay = false; applyState(); requestPublish() }
    fun next() = onMain { playAt(index + 1) }
    fun previous() = onMain { playAt(index - 1) }

    fun seekTo(ms: Long) = onMain {
        if (prepared) {
            try { mp?.seekTo(ms.toInt()) } catch (_: Exception) {}
            requestPublish()
        }
    }

    /** Playback niruthum. Session object ah release pannaama inactive aakkum (stale card varaadhu). */
    fun stop() = onMain {
        main.removeCallbacks(publishRunnable)   // pending update zombie notification aagaama
        wantPlay = false
        mp?.release(); mp = null; prepared = false
        am.abandonAudioFocusRequest(focusRequest)
        session?.let { s ->
            s.setPlaybackState(
                PlaybackState.Builder()
                    .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
                    .build()
            )
            s.isActive = false
        }
        nm.cancel(NOTIF_ID)
    }

    /** Service destroy aagumbodhu mattum. Full cleanup. */
    fun shutdown() = onMain {
        stop()
        session?.release()
        session = null
        if (receiverRegistered) {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    // wake word vandha -> pause; command mudinja -> resume (user pause pannala na)
    // session state touch pannala, appo notification flicker aagaadhu
    fun holdForVoice() = onMain { voiceActive = true; applyState() }
    fun releaseVoice() = onMain { voiceActive = false; applyState() }

    // ---------------------------------------------------------------
    // MediaSession + notification
    // ---------------------------------------------------------------
    private fun ensureSession() {
        val ch = NotificationChannel(CHANNEL_ID, "Friday Music", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)

        if (session == null) {
            session = MediaSession(context, "FridayMusic").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = resume()
                    override fun onPause() = pause()
                    override fun onSkipToNext() = next()
                    override fun onSkipToPrevious() = previous()
                    override fun onStop() = stop()
                    override fun onSeekTo(pos: Long) = seekTo(pos)
                }, main)
            }
        }
        session?.isActive = true

        if (!receiverRegistered) {
            val f = IntentFilter().apply {
                addAction(ACT_TOGGLE); addAction(ACT_NEXT); addAction(ACT_PREV); addAction(ACT_STOP)
            }
            ContextCompat.registerReceiver(context, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    private fun updateMetadata() {
        val s = session ?: return
        val t = current ?: return
        val dur = try { if (prepared) (mp?.duration ?: -1).toLong() else -1L } catch (_: Exception) { -1L }
        val bmp = art()
        s.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, t.id.toString())  // track maari matha therinjukum
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, t.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
                .putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, bmp)
                .build()
        )
    }

    // Album art background thread la load aagum. (artBitmap ah inga clear pannala, playAt la pannidichu)
    private fun loadArt(t: Track) {
        if (Build.VERSION.SDK_INT < 29) return
        Thread {
            val bmp = try {
                context.contentResolver.loadThumbnail(t.uri, Size(512, 512), null)
            } catch (_: Exception) { null }
            onMain {
                if (bmp != null && current?.id == t.id && session != null && mp != null) {
                    artBitmap = bmp
                    updateMetadata(); requestPublish()
                }
            }
        }.start()
    }

    // Pala updates oru nodila vandhaalum oru thadavai mattum notify pannum.
    // (Android per-app notification rate limit ku adhikam update aana last update drop aagidum)
    private val publishRunnable = Runnable { publishNow() }

    private fun requestPublish() {
        main.removeCallbacks(publishRunnable)
        main.postDelayed(publishRunnable, PUBLISH_DEBOUNCE_MS)
    }

    private fun publishNow() {
        val s = session ?: return
        if (mp == null) return                  // stop aana appuram notification varaadhu
        val playing = wantPlay && !focusHold
        val pos = try { if (prepared) (mp?.currentPosition ?: 0).toLong() else 0L } catch (_: Exception) { 0L }
        val state = when {
            !prepared -> PlaybackState.STATE_BUFFERING
            playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP or
                            PlaybackState.ACTION_SEEK_TO
                )
                .setState(state, pos, if (playing) 1f else 0f)
                .build()
        )
        Log.d(TAG, "publish title='${current?.title}' playing=$playing hasArt=${artBitmap != null}")
        try { nm.notify(NOTIF_ID, buildNotification(playing)) } catch (_: SecurityException) {}
    }

    private fun broadcast(act: String): PendingIntent = PendingIntent.getBroadcast(
        context, act.hashCode(), Intent(act).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(icon: Int, title: String, act: String): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(context, icon), title, broadcast(act)).build()

    private fun buildNotification(playing: Boolean): Notification {
        val t = current
        val b = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setColor(0xFF2ECC71.toInt())
            .setContentTitle(t?.title ?: "Friday Music")
            .setContentText(t?.artist.orEmpty())
            .setLargeIcon(art())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(playing)                         // pause la irundha swipe pannalaam
            .setDeleteIntent(broadcast(ACT_STOP))        // swipe pannina music stop
            .addAction(action(android.R.drawable.ic_media_previous, "Previous", ACT_PREV))
            .addAction(
                action(
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "Pause" else "Play", ACT_TOGGLE
                )
            )
            .addAction(action(android.R.drawable.ic_media_next, "Next", ACT_NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            b.setContentIntent(PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        return b.build()
    }
}