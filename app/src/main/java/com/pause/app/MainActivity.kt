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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The settings screen, laid out like a newspaper: masthead, front-page status, then sections. */
class MainActivity : Activity() {

    private val reqSongs = 42
    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    private val match = LinearLayout.LayoutParams.MATCH_PARENT

    private lateinit var statusWord: TextView
    private lateinit var statusSub: TextView
    private lateinit var statusBtn: TextView
    private lateinit var helpBox: TextView

    private lateinit var statSessions: TextView
    private lateinit var statExits: TextView
    private lateinit var statMinutes: TextView

    private lateinit var batteryRow: TextView
    private lateinit var batteryBtn: TextView

    private lateinit var quoteList: LinearLayout
    private lateinit var songList: LinearLayout
    private lateinit var lastLeftNote: TextView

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
        root.setPadding(dp(20), dp(14), dp(20), dp(44))
        scroll.addView(root)

        buildMasthead(root)
        buildStatus(root)
        buildStats(root)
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
    }

    override fun onPause() {
        super.onPause()
        MusicPlayer.stop()
        previewKey = null
        renderSongs()
    }

    // ---- newspaper furniture ------------------------------------------------------------------

    /** A section: thick rule, red kicker, headline, optional italic deck, hairline, then the body. */
    private fun section(root: LinearLayout, kicker: String, headline: String, deck: String? = null): LinearLayout {
        root.rule(2f, 30)
        root.addTo(Ui.label(this, kicker, Ui.RED, 11f), 10)
        root.addTo(Ui.text(this, headline, 27f, Ui.INK, Ui.SERIF_BOLD), 2)
        if (deck != null) {
            val t = Ui.text(this, deck, 14.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
            t.setLineSpacing(0f, 1.1f)
            root.addTo(t, 4)
        }
        root.rule(1f, 12, Ui.HAIR)
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        root.addTo(body, 12)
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
        val valueText = Ui.label(this, "$value $unit", Ui.INK, 12f)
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
                valueText.text = "${p + minV} $unit".uppercase()
                if (fromUser) onChange(p + minV)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        col.addView(head)
        col.addView(bar)
        return col
    }

    // ---- masthead + front page ----------------------------------------------------------------

    private fun buildMasthead(root: LinearLayout) {
        root.rule(4f)

        val title = Ui.text(this, "The Pause", 54f, Ui.INK, Ui.SERIF_BOLD)
        title.gravity = Gravity.CENTER
        title.includeFontPadding = false
        title.letterSpacing = -0.02f
        root.addTo(title, 12)

        val tag = Ui.text(this, "A breath before the scroll", 15f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
        tag.gravity = Gravity.CENTER
        root.addTo(tag, 4)

        root.rule(1f, 12)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(7), 0, dp(7))
        val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date())
        row.addView(Ui.label(this, date, Ui.INK, 10.5f), lp(0, wrap, 1.5f))
        val price = Ui.label(this, "Price: one deep breath", Ui.INK, 10.5f)
        price.gravity = Gravity.END
        row.addView(price, lp(0, wrap, 1f))
        root.addTo(row)
        root.doubleRule()
    }

    private fun buildStatus(root: LinearLayout) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = Ui.box(this, Ui.PAPER_SHADE, Ui.INK, 2f)
        box.setPadding(dp(16), dp(14), dp(16), dp(16))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(Ui.label(this, "Stop press · Guard status", Ui.RED, 11f), lp(0, wrap, 1f))
        statusWord = Ui.text(this, "", 30f, Ui.INK, Ui.SERIF_BOLD)
        top.addView(statusWord)
        box.addTo(top)

        statusSub = Ui.text(this, "", 15f, Ui.INK, Ui.SERIF)
        statusSub.setLineSpacing(0f, 1.1f)
        box.addTo(statusSub, 6)

        statusBtn = Ui.button(this, "Turn the guard on", true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Find “Pause” and switch it on", Toast.LENGTH_LONG).show()
        }
        box.addTo(statusBtn, 14)

        helpBox = Ui.text(
            this,
            "Switch greyed out? Android blocks apps installed from outside the Play Store at first. " +
                "Tap here → ⋮ menu → Allow restricted settings, then try again.",
            13f, Ui.INK_SOFT, Ui.SERIF_ITALIC
        )
        helpBox.paintFlags = helpBox.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        helpBox.setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        box.addTo(helpBox, 12)

        root.addTo(box, 18)
    }

    private fun statCol(num: TextView, label: String): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.CENTER_HORIZONTAL
        num.gravity = Gravity.CENTER
        c.addView(num)
        val l = Ui.label(this, label, Ui.INK_SOFT, 10.5f)
        l.gravity = Gravity.CENTER
        c.addView(l)
        return c
    }

    private fun vline(): View {
        val v = View(this)
        v.setBackgroundColor(Ui.HAIR)
        return v
    }

    private fun buildStats(root: LinearLayout) {
        val body = section(root, "Today's figures", "By the numbers")

        statSessions = Ui.text(this, "0", 40f, Ui.INK, Ui.SERIF_BOLD)
        statExits = Ui.text(this, "0", 40f, Ui.RED, Ui.SERIF_BOLD)
        statMinutes = Ui.text(this, "0", 40f, Ui.INK, Ui.SERIF_BOLD)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(statCol(statSessions, "Check-ins"), lp(0, wrap, 1f))
        row.addView(vline(), lp(Ui.px(this, 1f), match))
        row.addView(statCol(statExits, "Closed early"), lp(0, wrap, 1f))
        row.addView(vline(), lp(Ui.px(this, 1f), match))
        row.addView(statCol(statMinutes, "Min scrolled"), lp(0, wrap, 1f))
        body.addTo(row)
    }

    // ---- your words ---------------------------------------------------------------------------

    private fun buildQuotes(root: LinearLayout) {
        val body = section(
            root, "Letters to the editor", "Your words",
            "Shown when you pause and when it's time to stop. Tap the ♪ line under a quote to pick its song."
        )

        quoteList = LinearLayout(this)
        quoteList.orientation = LinearLayout.VERTICAL
        body.addTo(quoteList)

        val input = EditText(this)
        input.hint = "Write a line to remind yourself…"
        input.setHintTextColor(android.graphics.Color.parseColor("#8C8576"))
        input.setTextColor(Ui.INK)
        input.typeface = Ui.SERIF
        input.textSize = 16f
        input.background = Ui.box(this, Ui.PAPER_SHADE, Ui.INK, 1.5f)
        input.setPadding(dp(12), dp(12), dp(12), dp(12))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.maxLines = 4
        body.addTo(input, 18)

        body.addTo(Ui.button(this, "Add to my quotes", true) {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                Prefs.setQuotes(this, Prefs.quotes(this) + Quote(t, null))
                input.setText("")
                renderQuotes()
            }
        }, 10)

        val starter = Ui.label(this, "Add the starter quotes back", Ui.INK_SOFT, 11f)
        starter.gravity = Gravity.CENTER
        starter.paintFlags = starter.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        starter.setPadding(0, dp(14), 0, dp(4))
        starter.setOnClickListener {
            Prefs.addStarterQuotes(this)
            renderQuotes()
        }
        body.addTo(starter, 4)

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
            item.setPadding(0, dp(12), 0, dp(6))

            val qt = Ui.text(this, "“${q.text}”", 17f, Ui.INK, Ui.SERIF_ITALIC)
            qt.setLineSpacing(0f, 1.12f)
            item.addTo(qt)

            val meta = LinearLayout(this)
            meta.orientation = LinearLayout.HORIZONTAL
            meta.gravity = Gravity.CENTER_VERTICAL

            val song = Ui.label(this, "♪  " + Prefs.songLabel(this, q) + "  ▾", Ui.INK, 11f)
            song.paintFlags = song.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            song.maxLines = 1
            song.ellipsize = TextUtils.TruncateAt.END
            song.setPadding(0, dp(8), dp(8), dp(8))
            song.setOnClickListener { chooseSong(i) }
            meta.addView(song, lp(0, wrap, 1f))

            val del = Ui.label(this, "Remove", Ui.RED, 11f)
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
            root, "The music desk", "Your songs",
            "Add as many as you like. Give a quote its own song above, or let Shuffle pick one each time."
        )

        body.addTo(toggleRow("Play music with the stop screen", Prefs.musicEnabled(this)) { on ->
            Prefs.setMusicEnabled(this, on)
        })
        body.rule(1f, 0, Ui.HAIR)

        songList = LinearLayout(this)
        songList.orientation = LinearLayout.VERTICAL
        body.addTo(songList, 4)

        body.addTo(Ui.button(this, "+ Add songs from my phone", true) { pickSongs() }, 16)
        renderSongs()
    }

    private fun renderSongs() {
        songList.removeAllViews()
        songRow(Prefs.SONG_BUILTIN, "Built-in calm loop", null, false)
        for (s in Prefs.songs(this)) songRow(s.id, s.name, s.uri, true)
    }

    private fun songRow(key: String, name: String, uri: String?, removable: Boolean) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4), 0, dp(4))

        val playing = previewKey == key
        val play = Ui.text(this, if (playing) "■" else "▶︎", 18f, Ui.INK, Ui.SERIF_BOLD)
        play.gravity = Gravity.CENTER
        play.setPadding(dp(2), dp(10), dp(16), dp(10))
        play.setOnClickListener { togglePreview(key, uri) }
        row.addView(play)

        val nm = Ui.text(this, name, 16f, Ui.INK, Ui.SERIF)
        nm.maxLines = 1
        nm.ellipsize = TextUtils.TruncateAt.END
        row.addView(nm, lp(0, wrap, 1f))

        if (removable) {
            val del = Ui.label(this, "Remove", Ui.RED, 11f)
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

    private fun togglePreview(key: String, uri: String?) {
        if (previewKey == key) {
            MusicPlayer.stop()
            previewKey = null
        } else {
            MusicPlayer.start(this, uri, true)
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
        val body = section(root, "The schedule", "Timing")
        body.addTo(sliderRow("First nudge after", 1, 15, Prefs.firstMin(this), "min") { Prefs.setFirstMin(this, it) })
        body.addTo(sliderRow("Then remind me every", 1, 10, Prefs.repeatMin(this), "min") { Prefs.setRepeatMin(this, it) }, 16)
        body.addTo(
            sliderRow("Same task if I come back within", 1, 10, Prefs.graceMin(this), "min") {
                Prefs.setGraceMin(this, it)
            }, 16
        )
        body.addTo(toggleRow("Make me wait before “Keep scrolling”", Prefs.hardMode(this)) { on ->
            Prefs.setHardMode(this, on)
        }, 10)
    }

    private fun buildApps(root: LinearLayout) {
        val body = section(root, "The watchlist", "Guarded apps", "Pause asks before these open. Instagram is on by default.")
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
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL

        val n = Ui.text(this, num, 34f, Ui.RED, Ui.SERIF_BOLD)
        n.includeFontPadding = false
        row.addView(n, lp(dp(36), wrap))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addTo(Ui.text(this, head, 17f, Ui.INK, Ui.SERIF_BOLD))
        val t = Ui.text(this, tip, 14f, Ui.INK_SOFT, Ui.SERIF)
        t.setLineSpacing(0f, 1.1f)
        col.addTo(t, 3)
        if (btn != null && onBtn != null) col.addTo(Ui.button(this, btn, true) { onBtn() }, 10)
        row.addView(col, lp(0, wrap, 1f))

        body.addTo(row, 18)
    }

    private fun buildKeepAlive(root: LinearLayout) {
        val body = section(
            root, "Staying on duty", "Keep Pause running",
            "Some phones close background apps when you swipe them away. Do these once."
        )

        batteryRow = Ui.text(this, "", 15f, Ui.INK, Ui.SERIF_BOLD)
        body.addTo(batteryRow)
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
                "If it doesn't, open Pause again: the box at the top says whether Android switched the guard off.",
            null, null
        )
    }

    // ---- footer -------------------------------------------------------------------------------

    private fun buildFooter(root: LinearLayout) {
        root.rule(2f, 30)
        root.addTo(Ui.button(this, "Preview the stop screen", false) {
            val s = PauseService.instance
            if (s == null) {
                Toast.makeText(this, "Turn the guard on first", Toast.LENGTH_SHORT).show()
            } else {
                s.previewNudge()
            }
        }, 18)

        root.doubleRule(26)
        val note = Ui.text(
            this,
            "Easy on your battery: Pause has no background loop. It only wakes when an app window opens, " +
                "does nothing while your screen is off, and never reads what's on your screen.",
            13f, Ui.INK_SOFT, Ui.SERIF_ITALIC
        )
        note.gravity = Gravity.CENTER
        note.setLineSpacing(0f, 1.15f)
        root.addTo(note, 12)

        root.addTo(
            Ui.label(this, "Printed on your phone · no ads · no background loop", Ui.INK, 10f).also {
                it.gravity = Gravity.CENTER
            }, 12
        )

        lastLeftNote = Ui.text(this, "", 11.5f, Ui.INK_SOFT, Ui.SERIF_ITALIC)
        lastLeftNote.gravity = Gravity.CENTER
        root.addTo(lastLeftNote, 14)
    }

    // ---- refreshers ---------------------------------------------------------------------------

    private fun serviceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun refreshStatus() {
        val on = serviceEnabled()
        statusWord.text = if (on) "ON DUTY" else "OFF"
        statusWord.setTextColor(if (on) Ui.INK else Ui.RED)
        statusSub.text = when {
            on -> "Pause will ask before a guarded app opens."
            Prefs.guardWasOn(this) -> "Android switched the guard off in the background. Turn it back on, " +
                "then do the steps in “Keep Pause running” below."
            else -> "Needs the Accessibility permission to notice when Instagram opens."
        }
        val vis = if (on) View.GONE else View.VISIBLE
        statusBtn.visibility = vis
        helpBox.visibility = vis
    }

    private fun refreshKeepAlive() {
        val ok = KeepAlive.isBatteryUnrestricted(this)
        batteryRow.text = if (ok) "✓  Battery: unrestricted" else "!  Android still limits Pause in the background"
        batteryRow.setTextColor(if (ok) Ui.INK else Ui.RED)
        batteryBtn.visibility = if (ok) View.GONE else View.VISIBLE
    }

    private fun refreshStats() {
        statSessions.text = Prefs.todaySessions(this).toString()
        statExits.text = Prefs.todayExits(this).toString()
        statMinutes.text = (Prefs.todayMs(this) / 60000L).toString()
    }

    private fun refreshLastLeft() {
        val p = Prefs.lastLeft(this)
        lastLeftNote.text = if (p == null) "" else "Last window that counted as leaving Instagram: $p"
    }
}
