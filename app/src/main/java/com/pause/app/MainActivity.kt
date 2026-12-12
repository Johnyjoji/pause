package com.pause.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The main screen: plain type on paper. A title and the guard's status stay at the top, five small
 * drawn icons sit at the bottom (Home, Insights, Quotes, Music, Settings), and each tab is its own page.
 */
class MainActivity : Activity() {

    private val reqSongs = 42
    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    private val match = LinearLayout.LayoutParams.MATCH_PARENT

    private val tabNames = listOf("Home", "Insights", "Quotes", "Music", "Settings")
    private val statsTab = 1
    private val musicTab = 3
    private val settingsTab = 4
    private val pages = ArrayList<ScrollView>()
    private val tabIcons = ArrayList<TabIcon>()
    private val tabMarks = ArrayList<View>() // the soft indicator behind each icon
    private val tabLabels = ArrayList<TextView>()
    private var tab = 0

    private val settingCards = ArrayList<LinearLayout>()
    private lateinit var restRow: SettingRow
    private lateinit var mascot: ImageView
    private lateinit var statusWord: TextView
    private lateinit var headerDot: View
    private lateinit var statusCard: LinearLayout
    private lateinit var cardDot: View
    private lateinit var tonightBox: LinearLayout
    private lateinit var statusBox: LinearLayout
    private lateinit var heroTitle: TextView
    private lateinit var greeting: TextView // "Good morning" until 9, otherwise hidden
    private lateinit var heroSub: TextView
    private lateinit var statusBtn: TextView
    private lateinit var helpBox: TextView
    private lateinit var todayBox: LinearLayout
    private lateinit var payLink: TextView

    private lateinit var statsBody: LinearLayout
    private val rangeLabels = ArrayList<TextView>()
    private var statsRange = 1 // 0 = today, 1 = last 7 days, 2 = last 30 days

    private lateinit var batteryRow: TextView
    private lateinit var batteryBtn: TextView
    private lateinit var keepBody: LinearLayout
    private lateinit var keepRow: SettingRow
    private lateinit var appsRow: SettingRow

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

        statsRange = savedInstanceState?.getInt("range", 1) ?: 1
        Prefs.addNewStartersOnce(this)

        val screen = LinearLayout(this)
        screen.orientation = LinearLayout.VERTICAL
        screen.setBackgroundColor(Ui.PAPER)

        buildHeader(screen)

        // the pages: one scrolling column per tab, only one visible at a time
        val frame = FrameLayout(this)
        screen.addView(frame, lp(match, 0, 1f))
        buildHome(newPage(frame))
        buildStats(newPage(frame))
        buildQuotes(newPage(frame))
        buildSongs(newPage(frame))
        buildSettings(newPage(frame))

