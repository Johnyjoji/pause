package com.pause.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** The settings / home screen: guard status, today's numbers, your quotes, your music, timing. */
class MainActivity : Activity() {

    private val reqMusic = 42
    private val ctx: Context get() = this

    private lateinit var statusDot: View
    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var statusBtn: TextView
    private lateinit var helpBox: TextView

    private lateinit var statSessions: TextView
    private lateinit var statExits: TextView
    private lateinit var statMinutes: TextView

    private lateinit var quoteList: LinearLayout
    private lateinit var musicLabel: TextView
    private lateinit var musicResetBtn: TextView
    private lateinit var previewBtn: TextView
    private var previewing = false

    private fun dp(v: Int): Int = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        scroll.background = Ui.bg()
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20), dp(30), dp(20), dp(40))
        scroll.addView(root)

        buildHeader(root)
        buildStatus(root)
        buildStats(root)
        buildQuotes(root)
        buildMusic(root)
        buildTiming(root)
        buildApps(root)
        buildFooter(root)

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshStats()
        refreshMusic()
    }

    override fun onPause() {
        super.onPause()
        MusicPlayer.stop()
        previewing = false
        updatePreviewBtn()
    }

    // ---- building blocks ----------------------------------------------------------------------

    private fun card(parent: LinearLayout): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = Ui.rounded(this, Ui.CARD, 22f, Ui.STROKE, 1)
        c.setPadding(dp(20), dp(18), dp(20), dp(20))
        parent.addTo(c, 14)
        return c
    }

    private fun title(card: LinearLayout, title: String, sub: String? = null) {
        card.addTo(Ui.text(this, title, 19f, Ui.TEXT, Ui.SERIF))
        if (sub != null) card.addTo(Ui.text(this, sub, 13f, Ui.MUTED), 4)
    }

    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(
            Ui.text(this, label, 15f, Ui.TEXT),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val sw = Switch(this)
        sw.isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(states, intArrayOf(Ui.ACCENT, Color.parseColor("#B9B0CC")))
        sw.trackTintList = ColorStateList(states, intArrayOf(Color.parseColor("#88FFB48A"), Color.parseColor("#33FFFFFF")))
        sw.setOnCheckedChangeListener { _, on -> onChange(on) }
        row.addView(sw)
        return row
    }

    private fun sliderRow(
        label: String, minV: Int, maxV: Int, value: Int, unit: String, onChange: (Int) -> Unit
    ): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        val valueText = Ui.text(this, "$value $unit", 14f, Ui.ACCENT, Ui.MEDIUM)
        head.addView(
            Ui.text(this, label, 15f, Ui.TEXT),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        head.addView(valueText)

        val bar = SeekBar(this)
        bar.max = maxV - minV
        bar.progress = value - minV
        bar.progressTintList = ColorStateList.valueOf(Ui.ACCENT)
        bar.thumbTintList = ColorStateList.valueOf(Ui.ACCENT)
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

    // ---- sections -----------------------------------------------------------------------------

    private fun buildHeader(root: LinearLayout) {
        root.addTo(Ui.text(this, "pause", 40f, Ui.TEXT, Ui.SERIF))
        val tag = Ui.text(this, "a breath before the scroll", 14f, Ui.MUTED)
        tag.letterSpacing = 0.04f
        root.addTo(tag, 2)
    }

    private fun buildStatus(root: LinearLayout) {
        val c = card(root)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        statusDot = View(this)
        val dotLp = LinearLayout.LayoutParams(dp(12), dp(12))
        dotLp.rightMargin = dp(12)
        row.addView(statusDot, dotLp)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        statusTitle = Ui.text(this, "", 17f, Ui.TEXT, Ui.MEDIUM)
        statusSub = Ui.text(this, "", 13f, Ui.MUTED)
        col.addView(statusTitle)
        col.addView(statusSub)
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(row)

        statusBtn = Ui.button(this, "Turn the guard on", true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Find “Pause” and switch it on", Toast.LENGTH_LONG).show()
        }
        c.addTo(statusBtn, 16)

        helpBox = Ui.text(
            this,
            "Switch greyed out? Android blocks apps installed from outside the Play Store at first. " +
                "Tap here → ⋮ menu → Allow restricted settings, then try again.",
            12.5f, Ui.MUTED
        )
        helpBox.paintFlags = helpBox.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        helpBox.setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        c.addTo(helpBox, 12)
    }

    private fun statCol(num: TextView, label: String): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.CENTER_HORIZONTAL
        num.gravity = Gravity.CENTER
        c.addView(num)
        val l = Ui.text(this, label, 12f, Ui.MUTED)
        l.gravity = Gravity.CENTER
        c.addView(l)
        return c
    }

    private fun buildStats(root: LinearLayout) {
        val c = card(root)
        title(c, "Today")

        statSessions = Ui.text(this, "0", 32f, Ui.TEXT, Ui.SERIF)
        statExits = Ui.text(this, "0", 32f, Ui.ACCENT, Ui.SERIF)
        statMinutes = Ui.text(this, "0", 32f, Ui.TEXT, Ui.SERIF)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val lp = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        row.addView(statCol(statSessions, "check-ins"), lp())
        row.addView(statCol(statExits, "closed early"), lp())
        row.addView(statCol(statMinutes, "min scrolled"), lp())
        c.addTo(row, 14)
    }

    private fun buildQuotes(root: LinearLayout) {
        val c = card(root)
        title(c, "Your words", "Shown when you pause and when it's time to stop. Add anything that moves you.")

        quoteList = LinearLayout(this)
        quoteList.orientation = LinearLayout.VERTICAL
        c.addTo(quoteList, 8)

        val input = EditText(this)
        input.hint = "Write a line to remind yourself…"
        input.setHintTextColor(Color.parseColor("#80A99BC9"))
        input.setTextColor(Ui.TEXT)
        input.textSize = 15f
        input.background = Ui.rounded(this, Color.parseColor("#22FFFFFF"), 14f)
        input.setPadding(dp(14), dp(12), dp(14), dp(12))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.maxLines = 4
        c.addTo(input, 10)

        val add = Ui.button(this, "Add to my quotes", true) {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                Prefs.setQuotes(this, Prefs.quotes(this) + t)
                input.setText("")
                renderQuotes()
            }
        }
        c.addTo(add, 10)

        val reset = Ui.text(this, "Restore the starter quotes", 13f, Ui.MUTED)
        reset.gravity = Gravity.CENTER
        reset.paintFlags = reset.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        reset.setPadding(0, dp(12), 0, 0)
        reset.setOnClickListener {
            Prefs.setQuotes(this, Prefs.DEFAULT_QUOTES)
            renderQuotes()
        }
        c.addTo(reset, 2)

        renderQuotes()
    }

    private fun renderQuotes() {
        quoteList.removeAllViews()
        val qs = Prefs.quotes(this)
        if (qs.isEmpty()) {
            quoteList.addTo(Ui.text(this, "No quotes yet — add one below.", 14f, Ui.MUTED), 6)
            return
        }
        qs.forEachIndexed { i, q ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(7), 0, dp(7))
            row.addView(
                Ui.text(this, "“$q”", 14.5f, Ui.TEXT, Ui.SERIF_ITALIC),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            val x = Ui.text(this, "✕", 16f, Ui.MUTED)
            x.setPadding(dp(16), dp(8), dp(4), dp(8))
            x.setOnClickListener {
                val l = Prefs.quotes(this).toMutableList()
                if (i < l.size) l.removeAt(i)
                Prefs.setQuotes(this, l)
                renderQuotes()
            }
            row.addView(x)
            quoteList.addView(row)
        }
    }

    private fun buildMusic(root: LinearLayout) {
        val c = card(root)
        title(c, "Soft landing music", "Plays while the stop-scrolling screen is up, and pauses the reel underneath.")

        c.addTo(switchRow("Play music with the nudge", Prefs.musicEnabled(this)) { on ->
            Prefs.setMusicEnabled(this, on)
        }, 14)

        musicLabel = Ui.text(this, "", 14f, Ui.ACCENT, Ui.MEDIUM)
        c.addTo(musicLabel, 12)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val half = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }

        val choose = Ui.button(this, "Choose a song", false) { pickMusic() }
        previewBtn = Ui.button(this, "▶  Preview", false) { togglePreview() }
        val gap = half()
        gap.rightMargin = dp(10)
        row.addView(choose, gap)
        row.addView(previewBtn, half())
        c.addTo(row, 12)

        musicResetBtn = Ui.text(this, "Go back to the built-in calm loop", 13f, Ui.MUTED)
        musicResetBtn.gravity = Gravity.CENTER
        musicResetBtn.paintFlags = musicResetBtn.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        musicResetBtn.setPadding(0, dp(12), 0, 0)
        musicResetBtn.setOnClickListener {
            Prefs.setMusic(this, null, null)
            refreshMusic()
        }
        c.addTo(musicResetBtn, 2)

        refreshMusic()
    }

    private fun buildTiming(root: LinearLayout) {
        val c = card(root)
        title(c, "Timing")

        c.addTo(sliderRow("First nudge after", 1, 15, Prefs.firstMin(this), "min") { Prefs.setFirstMin(this, it) }, 16)
        c.addTo(sliderRow("Then remind me every", 1, 10, Prefs.repeatMin(this), "min") { Prefs.setRepeatMin(this, it) }, 14)
        c.addTo(
            sliderRow("Same task if I come back within", 1, 10, Prefs.graceMin(this), "min") {
                Prefs.setGraceMin(this, it)
            }, 14
        )
        c.addTo(switchRow("Make me wait before “Keep scrolling”", Prefs.hardMode(this)) { on ->
            Prefs.setHardMode(this, on)
        }, 18)
    }

    private fun buildApps(root: LinearLayout) {
        val c = card(root)
        title(c, "Guarded apps", "Pause asks before these open. Instagram is on by default.")
        val on = Prefs.guarded(this)
        for ((pkg, label) in Prefs.APPS) {
            c.addTo(switchRow(label, on.contains(pkg)) { checked ->
                val s = Prefs.guarded(this).toMutableSet()
                if (checked) s.add(pkg) else s.remove(pkg)
                Prefs.setGuarded(this, s)
            }, 12)
        }
    }

    private fun buildFooter(root: LinearLayout) {
        val test = Ui.button(this, "Preview the stop-scrolling screen", false) {
            val s = PauseService.instance
            if (s == null) {
                Toast.makeText(this, "Turn the guard on first", Toast.LENGTH_SHORT).show()
            } else {
                s.previewNudge()
            }
        }
        root.addTo(test, 18)

        val note = Ui.text(
            this,
            "Easy on your battery: Pause has no background loop. It only wakes when an app window opens, " +
                "does nothing while your screen is off, and never reads what's on your screen.",
            12.5f, Ui.MUTED
        )
        note.gravity = Gravity.CENTER
        note.setLineSpacing(0f, 1.15f)
        root.addTo(note, 18)
    }

    // ---- refreshers ---------------------------------------------------------------------------

    private fun serviceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun refreshStatus() {
        val on = serviceEnabled()
        statusDot.background = Ui.rounded(this, if (on) Ui.GREEN else Ui.ACCENT2, 6f)
        statusTitle.text = if (on) "Guard is on" else "Guard is off"
        statusSub.text = if (on) "Pause will ask before a guarded app opens."
        else "Needs the Accessibility permission to notice when Instagram opens."
        val vis = if (on) View.GONE else View.VISIBLE
        statusBtn.visibility = vis
        helpBox.visibility = vis
    }

    private fun refreshStats() {
        statSessions.text = Prefs.todaySessions(this).toString()
        statExits.text = Prefs.todayExits(this).toString()
        statMinutes.text = (Prefs.todayMs(this) / 60000L).toString()
    }

    private fun refreshMusic() {
        val name = Prefs.musicName(this)
        musicLabel.text = if (name != null) "♪  $name" else "♪  Built-in calm loop"
        musicResetBtn.visibility = if (name != null) View.VISIBLE else View.GONE
    }

    private fun updatePreviewBtn() {
        previewBtn.text = if (previewing) "■  Stop" else "▶  Preview"
    }

    private fun togglePreview() {
        if (previewing) {
            MusicPlayer.stop()
            previewing = false
        } else {
            MusicPlayer.start(this, true)
            previewing = true
        }
        updatePreviewBtn()
    }

    // ---- picking a song -----------------------------------------------------------------------

    private fun pickMusic() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "audio/*"
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(i, reqMusic)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqMusic || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
        }
        Prefs.setMusic(this, uri.toString(), displayName(uri))
        refreshMusic()
    }

    private fun displayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0)
            }
        } catch (e: Exception) {
        }
        return "Your song"
    }
}
