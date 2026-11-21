package com.pause.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Plays the stop-screen music (a song you added, or the built-in calm loop) and takes audio focus.
 * Nothing runs until start() is called and everything is released in stop().
 *
 * A song can have chosen [Part]s. They play one after another and then start over, each with a short
 * fade in and out so the cuts don't click. While parts are playing a small 80 ms timer watches the
 * position; it only exists while the stop screen (or a preview) is playing.
 */
object MusicPlayer {
    private const val FADE_MS = 400L
    private const val TICK_MS = 80L
    private const val MIN_PART_MS = 500L

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var audio: AudioManager? = null

    private val handler = Handler(Looper.getMainLooper())
    private var parts: List<Part> = emptyList()
    private var partIndex = 0
    private var seeking = false
    private var seekAt = 0L

    val isPlaying: Boolean get() = player != null

    /** The song being played (null for the built-in loop). The stop screen reads it to find the cover. */
    var currentUri: String? = null
        private set

    /** How many chosen parts the song has (0 when the whole song plays). */
    val partCount: Int get() = parts.size

    /** (where you are, how long) in milliseconds: within the current part, or in the whole song. */
    fun timeline(): Pair<Long, Long> {
        val m = player ?: return Pair(0L, 0L)
        return try {
            val pos = m.currentPosition.toLong()
            val part = parts.getOrNull(partIndex)
            if (part != null) {
                val len = part.endMs - part.startMs
                Pair((pos - part.startMs).coerceIn(0L, len), len)
            } else {
                Pair(pos.coerceAtLeast(0L), m.duration.toLong().coerceAtLeast(0L))
            }
        } catch (e: Exception) {
            Pair(0L, 0L)
        }
    }

    /** Starts the song (or the current part) again. */
    fun restart() {
        val m = player ?: return
        try {
            if (parts.isNotEmpty()) {
                playPart(m)
                paused = false
            } else {
                m.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
                if (!paused && !m.isPlaying) m.start()
            }
        } catch (e: Exception) {
        }
    }

    /** Jumps to the next (or previous) chosen part. Does nothing unless there are two or more. */
    fun skipPart(forward: Boolean) {
        val m = player ?: return
        if (parts.size < 2) return
        partIndex = (partIndex + (if (forward) 1 else parts.size - 1)) % parts.size
        try {
            playPart(m)
            paused = false
        } catch (e: Exception) {
        }
    }

    /** True while the stop-screen music has been paused with the Music tab's button. */
    var paused = false
        private set

    /** Pauses or resumes the music (the stop screen's Music tab). Returns true if it is paused now. */
    fun togglePause(): Boolean {
        val p = player ?: return paused
        try {
            if (paused) {
                p.start()
                paused = false
            } else {
                p.pause()
                paused = true
            }
        } catch (e: Exception) {
        }
        return paused
    }

    /**
     * [uri] is a song's address, or null for the built-in calm loop. [parts] are the stretches of that
     * song to play; empty means the whole song, looped.
     */
    fun start(
        context: Context,
        uri: String?,
        playMusic: Boolean = Prefs.musicEnabled(context),
        parts: List<Part> = emptyList()
    ) {
        stop()
        paused = false
        currentUri = uri
        val app = context.applicationContext
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio = am

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        // Takes audio focus from apps that listen for it. (Instagram doesn't, which is why the stop screen
        // is a full screen of its own: that is what actually pauses it.)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { }
            .build()
        am.requestAudioFocus(req)
        focus = req

        if (playMusic) player = build(app, attrs, uri, parts)
    }

    fun stop() {
        paused = false
        currentUri = null
        handler.removeCallbacks(ticker)
        parts = emptyList()
        partIndex = 0
        seeking = false

        val p = player
        player = null
        if (p != null) {
            try {
                p.stop()
            } catch (e: Exception) {
            }
            try {
                p.release()
            } catch (e: Exception) {
            }
        }
        val f = focus
        focus = null
        if (f != null) audio?.abandonAudioFocusRequest(f)
    }

