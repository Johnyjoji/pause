package com.pause.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri

/**
 * Plays the nudge music (a song you added, or the built-in calm loop) and takes audio focus so the
 * reel underneath pauses. Nothing runs until start() is called and everything is released in stop().
 */
object MusicPlayer {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var audio: AudioManager? = null

    val isPlaying: Boolean get() = player != null

    /** [uri] is a song's address, or null for the built-in calm loop. */
    fun start(context: Context, uri: String?, playMusic: Boolean = Prefs.musicEnabled(context)) {
        stop()
        val app = context.applicationContext
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio = am

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        // Asking for focus makes Instagram pause its reel while the nudge is on screen.
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { }
            .build()
        am.requestAudioFocus(req)
        focus = req

        if (playMusic) player = build(app, attrs, uri)
    }

    fun stop() {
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

    private fun build(app: Context, attrs: AudioAttributes, uri: String?): MediaPlayer? {
        if (uri != null) {
            val chosen = prepare(attrs) { it.setDataSource(app, Uri.parse(uri)) }
            if (chosen != null) return chosen
        }
        // Built-in loop: used when no song is set, or when the chosen file can't be opened any more.
        return prepare(attrs) {
            val afd = app.resources.openRawResourceFd(R.raw.calm_loop)
            try {
                it.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                afd.close()
            }
        }
    }

    private fun prepare(attrs: AudioAttributes, source: (MediaPlayer) -> Unit): MediaPlayer? {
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
                true
            }
            m.setOnPreparedListener { it.start() }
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
}
