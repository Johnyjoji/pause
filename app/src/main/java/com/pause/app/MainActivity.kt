package com.pause.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/** The settings screen: plain type on paper. A title, then one quiet section after another. */
class MainActivity : Activity() {

    private val reqSongs = 42
    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    private val match = LinearLayout.LayoutParams.MATCH_PARENT

    private lateinit var statusWord: TextView
    private lateinit var statusSub: TextView
    private lateinit var statusBtn: TextView
    private lateinit var helpBox: TextView
    private lateinit var statLine: TextView
    private lateinit var payLink: TextView

    private lateinit var batteryRow: TextView
    private lateinit var batteryBtn: TextView
    private lateinit var keepBody: LinearLayout
    private lateinit var keepArrow: TextView

    private lateinit var quoteList: LinearLayout
    private lateinit var songList: LinearLayout
    private lateinit var lastLeftNote: TextView
    private lateinit var blockedBox: LinearLayout

    /** Which song row is playing its preview: a song id, or "builtin". */
    private var previewKey: String? = null

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        buildHeader(root)
        buildQuotes(root)
        buildSongs(root)
        buildTiming(root)
        buildApps(root)
        buildKeepAlive(root)
        buildFooter(root)

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshKeepAlive()
        refreshStats()
        renderQuotes()
        renderSongs()
        refreshLastLeft()
        refreshBlocked()
    }

    override fun onPause() {
        super.onPause()
        // Only stop a song preview from the list below. The stop-screen preview plays through the same
        // player while its own screen is open, and opening that screen pauses this one.
        if (previewKey != null) MusicPlayer.stop()
        previewKey = null
        renderSongs()
    }

    // ---- building blocks ----------------------------------------------------------------------

    /** A section: a hairline, a headline, an optional one-line note, then the body. */
    private fun section(root: LinearLayout, headline: String, deck: String? = null): LinearLayout {
        root.rule(1f, 40, Ui.HAIR)
        root.addTo(Ui.text(this, headline, 24f, Ui.INK, Ui.SERIF_BOLD), 16)
        if (deck != null) {
            val t = Ui.text(this, deck, 14.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
            t.setLineSpacing(0f, 1.1f)
            root.addTo(t, 4)
        }
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        root.addTo(body, 14)
        return body
    }

    private fun toggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(10))
        row.addView(Ui.text(this, label, 16f, Ui.INK, Ui.SERIF), lp(0, wrap, 1f))
        row.addView(Ui.toggle(this, checked, onChange))
        return row
    }

    private fun sliderRow(
        label: String, minV: Int, maxV: Int, value: Int, unit: String, onChange: (Int) -> Unit
    ): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val valueText = Ui.text(this, "$value $unit", 14f, Ui.INK_SOFT, Ui.SERIF)
        head.addView(Ui.text(this, label, 16f, Ui.INK, Ui.SERIF), lp(0, wrap, 1f))
        head.addView(valueText)

        val bar = SeekBar(this)
        bar.max = maxV - minV
        bar.progress = value - minV
        bar.progressTintList = ColorStateList.valueOf(Ui.INK)
        bar.progressBackgroundTintList = ColorStateList.valueOf(Ui.HAIR)
        bar.thumbTintList = ColorStateList.valueOf(Ui.INK)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                valueText.text = "${p + minV} $unit"
                if (fromUser) onChange(p + minV)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        col.addView(head)
        col.addView(bar)
        return col
    }

    /** Small tappable text, underlined. */
    private fun link(text: String, color: Int = Ui.INK_SOFT, onClick: () -> Unit): TextView {
        val t = Ui.text(this, text, 14f, color, Ui.SERIF)
        t.paintFlags = t.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        t.setPadding(0, dp(8), dp(8), dp(8))
        t.setOnClickListener { onClick() }
        return t
    }

    // ---- title + status -----------------------------------------------------------------------

    private fun buildHeader(root: LinearLayout) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val title = Ui.text(this, "Pause", 40f, Ui.INK, Ui.SERIF_BOLD)
        title.includeFontPadding = false
        row.addView(title, lp(0, wrap, 1f))
        statusWord = Ui.text(this, "", 15f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
        row.addView(statusWord)
        root.addTo(row, 8)

        statLine = Ui.text(this, "", 14f, Ui.INK_SOFT, Ui.SERIF)
        root.addTo(statLine, 8)

        // Google Pay and some banking apps refuse to run while a sideloaded app has Accessibility on.
        payLink = link("Paying with Google Pay? Switch the guard off first.") {
            val s = PauseService.instance
            if (s != null) {
                s.disableSelf()
                Toast.makeText(this, "Guard off. Switch it back on here when you're done.", Toast.LENGTH_LONG).show()
                payLink.postDelayed({ refreshStatus() }, 800)
            }
        }
        root.addTo(payLink, 4)

        statusSub = Ui.text(this, "", 15f, Ui.INK, Ui.SERIF)
        statusSub.setLineSpacing(0f, 1.1f)
        root.addTo(statusSub, 20)

        statusBtn = Ui.button(this, "Turn the guard on", true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Find “Pause” and switch it on", Toast.LENGTH_LONG).show()
        }
        root.addTo(statusBtn, 14)

        helpBox = link("Switch greyed out? Tap here → ⋮ menu → Allow restricted settings.") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        root.addTo(helpBox, 6)
    }

    // ---- your words ---------------------------------------------------------------------------

    private fun buildQuotes(root: LinearLayout) {
        val body = section(
            root, "Your words",
            "Shown when you pause and when it's time to stop. Tap ♪ under a quote to pick its song."
        )

        quoteList = LinearLayout(this)
        quoteList.orientation = LinearLayout.VERTICAL
        body.addTo(quoteList)

        val input = EditText(this)
        input.hint = "Write a line to remind yourself…"
        input.setHintTextColor(Ui.HINT)
        input.setTextColor(Ui.INK)
        input.typeface = Ui.SERIF
        input.textSize = 17f
        input.background = null
        input.setPadding(0, dp(12), 0, dp(10))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.maxLines = 4
        body.addTo(input, 16)
        body.rule(1.5f, 0, Ui.INK)

        body.addTo(Ui.button(this, "Add quote", false) {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                Prefs.setQuotes(this, Prefs.quotes(this) + Quote(t, null))
                input.setText("")
                renderQuotes()
            }
        }, 14)

        body.addTo(link("Add the starter quotes back") {
            Prefs.addStarterQuotes(this)
            renderQuotes()
        }, 6)

        renderQuotes()
    }

    private fun renderQuotes() {
        quoteList.removeAllViews()
        val qs = Prefs.quotes(this)
        if (qs.isEmpty()) {
            quoteList.addTo(Ui.text(this, "No quotes yet. A starter line shows until you add one.", 14.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC))
            return
        }
        qs.forEachIndexed { i, q ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.setPadding(0, dp(14), 0, dp(4))

            val qt = Ui.text(this, "“${q.text}”", 17f, Ui.INK, Ui.SERIF_ITALIC)
            qt.setLineSpacing(0f, 1.12f)
            item.addTo(qt)

            val meta = LinearLayout(this)
            meta.orientation = LinearLayout.HORIZONTAL
            meta.gravity = Gravity.CENTER_VERTICAL

            val song = Ui.text(this, "♪  " + Prefs.songLabel(this, q) + "  ▾", 13.5f, Ui.INK_SOFT, Ui.SERIF)
            song.maxLines = 1
            song.ellipsize = TextUtils.TruncateAt.END
            song.setPadding(0, dp(8), dp(8), dp(8))
            song.setOnClickListener { chooseSong(i) }
            meta.addView(song, lp(0, wrap, 1f))

            val del = Ui.text(this, "Remove", 13.5f, Ui.RED, Ui.SERIF)
            del.setPadding(dp(8), dp(8), 0, dp(8))
            del.setOnClickListener {
                val l = Prefs.quotes(this).toMutableList()
                if (i < l.size) l.removeAt(i)
                Prefs.setQuotes(this, l)
                renderQuotes()
            }
            meta.addView(del)
            item.addTo(meta, 2)

            quoteList.addView(item, lp(match, wrap))
            quoteList.rule(1f, 0, Ui.HAIR)
        }
    }

    /** Lets you give one quote its own song: shuffle, the built-in loop, or any song you added. */
    private fun chooseSong(index: Int) {
        val qs = Prefs.quotes(this)
        if (index >= qs.size) return
        val labels = ArrayList<String>()
        val values = ArrayList<String?>()
        labels.add("Shuffle my songs")
        values.add(null)
        labels.add("Built-in calm loop")
        values.add(Prefs.SONG_BUILTIN)
        for (s in Prefs.songs(this)) {
            labels.add(s.name)
            values.add(s.id)
        }
        val current = values.indexOf(qs[index].song).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Song for this quote")
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialog, which ->
                val l = Prefs.quotes(this).toMutableList()
                if (index < l.size) {
                    l[index] = l[index].copy(song = values[which])
                    Prefs.setQuotes(this, l)
                }
                dialog.dismiss()
                renderQuotes()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- your songs ---------------------------------------------------------------------------

    private fun buildSongs(root: LinearLayout) {
        val body = section(
            root, "Music",
            "Add as many songs as you like. Give a quote its own song above, or let Shuffle pick one."
        )

        body.addTo(toggleRow("Play music on the stop screen", Prefs.musicEnabled(this)) { on ->
            Prefs.setMusicEnabled(this, on)
        })
        body.rule(1f, 0, Ui.HAIR)

        songList = LinearLayout(this)
        songList.orientation = LinearLayout.VERTICAL
        body.addTo(songList, 4)

        body.addTo(Ui.button(this, "Add songs from my phone", false) { pickSongs() }, 16)
        renderSongs()
    }

    private fun renderSongs() {
        songList.removeAllViews()
        songRow(Prefs.SONG_BUILTIN, "Built-in calm loop", null, false, emptyList())
        for (s in Prefs.songs(this)) songRow(s.id, s.name, s.uri, true, s.parts)
    }

    private fun songRow(key: String, name: String, uri: String?, removable: Boolean, parts: List<Part>) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4), 0, dp(4))

        val playing = previewKey == key
        val play = Ui.text(this, if (playing) "■" else "▶︎", 18f, Ui.INK, Ui.SERIF_BOLD)
        play.gravity = Gravity.CENTER
        play.setPadding(dp(2), dp(10), dp(16), dp(10))
        play.setOnClickListener { togglePreview(key, uri, parts) }
        row.addView(play)

        // the name, and under it which part of the song plays (tap to choose)
        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        val nm = Ui.text(this, name, 16f, Ui.INK, Ui.SERIF)
        nm.maxLines = 1
        nm.ellipsize = TextUtils.TruncateAt.END
        mid.addView(nm)
        if (removable) {
            val label = when (parts.size) {
                0 -> "Whole song  ·  choose parts ›"
                1 -> "1 part  ·  edit ›"
                else -> "${parts.size} parts  ·  edit ›"
            }
            val pl = Ui.text(this, label, 13.5f, Ui.INK_SOFT, Ui.SERIF)
            pl.paintFlags = pl.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            pl.setPadding(0, dp(4), dp(8), dp(4))
            pl.setOnClickListener {
                val i = Intent(this, SongPartsActivity::class.java)
                i.putExtra(SongPartsActivity.EXTRA_ID, key)
                startActivity(i)
            }
            mid.addView(pl)
        }
        row.addView(mid, lp(0, wrap, 1f))

        if (removable) {
            val del = Ui.text(this, "Remove", 13.5f, Ui.RED, Ui.SERIF)
            del.setPadding(dp(12), dp(10), 0, dp(10))
            del.setOnClickListener {
                if (previewKey == key) {
                    MusicPlayer.stop()
                    previewKey = null
                }
                Prefs.removeSong(this, key)
                renderSongs()
                renderQuotes()
            }
            row.addView(del)
        }

        songList.addView(row, lp(match, wrap))
        songList.rule(1f, 0, Ui.HAIR)
    }

    private fun togglePreview(key: String, uri: String?, parts: List<Part>) {
        if (previewKey == key) {
            MusicPlayer.stop()
            previewKey = null
        } else {
            MusicPlayer.start(this, uri, true, parts)
            previewKey = key
        }
        renderSongs()
    }

    private fun pickSongs() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "audio/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(i, reqSongs)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqSongs || resultCode != RESULT_OK || data == null) return

        val uris = ArrayList<Uri>()
        val clip = data.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        } else {
            val one = data.data
            if (one != null) uris.add(one)
        }

        var added = 0
        for (u in uris) {
            try {
                contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            if (Prefs.addSong(this, u.toString(), displayName(u))) added++
        }
        renderSongs()
        renderQuotes()
        if (added > 0) {
            Toast.makeText(this, if (added == 1) "Added 1 song" else "Added $added songs", Toast.LENGTH_SHORT).show()
        }
    }

    private fun displayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) {
                    val n = it.getString(0)
                    if (n != null) return n.substringBeforeLast('.')
                }
            }
        } catch (e: Exception) {
        }
        return "Your song"
    }

    // ---- timing + apps ------------------------------------------------------------------------

    private fun buildTiming(root: LinearLayout) {
        val body = section(root, "Timing")
        body.addTo(sliderRow("First stop screen after", 1, 15, Prefs.firstMin(this), "min") { Prefs.setFirstMin(this, it) })
        body.addTo(sliderRow("Then remind me every", 1, 10, Prefs.repeatMin(this), "min") { Prefs.setRepeatMin(this, it) }, 16)
        body.addTo(
            sliderRow("Same task if I come back within", 1, 10, Prefs.graceMin(this), "min") {
                Prefs.setGraceMin(this, it)
            }, 16
        )
        body.addTo(toggleRow("Make me wait before “Keep scrolling”", Prefs.hardMode(this)) { on ->
            Prefs.setHardMode(this, on)
        }, 10)

        // The timer pill can be dragged anywhere while it's showing; this puts it back.
        body.addTo(
            Ui.text(
                this, "Drag the timer anywhere while it's on screen. Pause remembers the spot.",
                14f, Ui.INK_SOFT, Ui.SERIF_ITALIC
            ), 14
        )
        body.addTo(link("Put the timer back at the top", Ui.INK) {
            Prefs.resetPill(this)
            Toast.makeText(this, "The timer is back at the top", Toast.LENGTH_SHORT).show()
        }, 4)
    }

    private fun buildApps(root: LinearLayout) {
        val body = section(root, "Guarded apps", "Pause asks before these open.")
        val on = Prefs.guarded(this)
        for ((pkg, label) in Prefs.APPS) {
            body.addTo(toggleRow(label, on.contains(pkg)) { checked ->
                val s = Prefs.guarded(this).toMutableSet()
                if (checked) s.add(pkg) else s.remove(pkg)
                Prefs.setGuarded(this, s)
            })
            body.rule(1f, 0, Ui.HAIR)
        }
    }

    // ---- keep running -------------------------------------------------------------------------

    private fun step(body: LinearLayout, num: String, head: String, tip: String, btn: String?, onBtn: (() -> Unit)?) {
        body.addTo(Ui.text(this, "$num.  $head", 16f, Ui.INK, Ui.SERIF_BOLD), 20)
        val t = Ui.text(this, tip, 14f, Ui.INK_SOFT, Ui.SERIF)
        t.setLineSpacing(0f, 1.1f)
        body.addTo(t, 4)
        if (btn != null && onBtn != null) body.addTo(Ui.button(this, btn, false) { onBtn() }, 10)
    }

    private fun setKeepOpen(open: Boolean) {
        keepBody.visibility = if (open) View.VISIBLE else View.GONE
        keepArrow.text = if (open) "▴" else "▾"
    }

    private fun buildKeepAlive(root: LinearLayout) {
        root.rule(1f, 40, Ui.HAIR)

        // folded away until it is needed; tap the heading to open it
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(0, dp(16), 0, dp(4))
        head.addView(Ui.text(this, "Keep Pause running", 24f, Ui.INK, Ui.SERIF_BOLD), lp(0, wrap, 1f))
        keepArrow = Ui.text(this, "▾", 20f, Ui.INK_SOFT, Ui.SERIF)
        head.addView(keepArrow)
        head.setOnClickListener { setKeepOpen(keepBody.visibility != View.VISIBLE) }
        root.addTo(head)

        keepBody = LinearLayout(this)
        keepBody.orientation = LinearLayout.VERTICAL
        keepBody.visibility = View.GONE
        root.addTo(keepBody, 0)
        val body = keepBody

        val deck = Ui.text(
            this, "Some phones close background apps when you swipe them away. Do these once.",
            14.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC
        )
        deck.setLineSpacing(0f, 1.1f)
        body.addTo(deck, 4)

        batteryRow = Ui.text(this, "", 15f, Ui.INK, Ui.SERIF_BOLD)
        body.addTo(batteryRow, 18)
        batteryBtn = Ui.button(this, "Allow unrestricted battery", false) {
            KeepAlive.requestBatteryUnrestricted(this)
        }
        body.addTo(batteryBtn, 10)

        step(body, "1", "Allow auto-start", KeepAlive.autostartTip(), KeepAlive.buttonLabel()) {
            if (!KeepAlive.openAutostart(this)) {
                Toast.makeText(
                    this,
                    "Opened Pause's app page. Look for Battery, Auto-start or Background activity and allow it.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        step(body, "2", "Lock Pause in Recents", KeepAlive.lockTip(), null, null)
        step(
            body, "3", "Test it",
            "Swipe Pause out of Recents, then open Instagram. The question screen should still appear. " +
                "If it doesn't, open Pause again: the top of the page says whether Android switched the guard off.",
            null, null
        )
    }

    // ---- footer -------------------------------------------------------------------------------

    private fun buildFooter(root: LinearLayout) {
        root.rule(1f, 40, Ui.HAIR)

        // Shown only if the phone refused to open the full-screen stop screen from the background.
        blockedBox = LinearLayout(this)
        blockedBox.orientation = LinearLayout.VERTICAL
        val blockedText = Ui.text(
            this,
            "Your phone blocked the full-screen stop screen, so Pause drew a plain one over Instagram, " +
                "and Instagram keeps playing under it. Allow “Display pop-up windows while running in " +
                "the background” for Pause (on Xiaomi: Other permissions), then preview again.",
            14f, Ui.RED, Ui.SERIF
        )
        blockedText.setLineSpacing(0f, 1.1f)
        blockedBox.addTo(blockedText)
        blockedBox.addTo(Ui.button(this, KeepAlive.buttonLabel(), false) {
            if (!KeepAlive.openAutostart(this)) {
                Toast.makeText(
                    this,
                    "Opened Pause's app page. Look for Other permissions and allow pop-up windows.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }, 12)
        root.addTo(blockedBox, 24)

        root.addTo(Ui.button(this, "Preview the stop screen", false) {
            val s = PauseService.instance
            if (s == null) {
                Toast.makeText(this, "Turn the guard on first", Toast.LENGTH_SHORT).show()
            } else {
                s.previewNudge()
                // If the phone blocks the full screen, the service finds out after a moment.
                blockedBox.postDelayed({ refreshBlocked() }, 2300)
            }
        }, 24)

        lastLeftNote = Ui.text(this, "", 12f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
        lastLeftNote.gravity = Gravity.CENTER
        root.addTo(lastLeftNote, 20)
    }

    // ---- refreshers ---------------------------------------------------------------------------

    private fun serviceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun refreshStatus() {
        val on = serviceEnabled()
        statusWord.text = if (on) "On duty" else "Off"
        statusWord.setTextColor(if (on) Ui.INK_SOFT else Ui.RED)
        statusSub.text = if (Prefs.guardWasOn(this)) {
            "Android switched the guard off in the background. Turn it back on, then open " +
                "“Keep Pause running” below."
        } else {
            "The guard is off, so Instagram opens without a question. Switch it on when you want it back."
        }
        payLink.visibility = if (on) View.VISIBLE else View.GONE
        val vis = if (on) View.GONE else View.VISIBLE
        statusSub.visibility = vis
        statusBtn.visibility = vis
        helpBox.visibility = vis
    }

    private fun refreshKeepAlive() {
        val ok = KeepAlive.isBatteryUnrestricted(this)
        batteryRow.text = if (ok) "✓  Battery: unrestricted" else "!  Android still limits Pause in the background"
        batteryRow.setTextColor(if (ok) Ui.INK else Ui.RED)
        batteryBtn.visibility = if (ok) View.GONE else View.VISIBLE
        // Open the section on its own when something there needs fixing.
        if (!ok || (Prefs.guardWasOn(this) && !serviceEnabled())) setKeepOpen(true)
    }

    private fun refreshStats() {
        statLine.text = "Today  ·  ${Prefs.todaySessions(this)} check-ins  ·  " +
            "${Prefs.todayExits(this)} closed early  ·  ${Prefs.todayMs(this) / 60000L} min scrolled"
    }

    private fun refreshBlocked() {
        blockedBox.visibility = if (Prefs.nudgeBlocked(this)) View.VISIBLE else View.GONE
    }

    private fun refreshLastLeft() {
        val p = Prefs.lastLeft(this)
        lastLeftNote.text = if (p == null) "" else "Last window that counted as leaving Instagram: $p"
    }
}