    private fun build(app: Context, attrs: AudioAttributes, uri: String?, wanted: List<Part>): MediaPlayer? {
        if (uri != null) {
            val chosen = prepare(attrs, wanted) { it.setDataSource(app, Uri.parse(uri)) }
            if (chosen != null) return chosen
        }
        // Built-in loop: used when no song is set, or when the chosen file can't be opened any more.
        return prepare(attrs, emptyList()) {
            val afd = app.resources.openRawResourceFd(R.raw.calm_loop)
            try {
                it.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                afd.close()
            }
        }
    }

    private fun prepare(attrs: AudioAttributes, wanted: List<Part>, source: (MediaPlayer) -> Unit): MediaPlayer? {
        val m = MediaPlayer()
        return try {
            m.setAudioAttributes(attrs)
            source(m)
            m.isLooping = true
            m.setOnErrorListener { mp, _, _ ->
                try {
                    mp.release()
                } catch (e: Exception) {
                }
                if (player === mp) player = null
                handler.removeCallbacks(ticker)
                true
            }
            m.setOnSeekCompleteListener { seeking = false }
            // Only reached while playing parts (a looping player never completes): go on to the next part.
            m.setOnCompletionListener { if (parts.isNotEmpty()) nextPart(it) }
            m.setOnPreparedListener { onPrepared(it, wanted) }
            m.prepareAsync()
            m
        } catch (e: Exception) {
            try {
                m.release()
            } catch (e2: Exception) {
            }
            null
        }
    }

    private fun onPrepared(m: MediaPlayer, wanted: List<Part>) {
        val dur = try {
            m.duration.toLong()
        } catch (e: Exception) {
            0L
        }
        // Keep each part inside the real length of the file and drop any that are too short to hear.
        val usable = if (dur <= 0L) emptyList() else wanted
            .map { Part(it.startMs.coerceIn(0L, dur), it.endMs.coerceIn(0L, dur)) }
            .filter { it.endMs - it.startMs >= MIN_PART_MS }

        if (usable.isEmpty()) {
            m.start() // the whole song, looping
            return
        }
        m.isLooping = false
        parts = usable
        partIndex = 0
        playPart(m)
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, TICK_MS)
    }

    private fun playPart(m: MediaPlayer) {
        val p = parts.getOrNull(partIndex) ?: return
        seeking = true
        seekAt = SystemClock.elapsedRealtime()
        try {
            m.setVolume(0f, 0f) // the fade-in raises it again
            m.seekTo(p.startMs, MediaPlayer.SEEK_CLOSEST) // seekTo(long, int) exists from Android 8 (our minimum)
            if (!m.isPlaying) m.start()
        } catch (e: Exception) {
            seeking = false
        }
    }

    private fun nextPart(m: MediaPlayer) {
        if (parts.isEmpty()) return
        partIndex = (partIndex + 1) % parts.size
        playPart(m)
    }

    private val ticker: Runnable = object : Runnable {
        override fun run() {
            val m = player
            if (m == null || parts.isEmpty()) return
            // A seek that never reports back must not freeze the music.
            if (seeking && SystemClock.elapsedRealtime() - seekAt > 1500L) seeking = false
            if (!seeking) {
                try {
                    val part = parts[partIndex]
                    val pos = m.currentPosition.toLong()
                    if (pos >= part.endMs) {
                        nextPart(m)
                    } else {
                        val fadeIn = (pos - part.startMs).toFloat() / FADE_MS
                        val fadeOut = (part.endMs - pos).toFloat() / FADE_MS
                        val v = minOf(1f, fadeIn, fadeOut).coerceIn(0f, 1f)
                        m.setVolume(v, v)
                    }
                } catch (e: Exception) {
                }
            }
            handler.postDelayed(this, TICK_MS)
        }
    }
}
