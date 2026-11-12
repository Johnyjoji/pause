package com.pause.app

import android.app.Activity
import android.content.res.ColorStateList
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/**
 * Pick which part(s) of one song to play on the stop screen. No parts = the whole song. With several
 * parts they play one after another, then start over. The preview uses the same player as the real
 * stop screen, so what you hear here is what you get.
 */
class SongPartsActivity : Activity() {

    companion object {
        const val EXTRA_ID = "song_id"
        private const val MIN_GAP = 2 // seconds: the shortest part you can add
        private const val DEFAULT_LEN = 20 // seconds: how long a new part starts out
    }

    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    private val match = LinearLayout.LayoutParams.MATCH_PARENT

    private lateinit var song: Song
    private var maxSec = 0
    private var startSec = 0
    private var endSec = 0

    /** Which preview is playing: "new", "all", or "p<index>". */
    private var playingKey: String? = null

    private lateinit var partList: LinearLayout
    private lateinit var allLink: TextView
    private lateinit var startTime: TextView
    private lateinit var endTime: TextView
    private lateinit var lenText: TextView
    private lateinit var startBar: SeekBar
    private lateinit var endBar: SeekBar
    private lateinit var playNew: TextView

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)
        val s = if (id == null) null else Prefs.songById(this, id)
        if (s == null) {
            finish()
            return
        }
        song = s

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Ui.PAPER)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(24), dp(20), dp(24), dp(48))
        scroll.addView(root)

        val back = Ui.text(this, "‹  Back", 15f, Ui.INK_SOFT, Ui.SERIF)
        back.setPadding(0, dp(8), dp(16), dp(8))
        back.setOnClickListener { finish() }
        root.addTo(back, 0, wrap)

        val title = Ui.text(this, song.name, 28f, Ui.INK, Ui.SERIF_BOLD)
        title.maxLines = 2
        title.ellipsize = TextUtils.TruncateAt.END
        root.addTo(title, 14)

        val deck = Ui.text(
            this,
            "Choose the parts of this song to play on the stop screen. With none chosen, the whole song plays. " +
                "With several, they play one after another, then start over.",
            14.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC
        )
        deck.setLineSpacing(0f, 1.1f)
        root.addTo(deck, 8)

        val durationMs = readDuration(Uri.parse(song.uri))
        maxSec = (durationMs / 1000L).toInt()
        if (maxSec < MIN_GAP + 1) {
            root.addTo(
                Ui.text(
                    this, "Pause couldn't read how long this song is, so it can only play in full.",
                    15f, Ui.RED, Ui.SERIF
                ), 28
            )
            setContentView(scroll)
            return
        }

        // ---- the parts you've chosen --------------------------------------------------------
        root.rule(1f, 32, Ui.HAIR)
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(Ui.text(this, "Your parts", 22f, Ui.INK, Ui.SERIF_BOLD), lp(0, wrap, 1f))
        allLink = Ui.text(this, "Play all", 14f, Ui.INK, Ui.SERIF)
        allLink.setPadding(dp(12), dp(8), 0, dp(8))
        allLink.setOnClickListener { togglePlay("all", song.parts) }
        head.addView(allLink)
        root.addTo(head, 16)

        partList = LinearLayout(this)
        partList.orientation = LinearLayout.VERTICAL
        root.addTo(partList, 6)

        // ---- add a part --------------------------------------------------------------------
        root.rule(1f, 32, Ui.HAIR)
        root.addTo(Ui.text(this, "Add a part", 22f, Ui.INK, Ui.SERIF_BOLD), 16)

        endSec = minOf(maxSec, DEFAULT_LEN)

        startTime = adjustRow(root, "Starts at", { setStart(startSec - 1) }, { setStart(startSec + 1) }, 16)
        startBar = slider(root) { setStart(it) }
        endTime = adjustRow(root, "Ends at", { setEnd(endSec - 1) }, { setEnd(endSec + 1) }, 14)
        endBar = slider(root) { setEnd(it) }

        lenText = Ui.text(this, "", 14f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
        root.addTo(lenText, 10)

        val buttons = LinearLayout(this)
        buttons.orientation = LinearLayout.HORIZONTAL
        playNew = Ui.button(this, "Play", false) {
            togglePlay("new", listOf(Part(startSec * 1000L, endSec * 1000L)))
        }
        buttons.addView(playNew, lp(0, wrap, 1f))
        val gap = View(this)
        buttons.addView(gap, lp(dp(12), 1))
        buttons.addView(Ui.button(this, "Add this part", true) { addPart() }, lp(0, wrap, 1f))
        root.addTo(buttons, 16)

        refreshNew()
        renderParts()
        setContentView(scroll)
    }

    override fun onPause() {
        super.onPause()
        if (playingKey != null) MusicPlayer.stop()
        playingKey = null
    }

    // ---- the "add a part" controls ------------------------------------------------------------

    /** A label with the time on the right and small -1s / +1s nudges. Returns the time text. */
    private fun adjustRow(
        root: LinearLayout, label: String, minus: () -> Unit, plus: () -> Unit, topDp: Int
    ): TextView {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(Ui.text(this, label, 16f, Ui.INK, Ui.SERIF), lp(0, wrap, 1f))
        val time = Ui.text(this, "0:00", 17f, Ui.INK, Ui.SERIF_BOLD)
        row.addView(time)
        val m = Ui.text(this, "−1s", 14f, Ui.INK_SOFT, Ui.SERIF)
        m.setPadding(dp(14), dp(8), dp(6), dp(8))
        m.setOnClickListener { minus() }
        row.addView(m)
        val p = Ui.text(this, "+1s", 14f, Ui.INK_SOFT, Ui.SERIF)
        p.setPadding(dp(6), dp(8), 0, dp(8))
        p.setOnClickListener { plus() }
        row.addView(p)
        root.addTo(row, topDp)
        return time
    }

    private fun slider(root: LinearLayout, onChange: (Int) -> Unit): SeekBar {
        val bar = SeekBar(this)
        bar.max = maxSec
        bar.progressTintList = ColorStateList.valueOf(Ui.INK)
        bar.progressBackgroundTintList = ColorStateList.valueOf(Ui.HAIR)
        bar.thumbTintList = ColorStateList.valueOf(Ui.INK)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        root.addTo(bar, 2)
        return bar
    }

    private fun setStart(v: Int) {
        stopNewPreview()
        startSec = v.coerceIn(0, maxSec - MIN_GAP)
        if (endSec < startSec + MIN_GAP) endSec = startSec + MIN_GAP
        refreshNew()
    }

    private fun setEnd(v: Int) {
        stopNewPreview()
        endSec = v.coerceIn(MIN_GAP, maxSec)
        if (startSec > endSec - MIN_GAP) startSec = endSec - MIN_GAP
        refreshNew()
    }

    private fun refreshNew() {
        startBar.progress = startSec
        endBar.progress = endSec
        startTime.text = Ui.clock(startSec * 1000L)
        endTime.text = Ui.clock(endSec * 1000L)
        lenText.text = "This part is ${Ui.clock((endSec - startSec) * 1000L)} long"
        playNew.text = if (playingKey == "new") "Stop" else "Play"
    }

    private fun addPart() {
        stopPreview()
        val next = song.parts + Part(startSec * 1000L, endSec * 1000L)
        save(next)
        Toast.makeText(this, "Part added", Toast.LENGTH_SHORT).show()
        // Suggest the stretch after the one just added, ready for another.
        startSec = minOf(endSec, maxSec - MIN_GAP)
        endSec = minOf(maxSec, startSec + DEFAULT_LEN)
        refreshNew()
        renderParts()
    }

    // ---- the list of parts --------------------------------------------------------------------

    private fun save(parts: List<Part>) {
        Prefs.setSongParts(this, song.id, parts)
        song = song.copy(parts = parts)
    }

    private fun renderParts() {
        partList.removeAllViews()
        allLink.visibility = if (song.parts.size > 1) View.VISIBLE else View.GONE
        allLink.text = if (playingKey == "all") "Stop" else "Play all"

        if (song.parts.isEmpty()) {
            partList.addTo(
                Ui.text(this, "None yet. The whole song plays.", 15f, Ui.INK_SOFT, Ui.SERIF_ITALIC), 6
            )
            return
        }
        song.parts.forEachIndexed { i, p ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(4), 0, dp(4))

            val key = "p$i"
            val play = Ui.text(this, if (playingKey == key) "■" else "▶︎", 18f, Ui.INK, Ui.SERIF_BOLD)
            play.gravity = Gravity.CENTER
            play.setPadding(dp(2), dp(10), dp(16), dp(10))
            play.setOnClickListener { togglePlay(key, listOf(p)) }
            row.addView(play)

            val range = Ui.text(this, "${Ui.clock(p.startMs)} – ${Ui.clock(p.endMs)}", 16f, Ui.INK, Ui.SERIF)
            row.addView(range)
            val len = Ui.text(this, "   ${Ui.clock(p.endMs - p.startMs)}", 14f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
            row.addView(len, lp(0, wrap, 1f))

            val del = Ui.text(this, "Remove", 13.5f, Ui.RED, Ui.SERIF)
            del.setPadding(dp(12), dp(10), 0, dp(10))
            del.setOnClickListener {
                stopPreview()
                val l = song.parts.toMutableList()
                if (i < l.size) l.removeAt(i)
                save(l)
                renderParts()
            }
            row.addView(del)

            partList.addView(row, lp(match, wrap))
            partList.rule(1f, 0, Ui.HAIR)
        }
    }

    // ---- previewing ---------------------------------------------------------------------------

    private fun togglePlay(key: String, parts: List<Part>) {
        if (playingKey == key) {
            MusicPlayer.stop()
            playingKey = null
        } else {
            MusicPlayer.start(this, song.uri, true, parts)
            playingKey = key
        }
        refreshNew()
        renderParts()
    }

    private fun stopPreview() {
        if (playingKey != null) {
            MusicPlayer.stop()
            playingKey = null
            refreshNew()
            renderParts()
        }
    }

    /** Moving a slider changes what "Play" would play, so a running preview of it stops. */
    private fun stopNewPreview() {
        if (playingKey == "new") {
            MusicPlayer.stop()
            playingKey = null
        }
    }

    private fun readDuration(uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(this, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
            }
        }
    }
}