        buildTabBar(screen)
        setContentView(screen)
        showTab(savedInstanceState?.getInt("tab", intent.getIntExtra(EXTRA_TAB, 0)) ?: intent.getIntExtra(EXTRA_TAB, 0))
    }

    /** A tap on the widget asks for a tab (for example Insights) while Pause is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra(EXTRA_TAB)) showTab(intent.getIntExtra(EXTRA_TAB, 0).coerceIn(0, tabNames.size - 1))
    }

    companion object {
        /** Intent extra: which tab to open (0 Home, 1 Insights, ...). */
        const val EXTRA_TAB = "tab_to_open"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        outState.putInt("range", statsRange)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshKeepAlive()
        Prefs.pruneStats(this)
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

    /**
     * A block on a page: a headline, an optional one-line note, then the body.
     */
    private fun section(
        root: LinearLayout, headline: String, deck: String? = null, first: Boolean = false
    ): LinearLayout {
        root.addTo(Ui.text(this, headline, 21f, Ui.INK, Ui.SANS_BOLD), if (first) 8 else 34)
        if (deck != null) {
            val t = Ui.text(this, deck, 14.5f, Ui.INK_SOFT, Ui.SANS)
            t.setLineSpacing(0f, 1.1f)
            root.addTo(t, 4)
        }
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        root.addTo(body, 14)
        return body
    }

    private fun toggleRow(
        label: String, checked: Boolean, summary: String? = null, onChange: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(12), 0, dp(12))
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(Ui.text(this, label, 17f, Ui.INK, Ui.SANS))
        if (summary != null) {
            val note = Ui.text(this, summary, 13.5f, Ui.INK_SOFT, Ui.SANS)
            note.setLineSpacing(0f, 1.05f)
            left.addView(note)
        }
        val lead = lp(0, wrap, 1f)
        lead.rightMargin = dp(12)
        row.addView(left, lead)
        row.addView(Ui.toggle(this, checked, onChange))
        return row
    }

    /**
     * A label with its value on the right and a slider under it. [step] is the jump between values and
     * [fmt], if given, writes the value ("No limit", "10 pm") instead of "$value $unit".
     */
    private fun sliderRow(
        label: String, minV: Int, maxV: Int, value: Int, unit: String,
        step: Int = 1, fmt: ((Int) -> String)? = null, onChange: (Int) -> Unit
    ): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        val show = { v: Int ->
            val f = fmt
            if (f != null) f(v) else "$v $unit"
        }

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val valueText = Ui.text(this, show(value), 14f, Ui.INK_SOFT, Ui.SANS)
        head.addView(Ui.text(this, label, 16f, Ui.INK, Ui.SANS), lp(0, wrap, 1f))
        head.addView(valueText)

        val bar = SeekBar(this)
        bar.max = (maxV - minV) / step
        bar.progress = (value - minV) / step
        bar.progressTintList = ColorStateList.valueOf(Ui.PRIMARY)
        bar.progressBackgroundTintList = ColorStateList.valueOf(Ui.HAIR)
        bar.thumbTintList = ColorStateList.valueOf(Ui.PRIMARY)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val v = minV + p * step
                valueText.text = show(v)
                if (fromUser) onChange(v)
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
        val t = Ui.text(this, text, 14f, color, Ui.SANS)
        t.paintFlags = t.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        t.setPadding(0, dp(8), dp(8), dp(8))
        t.setOnClickListener { onClick() }
        return t
    }

    // ---- frame: title, pages, tab bar ---------------------------------------------------------

    /** The title and the guard's on/off word. They stay on screen on every tab. */
    private fun buildHeader(root: LinearLayout) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(20), dp(14), dp(20), dp(10))
        val title = Ui.text(this, "Pause", 28f, Ui.INK, Ui.SANS_BOLD)
        title.includeFontPadding = false
        row.addView(title, lp(0, wrap, 1f))
        // A dot and a word (never colour alone): On duty / Resting / Off.
        headerDot = View(this)
        val dotLp = lp(dp(9), dp(9))
        dotLp.rightMargin = dp(7)
        row.addView(headerDot, dotLp)
        statusWord = Ui.text(this, "", 14f, Ui.INK_SOFT, Ui.SANS_BOLD)
        row.addView(statusWord)
        root.addView(row, lp(match, wrap))
    }

    /** One scrolling page. Only the page of the chosen tab is visible. */
    private fun newPage(frame: FrameLayout): LinearLayout {
        val sv = ScrollView(this)
        sv.overScrollMode = View.OVER_SCROLL_NEVER
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(10), dp(20), dp(32))
        sv.addView(col)
        frame.addView(sv, FrameLayout.LayoutParams(match, match))
        pages.add(sv)
        return col
    }

    /** Five destinations along the bottom: an icon and a short word each. The open one sits on a soft sage pill. */
    private fun buildTabBar(root: LinearLayout) {
        root.rule(1f, 0, Ui.HAIR)
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(Ui.SURFACE)
        tabNames.forEachIndexed { i, name ->
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(0, dp(8), 0, dp(8))
            val holder = LinearLayout(this)
            holder.gravity = Gravity.CENTER
            holder.setPadding(dp(18), dp(4), dp(18), dp(4))
            val icon = TabIcon(this, i)
            holder.addView(icon, lp(dp(24), dp(24)))
            cell.addView(holder, lp(wrap, wrap))
            val word = Ui.text(this, name, 12f, Ui.INK_SOFT, Ui.SANS)
            word.maxLines = 1
            cell.addView(word, lp(wrap, wrap).also { it.topMargin = dp(2) })
            cell.contentDescription = name
            cell.isClickable = true
            cell.setOnClickListener {
                cell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                showTab(i)
            }
            bar.addView(cell, lp(0, wrap, 1f))
            tabMarks.add(holder)
            tabLabels.add(word)
            tabIcons.add(icon)
        }
        root.addView(bar, lp(match, wrap))
    }

    private fun showTab(i: Int) {
        tab = i
        // A song preview belongs to the Music tab; leaving it stops the sound.
        if (previewKey != null && i != musicTab) {
            MusicPlayer.stop()
            previewKey = null
            renderSongs()
        }
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        tabIcons.forEachIndexed { k, icon -> icon.chosen = (k == i) }
        tabMarks.forEachIndexed { k, m -> m.background = if (k == i) Ui.round(this, Ui.PRIMARY_SOFT, 16) else null }
        tabLabels.forEachIndexed { k, w ->
            w.setTextColor(if (k == i) Ui.PRIMARY else Ui.INK_SOFT)
            w.typeface = if (k == i) Ui.SANS_BOLD else Ui.SANS
        }
    }

    // ---- home: the front page -----------------------------------------------------------------

    /**
     * The daily overview: is Pause protecting me (a status card), how is today going (a summary card),
     * a calm reflection at night, then a few quick actions.
     */
    private fun buildHome(root: LinearLayout) {
        greeting = Ui.text(this, "Good morning", 22f, Ui.INK_SOFT, Ui.SANS)
        greeting.visibility = View.GONE
        root.addTo(greeting, 4)

        // B. Protection status
        statusCard = LinearLayout(this)
        statusCard.orientation = LinearLayout.VERTICAL
        statusCard.setPadding(dp(20), dp(20), dp(20), dp(20))
        val flag = LinearLayout(this)
        flag.orientation = LinearLayout.HORIZONTAL
        flag.gravity = Gravity.CENTER_VERTICAL
        cardDot = View(this)
        flag.addView(cardDot, lp(dp(9), dp(9)).also { it.rightMargin = dp(8) })
        flag.addView(Ui.label(this, "Your Pause status"), lp(0, wrap, 1f))
        mascot = ImageView(this)
        mascot.setImageResource(R.drawable.mascot_day)
        mascot.contentDescription = "Pip, the Pause mascot"
        flag.addView(mascot, lp(dp(56), dp(56)))
        statusCard.addView(flag, lp(match, wrap))
        heroTitle = Ui.text(this, "", 30f, Ui.INK, Ui.SANS_BOLD)
        heroTitle.includeFontPadding = false
        statusCard.addTo(heroTitle, 14)
        heroSub = Ui.text(this, "", 16f, Ui.INK_SOFT, Ui.SANS)
        heroSub.setLineSpacing(0f, 1.1f)
        statusCard.addTo(heroSub, 8)

        // Only while protection is off: how to switch it back on.
        statusBox = LinearLayout(this)
        statusBox.orientation = LinearLayout.VERTICAL
        statusBtn = Ui.button(this, "Turn protection on", true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Find “Pause” and switch it on", Toast.LENGTH_LONG).show()
        }
        statusBox.addTo(statusBtn, 0)
        helpBox = link("Switch greyed out? Open the ⋮ menu and allow restricted settings.") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        statusBox.addTo(helpBox, 6)
        statusCard.addTo(statusBox, 16)
        root.addTo(statusCard, 8)

        // Google Pay and some banking apps refuse to run while a sideloaded app has Accessibility on.
        payLink = link("Using Google Pay? Temporarily turn protection off first.") {
            val s = PauseService.instance
            if (s != null) {
                s.disableSelf()
                Toast.makeText(this, "Protection off. Switch it back on here when you're done.", Toast.LENGTH_LONG).show()
                payLink.postDelayed({ refreshStatus() }, 800)
            }
        }
        root.addTo(payLink, 4)

        // C. Today at a glance
        root.addTo(Ui.text(this, "Today at a glance", 21f, Ui.INK, Ui.SANS_BOLD), 28)
        todayBox = LinearLayout(this)
        todayBox.orientation = LinearLayout.VERTICAL
        todayBox.background = Ui.card(this)
        todayBox.setPadding(dp(20), dp(20), dp(20), dp(16))
        root.addTo(todayBox, 12)

        // D. Tonight's reflection (only at night)
        tonightBox = LinearLayout(this)
        tonightBox.orientation = LinearLayout.VERTICAL
        root.addTo(tonightBox, 0)

        // E. Quick actions
        root.addTo(Ui.text(this, "Quick actions", 21f, Ui.INK, Ui.SANS_BOLD), 30)
        val quick = listCard()
        root.addTo(quick, 12)
        buildPreview(quick)
        restRow = settingRow(quick, "Rest Pause", "Leave your guarded apps alone for a while.", "")
        restRow.view.setOnClickListener { showRestSheet() }
        buildKeepAlive(quick)
        appsRow = settingRow(quick, "Guarded apps", "Pause asks before these open.", "")
        appsRow.view.setOnClickListener { showTab(settingsTab) }
        trimCard(quick)

        // F. The small diagnostic line
        lastLeftNote = Ui.text(this, "", 12f, Ui.INK_SOFT, Ui.SANS)
        lastLeftNote.gravity = Gravity.CENTER
        root.addTo(lastLeftNote, 28)
    }

    // ---- stats --------------------------------------------------------------------------------

    private fun buildStats(root: LinearLayout) {
        // Today / 7 days / 30 days
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        listOf("Today", "7 days", "30 days").forEachIndexed { i, name ->
            val t = Ui.text(this, name, 15f, Ui.INK_SOFT, Ui.SANS)
            t.gravity = Gravity.CENTER
            t.minHeight = dp(44)
            t.setPadding(dp(16), dp(8), dp(16), dp(8))
            t.setOnClickListener {
                statsRange = i
                renderStats()
            }
            row.addView(t, lp(wrap, wrap).also { it.rightMargin = dp(8) })
            rangeLabels.add(t)
        }
        root.addTo(row)

        statsBody = LinearLayout(this)
        statsBody.orientation = LinearLayout.VERTICAL
        root.addTo(statsBody, 4)
    }

    /** Draws the whole Stats page again for the chosen range. Cheap: it only reads a few small records. */
    private fun renderStats() {
        rangeLabels.forEachIndexed { i, t ->
            val on = i == statsRange
            t.setTextColor(if (on) Ui.PRIMARY else Ui.INK_SOFT)
            t.typeface = if (on) Ui.SANS_BOLD else Ui.SANS
            t.background = if (on) Ui.box(this, Ui.PRIMARY_SOFT, 0, 0f, 16) else Ui.box(this, Color.TRANSPARENT, Ui.HAIR, 1f, 16)
        }

        val days = when (statsRange) {
            0 -> 1
            1 -> 7
            else -> 30
        }
        val now = Prefs.lastDays(this, days)
        val t = Prefs.sum(now)
        val prev = Prefs.sum(Prefs.lastDays(this, days, days))
        val body = statsBody
        body.removeAllViews()
        addTonight(body)

        // The big number: time spent inside the guarded apps, and how it compares.
        body.addTo(Ui.label(this, "Time in your guarded apps"), 16)
        body.addTo(Ui.text(this, Ui.duration(t.ms), 44f, Ui.INK, Ui.SANS_BOLD), 4)
        if (statsRange == 0) {
            if (prev.ms > 0L) {
                body.addTo(Ui.text(this, "Yesterday: ${Ui.duration(prev.ms)}", 15f, Ui.INK_SOFT, Ui.SANS), 2)
            }
        } else if (prev.ms > 0L) {
            val period = if (statsRange == 1) "the 7 days before" else "the 30 days before"
            val diff = t.ms - prev.ms
            val msg: String
            val tone: Int
            if (Math.abs(diff) < 30_000L) {
                msg = "About the same as $period"
                tone = Ui.INK_SOFT
            } else if (diff < 0L) {
                msg = "${Ui.duration(-diff)} less than $period"
                tone = Ui.INK
            } else {
                msg = "${Ui.duration(diff)} more than $period"
                tone = Ui.RED
            }
            body.addTo(Ui.text(this, msg, 15f, tone, Ui.SANS), 2)
        }
        if (days > 1 && t.ms > 0L) {
            body.addTo(Ui.text(this, "About ${Ui.duration(t.ms / days)} a day", 15f, Ui.INK_SOFT, Ui.SANS), 2)
        }

        val avg = if (t.checkIns > 0) Ui.duration(t.ms / t.checkIns, true) else "–"
        body.addTo(
            tileRow(
                listOf(
                    Pair(t.checkIns.toString(), "check-ins"),
                    Pair(avg, "per check-in"),
                    Pair(t.turnedBack.toString(), "turned back")
                )
            ),
            22
        )

        // Did you do what you came for? The answers, as a few sentences and a picture.
        addReflection(body, now, t)

        // Days in a row without tapping "Keep scrolling" (always the whole run, whatever range is chosen)
        val streak = Prefs.streak(this)
        val streakBox = section(body, "Streak", "Days in a row without tapping “Keep scrolling”. Today counts until you do.")
        streakBox.addTo(
            tileRow(
                listOf(
                    Pair(streak[0].toString(), if (streak[0] == 1) "day in a row" else "days in a row"),
                    Pair(streak[1].toString(), if (streak[1] == 1) "day, your best" else "days, your best")
                )
            )
        )

        // Charts
        if (statsRange == 0) {
            val box = section(body, "Through the day", "Minutes in your guarded apps, hour by hour. The dark bar is this hour.")
            val chart = BarChart(this)
            chart.set(now[0].second.hours.toList(), hourLabels(), Calendar.getInstance().get(Calendar.HOUR_OF_DAY), false)
            box.addTo(chart, 0, match, dp(150))
        } else {
            val box = section(body, "Day by day", "Minutes in your guarded apps each day. Today is the dark bar.")
            val chart = BarChart(this)
            chart.set(now.map { it.second.ms }, dayAxis(now), now.size - 1, days == 7)
            box.addTo(chart, 0, match, dp(160))

            // When in the day
            val hours = LongArray(24)
            for (d in now) {
                for (k in 0 until 24) hours[k] += d.second.hours[k]
            }
            var busiest = 0
            for (k in 1 until 24) {
                if (hours[k] > hours[busiest]) busiest = k
            }
            val deck = if (hours[busiest] > 0L) {
                "Minutes per hour of the day. Busiest around ${hourName(busiest)}."
            } else {
                "Minutes per hour of the day."
            }
            val box2 = section(body, "When you scroll", deck)
            val chart2 = BarChart(this)
            chart2.set(hours.toList(), hourLabels(), -1, false)
            box2.addTo(chart2, 0, match, dp(130))
        }

        // How the check-ins ended
        if (t.checkIns > 0) {
            val other = (t.checkIns - t.done - t.closed - t.left).coerceAtLeast(0)
            val box = section(body, "How check-ins ended")
            val split = SplitBar(this)
            split.set(
                listOf(
                    Pair(t.done.toLong(), Ui.PRIMARY),
                    Pair(t.closed.toLong(), Ui.INK_SOFT),
                    Pair(t.left.toLong(), Ui.HAIR),
                    Pair(other.toLong(), Ui.PAPER_SHADE)
                )
            )
            box.addTo(split, 0, match, dp(14))
            box.addTo(legendRow(Ui.PRIMARY, "You tapped Done", t.done), 12)
            box.addTo(legendRow(Ui.INK_SOFT, "You closed it at the stop screen", t.closed))
            box.addTo(legendRow(Ui.HAIR, "You just left the app", t.left))
            if (other > 0) box.addTo(legendRow(Ui.PAPER_SHADE, "Not finished yet", other))
        }

        // The two screens
        val screens = section(body, "The two screens")
        val pct = if (t.nudges > 0) "  (${(t.closed * 100 / t.nudges).coerceAtMost(100)}%)" else ""
        val screenRows = ArrayList<Pair<String, String>>()
        screenRows.add(Pair("Question screen shown", t.opened.toString()))
        screenRows.add(Pair("Stop screen shown", t.nudges.toString()))
        screenRows.add(Pair("You closed it", "${t.closed}$pct"))
        screenRows.add(Pair("You kept scrolling", t.kept.toString()))
        if (t.limits > 0) screenRows.add(Pair("Stopped by your daily limit", t.limits.toString()))
        kvList(screens, screenRows)

        // Which app (only when there is more than one)
        val used = t.apps.entries.filter { it.value >= 60_000L }.sortedByDescending { it.value }
        if (used.size >= 2) {
            val box = section(body, "By app")
            kvList(box, used.map { Pair(appName(it.key), Ui.duration(it.value)) })
        }

        // The last few check-ins, whatever the range
        val recent = section(body, "Recent check-ins")
        val visits = Prefs.visits(this).take(8)
        if (visits.isEmpty()) {
            recent.addTo(
                Ui.text(this, "Nothing yet. Each check-in is listed here once it ends.", 15f, Ui.INK_SOFT, Ui.SANS)
            )
        } else {
            visits.forEachIndexed { i, v ->
                if (i > 0) recent.rule(1f, 0, Ui.HAIR)
                val item = LinearLayout(this)
                item.orientation = LinearLayout.VERTICAL
                item.setPadding(0, dp(12), 0, dp(12))
                val head = LinearLayout(this)
                head.orientation = LinearLayout.HORIZONTAL
                head.gravity = Gravity.CENTER_VERTICAL
                head.addView(Ui.text(this, if (v.task.isEmpty()) "(no task)" else v.task, 17f, Ui.INK, Ui.SANS), lp(0, wrap, 1f))
                if (v.intent != Prefs.INTENT_NONE) {
                    val met = v.intent == Prefs.INTENT_MET
                    val tagLp = lp(wrap, wrap)
                    tagLp.leftMargin = dp(10)
                    head.addView(Ui.label(this, if (met) "Got it" else "Not quite", if (met) Ui.INK else Ui.INK_SOFT), tagLp)
                }
                item.addView(head, lp(match, wrap))
                item.addView(Ui.text(this, visitLine(v), 13.5f, Ui.INK_SOFT, Ui.SANS))
                recent.addView(item, lp(match, wrap))
            }
        }
    }

    /** Labels under a day-by-day chart: weekday names for 7 days, a date every week for 30, "Today" at the end. */
    private fun dayAxis(now: List<Pair<Long, DayStats>>): List<String> {
        val weekday = SimpleDateFormat("EEE", Locale.getDefault())
        val dayMonth = SimpleDateFormat("d MMM", Locale.getDefault())
        return now.mapIndexed { i, p ->
            val fromEnd = now.size - 1 - i
            when {
                fromEnd == 0 -> "Today"
                now.size == 7 -> weekday.format(Date(p.first))
                fromEnd % 7 == 0 -> dayMonth.format(Date(p.first))
                else -> ""
            }
        }
    }

    /**
     * "Did you do what you came for?" for the chosen range: one bold sentence, a few plain ones about what
     * stands out, and (for 7 and 30 days) a column of small squares per day. Only answered check-ins count;
     * ones you skipped or just left are mentioned but not scored.
     */
    private fun addReflection(body: LinearLayout, now: List<Pair<Long, DayStats>>, t: DayStats) {
        val box = section(body, "Did the time go where you intended?")
        val days = now.size
        val answered = t.met + t.notMet
        val period = when (days) {
            1 -> "today"
            7 -> "in the last 7 days"
            else -> "in the last 30 days"
        }

        // The recent list (the last 60 check-ins) tells us how long each kind took and what kept slipping.
        val cal = Calendar.getInstance()
        cal.timeInMillis = now.first().first
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val recent = Prefs.visits(this).filter { it.at >= start }

        val lead: String
        if (t.checkIns == 0) {
            lead = if (days == 1) "No check-ins yet today." else "No check-ins $period."
        } else if (answered == 0) {
            lead = if (t.checkIns == 1) "You checked in once $period, with no answer." else "You checked in ${t.checkIns} times $period, with no answers."
        } else if (t.met == answered) {
            lead = if (answered == 1) "You came for something $period, and got it." else "Every one of the $answered check-ins you answered $period got what you came for."
        } else if (t.met == 0) {
            lead = if (answered == 1) "The one check-in you answered $period did not go to plan." else "None of the $answered check-ins you answered $period got what you came for."
        } else {
            lead = "You got what you came for ${t.met} of $answered times $period (${t.met * 100 / answered}%)."
        }
        val leadView = Ui.text(this, lead, 19f, Ui.INK, Ui.SANS_BOLD)
        leadView.setLineSpacing(0f, 1.08f)
        box.addTo(leadView)

        val notes = ArrayList<String>()
        if (answered == 0) {
            notes.add(
                if (Prefs.askIntent(this)) {
                    "On the stop screen, the Check-in tab asks whether you did what you came for. The answers collect here."
                } else {
                    "The question is switched off in Settings, under Check-in."
                }
            )
        }

        // How long the two kinds of check-in ran
        val metMs = recent.filter { it.intent == Prefs.INTENT_MET }.map { it.ms }
        val notMs = recent.filter { it.intent == Prefs.INTENT_NOT }.map { it.ms }
        if (metMs.isNotEmpty() && notMs.isNotEmpty()) {
            val a = metMs.sum() / metMs.size
            val b = notMs.sum() / notMs.size
            if (Math.abs(a - b) >= 60_000L) {
                notes.add("In your recent check-ins, the ones that went to plan took ${Ui.duration(a)} on average. The ones that didn't took ${Ui.duration(b)}.")
            }
        }

        // The best and the hardest day
        if (days > 1) {
            val fmt = SimpleDateFormat(if (days == 7) "EEEE" else "EEE d MMM", Locale.getDefault())
            val rate = { d: DayStats -> d.met * 1000 / (d.met + d.notMet) }
            val ranked = now.filter { it.second.met + it.second.notMet > 0 }.sortedWith(
                compareBy<Pair<Long, DayStats>>(
                    { rate(it.second) }, { it.second.met + it.second.notMet }, { it.first }
                )
            )
            if (ranked.size >= 2) {
                val best = ranked.last()
                val worst = ranked.first()
                var s = "Your best day was ${fmt.format(Date(best.first))} (${best.second.met} of ${best.second.met + best.second.notMet})."
                if (rate(worst.second) < rate(best.second)) {
                    s += " The hardest was ${fmt.format(Date(worst.first))} (${worst.second.met} of ${worst.second.met + worst.second.notMet})."
                }
                notes.add(s)
            }
        }

        // A task that keeps coming back as "not quite"
        val slips = recent.filter { it.intent == Prefs.INTENT_NOT && it.task.isNotBlank() }
            .groupBy { it.task.trim().lowercase() }
        val worstTask = slips.entries.maxByOrNull { it.value.size }
        if (worstTask != null && worstTask.value.size >= 2) {
            notes.add("“${worstTask.value[0].task}” keeps slipping: ${worstTask.value.size} check-ins, not quite.")
        }

        for (n in notes) {
            val tv = Ui.text(this, n, 16f, Ui.INK_SOFT, Ui.SANS)
            tv.setLineSpacing(0f, 1.1f)
            box.addTo(tv, 10)
        }

        if (answered > 0) {
            if (days > 1) {
                val chart = IntentChart(this)
                chart.set(now.map { it.second.met }, now.map { it.second.notMet }, dayAxis(now), now.size - 1)
                box.addTo(chart, 18, match, dp(130))
            }
            box.addTo(legendRow(Ui.PRIMARY, "Got what you came for", t.met), if (days > 1) 10 else 16)
            box.addTo(legendRow(Ui.PAPER, "Not quite", t.notMet))
            val unanswered = (t.done + t.closed + t.left - answered).coerceAtLeast(0)
            if (unanswered > 0) {
                val word = if (unanswered == 1) "check-in was" else "check-ins were"
                box.addTo(
                    Ui.text(this, "$unanswered $word not answered: skipped, or you just left the app.", 14f, Ui.INK_SOFT, Ui.SANS),
                    6
                )
            }
        }
    }

    /**
     * Tonight's reflection: that day's numbers in a few plain sentences, ending with one thing for tomorrow.
     * Only at night (9 pm until 4 am; after midnight it still talks about the day that just ended).
     */
    private fun addTonight(parent: LinearLayout) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour in 4..20) return
        val late = hour < 4 // after midnight: the day that just ended is yesterday
        val day = Prefs.sum(Prefs.lastDays(this, 1, if (late) 1 else 0))
        val before = Prefs.sum(Prefs.lastDays(this, 1, if (late) 2 else 1))
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.background = Ui.box(this, Ui.PRIMARY_SOFT, 0, 0f, 22)
        panel.setPadding(dp(20), dp(16), dp(20), dp(20))
        val box = section(panel, "Tonight’s reflection", if (late) "A look back at the day that just ended." else "A look back before you sleep.", first = true)

        val lead: String
        if (day.ms < 30_000L && day.checkIns == 0) {
            lead = "A quiet day: you hardly touched your guarded apps."
        } else {
            val diff = day.ms - before.ms
            val cmp = if (before.ms <= 0L) "" else if (Math.abs(diff) < 30_000L) ", about the same as the day before" else if (diff < 0L) ", ${Ui.duration(-diff)} less than the day before" else ", ${Ui.duration(diff)} more than the day before"
            lead = "${Ui.duration(day.ms)} in your guarded apps$cmp."
        }
        val leadView = Ui.text(this, lead, 19f, Ui.INK, Ui.SANS_BOLD)
        leadView.setLineSpacing(0f, 1.08f)
        box.addTo(leadView)

        val notes = ArrayList<String>()
        if (day.checkIns > 0) {
            notes.add(
                if (day.kept == 0) "${day.checkIns} ${if (day.checkIns == 1) "check-in" else "check-ins"}, and you never tapped “Keep scrolling”."
                else "${day.checkIns} ${if (day.checkIns == 1) "check-in" else "check-ins"}. You kept scrolling ${day.kept} ${if (day.kept == 1) "time" else "times"}."
            )
        } else if (day.kept > 0) {
            notes.add("You kept scrolling ${day.kept} ${if (day.kept == 1) "time" else "times"}.")
        }
        val answered = day.met + day.notMet
        if (answered > 0) notes.add("You got what you came for ${day.met} of $answered times.")
        var busiest = 0
        for (k in 1 until 24) if (day.hours[k] > day.hours[busiest]) busiest = k
        if (day.hours[busiest] >= 5 * 60_000L) notes.add("Your busiest hour was around ${hourName(busiest)}.")
        val run = Prefs.streak(this)[0]
        if (run >= 2) notes.add("Your streak is $run days.")

        // One thing for tomorrow
        val tomorrow = when {
            day.kept == 0 && day.checkIns > 0 -> "Tomorrow: do it again."
            day.kept > 0 && day.hours[busiest] >= 5 * 60_000L -> "Tomorrow: when the stop screen comes around ${hourName(busiest)}, tap “I'm done” the first time."
            day.kept > 0 -> "Tomorrow: tap “I'm done” the first time the stop screen comes."
            else -> "Tomorrow: nothing to fix. Keep it that way."
        }
        notes.add(tomorrow)

        notes.forEachIndexed { i, n ->
            val tv = Ui.text(this, n, 16f, if (i == notes.size - 1) Ui.INK else Ui.INK_SOFT, if (i == notes.size - 1) Ui.SANS_BOLD else Ui.SANS)
            tv.setLineSpacing(0f, 1.1f)
            box.addTo(tv, 10)
        }
        parent.addTo(panel, 20)
    }

    private fun appName(pkg: String): String = Prefs.APPS.firstOrNull { it.first == pkg }?.second ?: pkg

    /** A row of big numbers with a small caption under each. Each item is (number, caption). */
    private fun tileRow(items: List<Pair<String, String>>): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (item in items) {
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.addView(Ui.text(this, item.first, 25f, Ui.INK, Ui.SANS_BOLD))
            col.addView(Ui.text(this, item.second, 13f, Ui.INK_SOFT, Ui.SANS))
            row.addView(col, lp(0, wrap, 1f))
        }
        return row
    }

    /** Label on the left, value on the right, a hairline between rows. */
    private fun kvList(box: LinearLayout, rows: List<Pair<String, String>>) {
        rows.forEachIndexed { i, r ->
            if (i > 0) box.rule(1f, 0, Ui.HAIR)
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(11), 0, dp(11))
            row.addView(Ui.text(this, r.first, 16f, Ui.INK, Ui.SANS), lp(0, wrap, 1f))
            row.addView(Ui.text(this, r.second, 16f, Ui.INK, Ui.SANS_BOLD))
            box.addView(row, lp(match, wrap))
        }
    }

    /** A colour swatch, a label and a count, for reading the split bar. */
    private fun legendRow(color: Int, label: String, n: Int): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(6), 0, dp(6))
        val swatch = View(this)
        swatch.background = Ui.box(this, color, Ui.HAIR, 1f)
        row.addView(swatch, lp(dp(12), dp(12)))
        val text = lp(0, wrap, 1f)
        text.leftMargin = dp(10)
        row.addView(Ui.text(this, label, 15f, Ui.INK, Ui.SANS), text)
        row.addView(Ui.text(this, n.toString(), 15f, Ui.INK, Ui.SANS_BOLD))
        return row
    }

    private fun hourLabels(): List<String> = (0 until 24).map { h ->
        when (h) {
            0 -> "12a"
            6 -> "6a"
            12 -> "12p"
            18 -> "6p"
            else -> ""
        }
    }

    private fun hourName(h: Int): String {
        val hh = if (h % 12 == 0) 12 else h % 12
        return "$hh ${if (h < 12) "am" else "pm"}"
    }

    /** "Today, 11:02 am" / "Yesterday, 9:15 pm" / "Mon 4 Nov, 8:30 am". */
    private fun whenLabel(at: Long): String {
        val then = Calendar.getInstance()
        then.timeInMillis = at
        val now = Calendar.getInstance()
        val sameYear = then.get(Calendar.YEAR) == now.get(Calendar.YEAR)
        val dayDiff = if (sameYear) now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR) else -1
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(at))
        val dayName = when (dayDiff) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(at))
        }
        return "$dayName, $time"
    }

    /** The grey line under a recent check-in: when, how long, stop screens, how it ended. */
    private fun visitLine(v: Visit): String {
        val parts = ArrayList<String>()
        parts.add(whenLabel(v.at))
        if (v.app.isNotEmpty() && Prefs.guarded(this).size > 1) parts.add(appName(v.app))
        parts.add(Ui.duration(v.ms))
        if (v.nudges == 1) parts.add("stop screen once") else if (v.nudges > 1) parts.add("stop screen ${v.nudges} times")
        parts.add(
            when (v.end) {
                Prefs.END_DONE -> "tapped Done"
                Prefs.END_CLOSED -> "closed at the stop screen"
                else -> "left the app"
            }
        )
        return parts.joinToString("  ·  ")
    }

    // ---- your words ---------------------------------------------------------------------------

    private fun buildQuotes(root: LinearLayout) {
        val body = section(
            root, "Your reminders",
            "A few words to bring you back to what matters. Tap ♪ under a quote to pick its song.",
            first = true
        )

        quoteList = LinearLayout(this)
        quoteList.orientation = LinearLayout.VERTICAL
        quoteList.background = Ui.card(this)
        quoteList.setPadding(dp(16), dp(4), dp(16), dp(8))
        body.addTo(quoteList)

        val input = EditText(this)
        input.hint = "Write a line to remind yourself…"
        input.setHintTextColor(Ui.HINT)
        input.setTextColor(Ui.INK)
        input.typeface = Ui.SANS
        input.textSize = 17f
        input.background = Ui.box(this, Ui.SURFACE, Ui.HAIR, 1f, 14)
        input.setPadding(dp(16), dp(14), dp(16), dp(14))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.maxLines = 4
        body.addTo(input, 16)

        body.addTo(Ui.button(this, "Add quote", true) {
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
            quoteList.addTo(Ui.text(this, "No quotes yet. A starter line shows until you add one.", 14.5f, Ui.INK_SOFT, Ui.SANS).also { it.setPadding(0, dp(14), 0, dp(10)) })
            return
        }
        qs.forEachIndexed { i, q ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.setPadding(0, dp(14), 0, dp(4))

            val qt = Ui.text(this, "“${q.text}”", 18f, Ui.INK, Ui.QUOTE)
            qt.setLineSpacing(0f, 1.12f)
            item.addTo(qt)

            val meta = LinearLayout(this)
            meta.orientation = LinearLayout.HORIZONTAL
            meta.gravity = Gravity.CENTER_VERTICAL

            val song = Ui.text(this, "♪  " + Prefs.songLabel(this, q) + "  ▾", 13.5f, Ui.INK_SOFT, Ui.SANS)
            song.maxLines = 1
            song.ellipsize = TextUtils.TruncateAt.END
            song.setPadding(0, dp(8), dp(8), dp(8))
            song.setOnClickListener { chooseSong(i) }
            meta.addView(song, lp(0, wrap, 1f))

            val del = Ui.text(this, "Remove", 13.5f, Ui.RED, Ui.SANS)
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
        trimCard(quoteList)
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
            root, "Your sound",
            "Songs that play with the stop screen. Give a quote its own song under Quotes, or let Shuffle pick one.",
            first = true
        )

        val musicCard = listCard()
        musicCard.addView(toggleRow("Play music on the stop screen", Prefs.musicEnabled(this)) { on ->
            Prefs.setMusicEnabled(this, on)
        }, lp(match, wrap))
        body.addTo(musicCard)

        songList = LinearLayout(this)
        songList.orientation = LinearLayout.VERTICAL
        songList.background = Ui.card(this)
        songList.setPadding(dp(16), dp(4), dp(16), dp(4))
        body.addTo(songList, 12)

        body.addTo(Ui.button(this, "Add songs from my phone", false) { pickSongs() }, 16)
        renderSongs()
    }

    private fun renderSongs() {
        songList.removeAllViews()
        songRow(Prefs.SONG_BUILTIN, "Built-in calm loop", null, false, emptyList())
        for (s in Prefs.songs(this)) songRow(s.id, s.name, s.uri, true, s.parts)
        trimCard(songList)
    }

    private fun songRow(key: String, name: String, uri: String?, removable: Boolean, parts: List<Part>) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4), 0, dp(4))

        val playing = previewKey == key
        val play = Ui.text(this, if (playing) "■" else "▶︎", 18f, Ui.INK, Ui.SANS_BOLD)
        play.gravity = Gravity.CENTER
        play.setPadding(dp(2), dp(10), dp(16), dp(10))
        play.setOnClickListener { togglePreview(key, uri, parts) }
        row.addView(play)

        // the name, and under it which part of the song plays (tap to choose)
        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        val nm = Ui.text(this, name, 16f, Ui.INK, Ui.SANS)
        nm.maxLines = 1
        nm.ellipsize = TextUtils.TruncateAt.END
        mid.addView(nm)
        if (removable) {
            val label = when (parts.size) {
                0 -> "Whole song  ·  choose parts ›"
                1 -> "1 part  ·  edit ›"
                else -> "${parts.size} parts  ·  edit ›"
            }
            val pl = Ui.text(this, label, 13.5f, Ui.INK_SOFT, Ui.SANS)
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
            val del = Ui.text(this, "Remove", 13.5f, Ui.RED, Ui.SANS)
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

    // ---- settings: grouped rows ---------------------------------------------------------------

    /** One tappable line: a title, a note under it, a value on the right and a small arrow. */
    private class SettingRow(val view: LinearLayout, val value: TextView, val summary: TextView?)

    private fun settingRow(root: LinearLayout, title: String, summary: String?, value: String): SettingRow {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(14), 0, dp(14))

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(Ui.text(this, title, 17f, Ui.INK, Ui.SANS))
        val note = if (summary != null) {
            val s = Ui.text(this, summary, 13.5f, Ui.INK_SOFT, Ui.SANS)
            s.setLineSpacing(0f, 1.05f)
            left.addView(s)
            s
        } else {
            null
        }
        val lead = lp(0, wrap, 1f)
        lead.rightMargin = dp(12)
        row.addView(left, lead)

        val v = Ui.text(this, value, 15f, Ui.INK_SOFT, Ui.SANS)
        row.addView(v)
        val arrow = Ui.text(this, "›", 24f, Ui.HINT, Ui.SANS)
        arrow.setPadding(dp(10), 0, 0, 0)
        row.addView(arrow)

        row.isClickable = true
        Ui.press(row)
        root.addView(row, lp(match, wrap))
        root.rule(1f, 0, Ui.HAIR)
        return SettingRow(row, v, note)
    }

    /** A white rounded card that holds a list of rows, like the grouped lists in most apps. */
    private fun listCard(): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = Ui.card(this)
        card.setPadding(dp(16), dp(4), dp(16), dp(4))
        return card
    }

    /** Removes the divider left under a card's last row. */
    private fun trimCard(card: LinearLayout) {
        val n = card.childCount
        if (n == 0) return
        val last = card.getChildAt(n - 1)
        if (last !is ViewGroup && last !is TextView && last.layoutParams.height <= dp(2)) card.removeViewAt(n - 1)
    }

    /** A heading, an optional note, then the card that the group's rows go into. */
    private fun group(root: LinearLayout, name: String, first: Boolean = false, note: String? = null): LinearLayout {
        root.addTo(Ui.text(this, name, 14f, Ui.INK_SOFT, Ui.SANS_BOLD).also { it.setPadding(dp(4), 0, 0, 0) }, if (first) 4 else 26)
        if (note != null) root.addTo(Ui.text(this, note, 14f, Ui.INK_SOFT, Ui.SANS).also { it.setPadding(dp(4), 0, dp(4), 0) }, 4)
        val card = listCard()
        root.addTo(card, 8)
        settingCards.add(card)
        return card
    }

    private fun switchRow(root: LinearLayout, title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
        root.addView(toggleRow(title, checked, summary, onChange), lp(match, wrap))
        root.rule(1f, 0, Ui.HAIR)
    }

    /** A row that shows a number. Tapping it opens a small sheet with a slider. */
    private fun numberRow(
        root: LinearLayout, title: String, summary: String, min: Int, max: Int, step: Int,
        get: () -> Int, set: (Int) -> Unit, fmt: (Int) -> String
    ) {
        val row = settingRow(root, title, summary, fmt(get()))
        row.view.setOnClickListener {
            showSheet(title, summary, { body ->
                body.addView(sliderRow("Set to", min, max, get(), "", step = step, fmt = fmt) { set(it) })
            }) {
                row.value.text = fmt(get())
                refreshStats()
            }
        }
    }

    /** A paper card with a title, your controls and a Done button. [onDone] runs when it closes. */
    private fun showSheet(title: String, deck: String?, build: (LinearLayout) -> Unit, onDone: () -> Unit) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(24), dp(22), dp(24), dp(20))
        col.addView(Ui.text(this, title, 24f, Ui.INK, Ui.SANS_BOLD))
        if (deck != null) {
            val t = Ui.text(this, deck, 14.5f, Ui.INK_SOFT, Ui.SANS)
            t.setLineSpacing(0f, 1.1f)
            col.addTo(t, 6)
        }
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        col.addTo(body, 18)
        build(body)

        val scroll = ScrollView(this)
        scroll.addView(col)
        val dialog = AlertDialog.Builder(this).setView(scroll).create()
        col.addTo(Ui.button(this, "Done", true) { dialog.dismiss() }, 22)
        dialog.setOnDismissListener { onDone() }
        dialog.show()
        dialog.window?.setBackgroundDrawable(Ui.box(this, Ui.SURFACE, Ui.HAIR, 1f, 22))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    private fun restUntilText(): String {
        val u = Prefs.restUntil(this)
        return if (u == Long.MAX_VALUE) "until you turn it back on"
        else "until " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(u))
    }

    /** Rest Pause: choose how long Pause stays out of the way (for example while Instagram is in a floating window). */
    private fun showRestSheet() {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(24), dp(22), dp(24), dp(20))
        col.addView(Ui.text(this, "Rest Pause", 24f, Ui.INK, Ui.SANS_BOLD))
        val resting = Prefs.resting(this)
        val deck = Ui.text(
            this,
            if (resting) "Pause is resting " + restUntilText() + ". Your guarded apps open freely."
            else "Pause leaves your guarded apps alone, with no check-in and no timer, until the time is up.",
            14.5f, Ui.INK_SOFT, Ui.SANS
        )
        deck.setLineSpacing(0f, 1.1f)
        col.addTo(deck, 6)
        val dialog = AlertDialog.Builder(this).setView(col).create()
        fun rest(until: Long) {
            Prefs.setRestUntil(this, until)
            refreshStatus()
            dialog.dismiss()
        }
        col.addTo(Ui.button(this, "15 minutes", false) { rest(System.currentTimeMillis() + 15 * 60_000L) }, 18)
        col.addTo(Ui.button(this, "1 hour", false) { rest(System.currentTimeMillis() + 60 * 60_000L) }, 10)
        col.addTo(Ui.button(this, "Until I turn it back on", false) { rest(Long.MAX_VALUE) }, 10)
        if (resting) col.addTo(Ui.button(this, "Turn Pause back on", true) { rest(0L) }, 16)
        dialog.show()
        dialog.window?.setBackgroundDrawable(Ui.box(this, Ui.SURFACE, Ui.HAIR, 1f, 22))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    private fun buildSettings(root: LinearLayout) {
        var card: LinearLayout
        card = group(root, "Stop screen", first = true)
        numberRow(
            card, "First stop screen", "After you check in.", 1, 15, 1,
            { Prefs.firstMin(this) }, { Prefs.setFirstMin(this, it) }
        ) { "$it min" }
        numberRow(
            card, "Remind me again", "Every so often while you stay.", 1, 10, 1,
            { Prefs.repeatMin(this) }, { Prefs.setRepeatMin(this, it) }
        ) { "$it min" }
        numberRow(
            card, "Same task if I come back", "Back within this time, you are not asked again.", 1, 10, 1,
            { Prefs.graceMin(this) }, { Prefs.setGraceMin(this, it) }
        ) { "$it min" }
        switchRow(
            card, "Show today’s stats on the stop screen",
            "A few small lines: time today, whether you got what you came for, your streak. Only the ones that matter at that moment.",
            Prefs.showFacts(this)
        ) { Prefs.setShowFacts(this, it) }

        card = group(root, "The wait")
        switchRow(card, "Wait before “Keep scrolling”", "Eight seconds before the button works.", Prefs.hardMode(this)) {
            Prefs.setHardMode(this, it)
        }
        switchRow(
            card, "Wait longer each time",
            "Six seconds more every time you keep scrolling in a check-in, up to 45.", Prefs.growWait(this)
        ) { Prefs.setGrowWait(this, it) }

        card = group(root, "Check-in")
        switchRow(
            card, "Ask if I did it",
            "The stop screen opens on a Check-in tab that asks whether you did what you came for, then shows the day's results. The answers also collect under Insights.",
            Prefs.askIntent(this)
        ) { Prefs.setAskIntent(this, it) }

        card = group(root, "Limits and schedule")
        numberRow(
            card, "Daily limit", "Per app, per day. Once it is used up, the stop screen comes first.", 0, 180, 5,
            { Prefs.dailyLimitMin(this) }, { Prefs.setDailyLimitMin(this, it) }
        ) { if (it == 0) "No limit" else "$it min" }
        switchRow(
            card, "Skip floating windows",
            "If a guarded app is in a floating, pop-up, split-screen or picture-in-picture window, Pause leaves it alone.",
            Prefs.skipFloating(this)
        ) { Prefs.setSkipFloating(this, it) }
        switchRow(
            card, "YouTube: Shorts only",
            "Pause guards YouTube only while Shorts are playing. Normal videos are left alone. Needs YouTube to be in the Guarded apps list.",
            Prefs.youtubeShortsOnly(this)
        ) { Prefs.setYoutubeShortsOnly(this, it) }
        val hours = settingRow(card, "Guard hours", hoursRowSummary(), hoursRowValue())
        hours.view.setOnClickListener {
            showSheet(
                "Guard hours", "Pause only asks inside the hours and days you pick. Outside them, apps just open.",
                { body -> fillHours(body) }
            ) {
                hours.value.text = hoursRowValue()
                hours.summary?.text = hoursRowSummary()
                refreshStatus()
            }
        }

        card = group(root, "Guarded apps", note = "Pause asks before these open.")
        for ((pkg, label) in Prefs.APPS) appRow(card, pkg, label)

        card = group(root, "Timer pill")
        val timer = settingRow(
            card, "Timer position", "Drag the timer anywhere while it is showing. Pause remembers the spot.", "Put back"
        )
        timer.view.setOnClickListener {
            Prefs.resetPill(this)
            Toast.makeText(this, "The timer is back at the top", Toast.LENGTH_SHORT).show()
        }
            settingCards.forEach { trimCard(it) }
    }

    // ---- guarded apps: the real icon, in newsprint grey ---------------------------------------

    private fun appRow(root: LinearLayout, pkg: String, label: String) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(10))

        val icon = appIcon(pkg, label)
        row.addView(icon, lp(dp(40), dp(40)))

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(Ui.text(this, label, 17f, Ui.INK, Ui.SANS))
        if (!isInstalled(pkg)) left.addView(Ui.text(this, "Not installed", 13.5f, Ui.INK_SOFT, Ui.SANS))
        val lead = lp(0, wrap, 1f)
        lead.leftMargin = dp(14)
        lead.rightMargin = dp(12)
        row.addView(left, lead)

        val on = Prefs.guarded(this).contains(pkg)
        icon.alpha = if (on) 1f else 0.4f
        row.addView(Ui.toggle(this, on) { checked ->
            val s = Prefs.guarded(this).toMutableSet()
            if (checked) s.add(pkg) else s.remove(pkg)
            Prefs.setGuarded(this, s)
            icon.alpha = if (checked) 1f else 0.4f
            refreshStatus()
            refreshStats()
        })
        root.addView(row, lp(match, wrap))
        root.rule(1f, 0, Ui.HAIR)
    }

    private fun isInstalled(pkg: String): Boolean {
        return try {
            packageManager.getApplicationInfo(pkg, 0)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** The app's own icon turned grey, so it sits in the page like a printed photograph. A letter if it isn't installed. */
    private fun appIcon(pkg: String, label: String): View {
        try {
            val iv = ImageView(this)
            iv.setImageDrawable(packageManager.getApplicationIcon(pkg))
            val grey = ColorMatrix()
            grey.setSaturation(0f)
            iv.setColorFilter(ColorMatrixColorFilter(grey))
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.background = Ui.round(this, Ui.PAPER_SHADE, 9)
            iv.clipToOutline = true
            return iv
        } catch (e: Exception) {
            val t = Ui.text(this, label.substring(0, 1), 20f, Ui.INK_SOFT, Ui.SANS_BOLD)
            t.gravity = Gravity.CENTER
            t.background = Ui.box(this, Color.TRANSPARENT, Ui.HAIR, 1f)
            return t
        }
    }

    // ---- guard hours --------------------------------------------------------------------------

    /** Monday first, as the days are shown. The numbers are Prefs' bits: 0 = Sunday ... 6 = Saturday. */
    private val weekdayBits = listOf(1, 2, 3, 4, 5, 6, 0)
    private val weekdayShort = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** The controls inside the Guard hours sheet. */
    private fun fillHours(body: LinearLayout) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val note = Ui.text(this, "", 14f, Ui.INK_SOFT, Ui.SANS)
        val refresh = { note.text = hoursSummary() }

        body.addView(toggleRow("Only guard at certain times", Prefs.hoursOn(this)) { on ->
            Prefs.setHoursOn(this, on)
            box.visibility = if (on) View.VISIBLE else View.GONE
        })
        box.addTo(
            sliderRow("From", 0, 23, Prefs.hoursFrom(this), "", fmt = { v -> hourName(v) }) {
                Prefs.setHoursFrom(this, it)
                refresh()
            }, 8
        )
        box.addTo(
            sliderRow("Until", 0, 23, Prefs.hoursTo(this), "", fmt = { v -> hourName(v) }) {
                Prefs.setHoursTo(this, it)
                refresh()
            }, 16
        )
        box.addTo(daysRow(refresh), 18)
        box.addTo(note, 8)
        refresh()
        box.visibility = if (Prefs.hoursOn(this)) View.VISIBLE else View.GONE
        body.addView(box)
    }

    /** Seven letters, Monday first. Tap one to switch that day on or off. */
    private fun daysRow(onChange: () -> Unit): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val cells = ArrayList<TextView>()

        fun paint() {
            val mask = Prefs.daysMask(this)
            for (k in 0 until 7) {
                val on = ((mask shr weekdayBits[k]) and 1) == 1
                val t = cells[k]
                t.setTextColor(if (on) Ui.INK else Ui.INK_SOFT)
                t.typeface = if (on) Ui.SANS_BOLD else Ui.SANS
                t.paintFlags = if (on) (t.paintFlags or Paint.UNDERLINE_TEXT_FLAG) else (t.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv())
            }
        }

        for (k in 0 until 7) {
            val t = Ui.text(this, weekdayShort[k].substring(0, 1), 18f, Ui.INK_SOFT, Ui.SANS)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(10), 0, dp(10))
            t.setOnClickListener {
                Prefs.setDaysMask(this, Prefs.daysMask(this) xor (1 shl weekdayBits[k]))
                paint()
                onChange()
            }
            row.addView(t, lp(0, wrap, 1f))
            cells.add(t)
        }
        paint()
        return row
    }

    /** "every day" / "Mon, Tue, Wed" / "no days". */
    private fun daysSummary(): String {
        val mask = Prefs.daysMask(this)
        val chosen = (0 until 7).filter { ((mask shr weekdayBits[it]) and 1) == 1 }.map { weekdayShort[it] }
        return when {
            chosen.size == 7 -> "every day"
            chosen.isEmpty() -> "no days"
            else -> chosen.joinToString(", ")
        }
    }

    /** "Guarding 10 pm to 6 am, Mon, Tue, Wed." */
    private fun hoursSummary(): String {
        val from = Prefs.hoursFrom(this)
        val to = Prefs.hoursTo(this)
        val days = daysSummary()
        val dayText = if (days == "no days") "no days, so Pause stays quiet" else days
        val time = if (from == to) "all day" else "${hourName(from)} to ${hourName(to)}"
        val nights = if (from > to && days != "no days") " A night belongs to the day it starts on." else ""
        return "Guarding $time, $dayText.$nights"
    }

    private fun hoursRowValue(): String {
        if (!Prefs.hoursOn(this)) return "Any time"
        val from = Prefs.hoursFrom(this)
        val to = Prefs.hoursTo(this)
        return if (from == to) "All day" else "${hourName(from)} – ${hourName(to)}"
    }

    private fun hoursRowSummary(): String {
        if (!Prefs.hoursOn(this)) return "Guard at any hour, every day."
        return daysSummary().replaceFirstChar { it.uppercase() } + "."
    }

    // ---- keep running -------------------------------------------------------------------------

    private fun step(body: LinearLayout, num: String, head: String, tip: String, btn: String?, onBtn: (() -> Unit)?) {
        body.addTo(Ui.text(this, "$num.  $head", 16f, Ui.INK, Ui.SANS_BOLD), 20)
        val t = Ui.text(this, tip, 14f, Ui.INK_SOFT, Ui.SANS)
        t.setLineSpacing(0f, 1.1f)
        body.addTo(t, 4)
        if (btn != null && onBtn != null) body.addTo(Ui.button(this, btn, false) { onBtn() }, 10)
    }

    private fun setKeepOpen(open: Boolean) {
        keepBody.visibility = if (open) View.VISIBLE else View.GONE
        keepRow.value.text = if (open) "Hide" else "Steps"
    }

    private fun buildKeepAlive(root: LinearLayout) {
        // A row like the others; its steps stay folded away until it is tapped (or until something needs fixing).
        keepRow = settingRow(root, "Keep Pause running", "Checking…", "Steps")
        keepRow.view.setOnClickListener { setKeepOpen(keepBody.visibility != View.VISIBLE) }

        keepBody = LinearLayout(this)
        keepBody.orientation = LinearLayout.VERTICAL
        keepBody.visibility = View.GONE
        root.addTo(keepBody, 0)
        val body = keepBody

        val deck = Ui.text(
            this, "Some phones close background apps when you swipe them away. Do these once.",
            14.5f, Ui.INK_SOFT, Ui.SANS
        )
        deck.setLineSpacing(0f, 1.1f)
        body.addTo(deck, 12)

        batteryRow = Ui.text(this, "", 15f, Ui.INK, Ui.SANS_BOLD)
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
        body.rule(1f, 16, Ui.HAIR)
    }

    // ---- preview ------------------------------------------------------------------------------

    private fun buildPreview(root: LinearLayout) {
        val row = settingRow(root, "Preview the stop screen", "See it now, before it surprises you.", "")
        row.view.setOnClickListener {
            val s = PauseService.instance
            if (s == null) {
                Toast.makeText(this, "Turn the guard on first", Toast.LENGTH_SHORT).show()
            } else {
                s.previewNudge()
                // If the phone blocks the full screen, the service finds out after a moment.
                blockedBox.postDelayed({ refreshBlocked() }, 2300)
            }
        }

        // Shown only if the phone refused to open the full-screen stop screen from the background.
        blockedBox = LinearLayout(this)
        blockedBox.orientation = LinearLayout.VERTICAL
        val blockedText = Ui.text(
            this,
            "Your phone blocked the full-screen stop screen, so Pause drew a plain one over Instagram, " +
                "and Instagram keeps playing under it. Allow “Display pop-up windows while running in " +
                "the background” for Pause (on Xiaomi: Other permissions), then preview again.",
            14f, Ui.RED, Ui.SANS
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
        root.addTo(blockedBox, 14)
    }

    // ---- refreshers ---------------------------------------------------------------------------

    private fun serviceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun guardedList(): List<String> {
        val on = Prefs.guarded(this)
        return Prefs.APPS.filter { on.contains(it.first) }.map { it.second }
    }

    private fun joinNames(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

    private fun refreshStatus() {
        val on = serviceEnabled()
        val active = Prefs.guardActiveNow(this)
        val rest = Prefs.resting(this)
        val names = guardedList()
        restRow.value.text = if (rest) "Resting" else ""
        mascot.setImageResource(if (!on || rest || !active || Reflection.isNight()) R.drawable.mascot_night else R.drawable.mascot_day)

        // "Resting": the guard is on but your guard hours say it should stay quiet right now.
        statusWord.text = if (!on) "Off" else if (active) "On duty" else "Resting"
        statusWord.setTextColor(if (on) Ui.INK_SOFT else Ui.RED)

        val dotColor = if (!on) Ui.RED else if (active) Ui.PRIMARY else Ui.HINT
        headerDot.background = Ui.round(this, dotColor, 5)
        cardDot.background = Ui.round(this, dotColor, 5)
        statusCard.background = Ui.box(
            this, if (!on) Ui.ACCENT_SOFT else if (active) Ui.PRIMARY_SOFT else Ui.PAPER_SHADE, 0, 0f, 22
        )
        heroTitle.text = if (!on) "Protection is off." else if (active) "You’re protected." else "You’re resting."
        heroTitle.setTextColor(if (on) Ui.INK else Ui.RED)
        heroSub.text = when {
            !on && Prefs.guardWasOn(this) ->
                "Android switched protection off in the background. Turn it back on, then open " +
                    "“Keep Pause running” below."
            !on -> "Protection is switched off, so your guarded apps open without a check-in. Turn it on when you want it back."
            names.isEmpty() -> "No app is guarded yet. Choose some in Settings."
            rest -> "You asked Pause to rest " + restUntilText() + ". Your guarded apps open freely until then."
            !active -> "It’s outside your guard hours, so your guarded apps open freely."
            else -> "A quick check-in comes before your guarded apps open."
        }
        payLink.visibility = if (on) View.VISIBLE else View.GONE
        statusBox.visibility = if (on) View.GONE else View.VISIBLE
        appsRow.value.text = when (names.size) {
            0 -> "None"
            1 -> names[0]
            else -> "${names.size} apps"
        }
    }

    private fun refreshKeepAlive() {
        val ok = KeepAlive.isBatteryUnrestricted(this)
        batteryRow.text = if (ok) "✓  Battery: unrestricted" else "!  Android still limits Pause in the background"
        batteryRow.setTextColor(if (ok) Ui.INK else Ui.RED)
        batteryBtn.visibility = if (ok) View.GONE else View.VISIBLE
        keepRow.summary?.text = if (ok) "Battery is unrestricted. Open the steps if it stops working." else "Android still limits Pause in the background."
        keepRow.summary?.setTextColor(if (ok) Ui.INK_SOFT else Ui.RED)
        // Open the section on its own when something there needs fixing.
        if (!ok || (Prefs.guardWasOn(this) && !serviceEnabled())) setKeepOpen(true)
    }

    /** Today on the front page: the big number, a few small ones, the day by the hour, and any limits. */
    private fun refreshStats() {
        // A greeting only in the morning (from 4 until 9); no greeting the rest of the day.
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        greeting.visibility = if (hour in 4..8) View.VISIBLE else View.GONE

        val t = Prefs.today(this)
        val y = Prefs.sum(Prefs.lastDays(this, 1, 1))
        todayBox.removeAllViews()
        tonightBox.removeAllViews()
        addTonight(tonightBox)

        todayBox.addTo(Ui.text(this, Ui.duration(t.ms), 42f, Ui.PRIMARY, Ui.SANS_BOLD))
        todayBox.addTo(Ui.text(this, "in your guarded apps today", 15f, Ui.INK_SOFT, Ui.SANS), 0)
        if (y.ms > 0L) {
            val diff = t.ms - y.ms
            val msg: String
            val tone: Int
            if (Math.abs(diff) < 30_000L) {
                msg = "About the same as yesterday"
                tone = Ui.INK_SOFT
            } else if (diff < 0L) {
                msg = "${Ui.duration(-diff)} less than yesterday"
                tone = Ui.INK
            } else {
                msg = "${Ui.duration(diff)} more than yesterday"
                tone = Ui.RED
            }
            todayBox.addTo(Ui.text(this, msg, 15f, tone, Ui.SANS), 2)
        }

        val streak = Prefs.streak(this)
        todayBox.addTo(
            tileRow(
                listOf(
                    Pair(t.checkIns.toString(), "check-ins"),
                    Pair(t.turnedBack.toString(), "turned back"),
                    Pair(streak[0].toString(), "day streak")
                )
            ),
            18
        )
        val answered = t.met + t.notMet
        if (answered > 0) {
            todayBox.addTo(
                Ui.text(this, "Got what you came for ${t.met} of $answered times today", 15f, Ui.INK_SOFT, Ui.SANS), 10
            )
        }

        val chart = BarChart(this)
        chart.set(t.hours.toList(), hourLabels(), Calendar.getInstance().get(Calendar.HOUR_OF_DAY), false)
        todayBox.addTo(chart, 18, match, dp(100))

        // Daily limit: how much of it each guarded app has used.
        val limit = Prefs.dailyLimitMin(this)
        if (limit > 0) {
            val limitMs = limit * 60_000L
            todayBox.addTo(Ui.label(this, "Daily limit"), 24)
            val on = Prefs.guarded(this)
            for ((pkg, label) in Prefs.APPS) {
                if (!on.contains(pkg)) continue
                val used = t.apps[pkg] ?: 0L
                val over = used >= limitMs
                val head = LinearLayout(this)
                head.orientation = LinearLayout.HORIZONTAL
                head.addView(Ui.text(this, label, 15f, Ui.INK, Ui.SANS), lp(0, wrap, 1f))
                head.addView(
                    Ui.text(
                        this, if (over) "Limit reached" else "${Ui.duration(used)} of $limit min", 15f,
                        if (over) Ui.RED else Ui.INK_SOFT, Ui.SANS
                    )
                )
                todayBox.addTo(head, 12)
                val bar = SplitBar(this)
                bar.set(
                    listOf(
                        Pair(minOf(used, limitMs), if (over) Ui.RED else Ui.PRIMARY),
                        Pair((limitMs - used).coerceAtLeast(0L), Ui.PAPER_SHADE)
                    )
                )
                todayBox.addTo(bar, 6, match, dp(6))
            }
        }
        todayBox.addTo(link("See all insights →", Ui.PRIMARY) { showTab(statsTab) }, 14)
        renderStats()
    }

    private fun refreshBlocked() {
        blockedBox.visibility = if (Prefs.nudgeBlocked(this)) View.VISIBLE else View.GONE
    }

    private fun refreshLastLeft() {
        val p = Prefs.lastLeft(this)
        lastLeftNote.text = if (p == null) "" else "Last window that looked like leaving Instagram: $p"
    }
}
