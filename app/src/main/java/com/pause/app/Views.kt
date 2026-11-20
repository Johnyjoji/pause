package com.pause.app

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT

/** Your quote: just italic type, nothing around it. */
private fun quoteText(c: Context, quote: String, sp: Float, color: Int): TextView {
    val q = Ui.text(c, "“$quote”", sp, color, Ui.QUOTE)
    q.setLineSpacing(0f, 1.12f)
    return q
}

/**
 * Full-screen "what are you here for?" page, shown the moment a guarded app opens.
 * Everything that matters (headline, your quote, the box, Start) sits in the top half so the
 * on-screen keyboard never covers it, and "Never mind" lives in the top row for the same reason.
 */
class GateView(
    context: Context,
    appLabel: String,
    quote: String,
    chips: List<String>,
    private val onStart: (String) -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val input = EditText(context)

    init {
        setBackgroundColor(Ui.PAPER)
        val d = { v: Int -> Ui.dp(context, v) }

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(24), Ui.statusBarHeight(context) + d(8), d(24), d(24))

        // The way out, top right. It sits straight in the column and is pushed right with gravity.
        // (Do not use an empty spacer View here: a bare View with wrap_content height grows to fill all
        // the height it is offered, and inside this ScrollView that pushed everything below it off screen.)
        val never = Ui.text(context, "Never mind", 15f, Ui.INK_SOFT, Ui.SANS)
        never.setPadding(d(12), d(10), 0, d(10))
        never.setOnClickListener { onBack() }
        val neverLp = LinearLayout.LayoutParams(WRAP, WRAP)
        neverLp.gravity = Gravity.END
        col.addView(never, neverLp)

        col.addTo(Ui.text(context, "Opening $appLabel", 15f, Ui.INK_SOFT, Ui.SANS), 16)
        val head = Ui.text(context, "What are you here for?", 32f, Ui.INK, Ui.SANS_BOLD)
        head.setLineSpacing(0f, 0.95f)
        col.addTo(head, 6)

        // your quote, above the box
        col.addTo(quoteText(context, quote, 16f, Ui.INK_SOFT), 14)

        input.hint = "e.g. find a movie to watch"
        input.setHintTextColor(Ui.HINT)
        input.setTextColor(Ui.INK)
        input.typeface = Ui.SANS
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        input.background = Ui.box(context, Ui.SURFACE, Ui.HAIR, 1.2f, 16)
        input.setPadding(d(16), d(16), d(16), d(16))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.imeOptions = EditorInfo.IME_ACTION_DONE
        input.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        col.addTo(input, 18)

        if (chips.isNotEmpty()) {
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            for (t in chips) {
                val chip = Ui.text(context, t, 14f, Ui.INK_SOFT, Ui.SANS)
                chip.background = Ui.box(context, Ui.PRIMARY_SOFT, 0, 0f, 18)
                chip.setPadding(d(14), d(10), d(14), d(10))
                chip.setOnClickListener {
                    input.setText(t)
                    input.setSelection(t.length)
                }
                val lp = LinearLayout.LayoutParams(WRAP, WRAP)
                lp.rightMargin = d(8)
                row.addView(chip, lp)
            }
            val hs = HorizontalScrollView(context)
            hs.isHorizontalScrollBarEnabled = false
            hs.overScrollMode = View.OVER_SCROLL_NEVER
            hs.addView(row)
            col.addTo(hs, 16)
        }

        col.addTo(Ui.button(context, "Start", true) { submit() }, 20)

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun submit() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) {
            ObjectAnimator.ofFloat(input, View.TRANSLATION_X, 0f, 14f, -14f, 10f, -10f, 0f)
                .setDuration(350)
                .start()
            input.setHintTextColor(Ui.RED)
            return
        }
        onStart(t)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        input.requestFocus()
        postDelayed({
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 350)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/**
 * The small timer floating over the guarded app: your task, the time, and Done.
 * Drag it anywhere (so it never covers Instagram's search bar). A tap on Done still works; the
 * drag callbacks tell the service to move the window and remember where you left it.
 */
class PillView(
    context: Context,
    maxLabelPx: Int,
    private val onDone: () -> Unit,
    private val onDragStart: () -> Unit,
    private val onDragBy: (Int, Int) -> Unit,
    private val onDragEnd: () -> Unit
) : LinearLayout(context) {

    private val label = Ui.text(context, "", 13f, Ui.PAPER, Ui.SANS)
    private val time = Ui.text(context, "0:00", 13f, Ui.PAPER, Ui.SANS_BOLD)

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    init {
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.maxWidth = maxLabelPx

        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.round(context, Color.parseColor("#F018231E"), 16)
        val d = { v: Int -> Ui.dp(context, v) }
        setPadding(d(14), d(6), d(2), d(6))

        addView(label, LinearLayout.LayoutParams(WRAP, WRAP))

        val timeLp = LinearLayout.LayoutParams(WRAP, WRAP)
        timeLp.leftMargin = d(10)
        addView(time, timeLp)

        val done = Ui.text(context, "Done", 13f, Ui.NIGHT_SOFT, Ui.SANS_BOLD)
        done.setPadding(d(12), d(6), d(12), d(6))
        done.setOnClickListener { onDone() }
        addView(done, LinearLayout.LayoutParams(WRAP, WRAP))
    }

    fun setInfo(task: String, ms: Long) {
        label.text = task
        val s = ms / 1000
        time.text = "%d:%02d".format(s / 60, s % 60)
    }

    // A finger that moves past the touch slop becomes a drag, even if it started on Done.
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop)) {
                    dragging = true
                    onDragStart()
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop)) {
                    dragging = true
                    onDragStart()
                }
                if (dragging) onDragBy((e.rawX - downX).toInt(), (e.rawY - downY).toInt())
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    onDragEnd()
                }
            }
        }
        return true
    }
}

/** How big the quote is set: short lines get poster-sized type, long ones step down so they still fit. */
private fun quoteSize(q: String): Float = when {
    q.length <= 30 -> 44f
    q.length <= 55 -> 38f
    q.length <= 85 -> 32f
    q.length <= 130 -> 27f
    else -> 23f
}

/**
 * Full-screen stop page, printed in reverse. Your quote is the whole point of it: it is set huge in the
 * middle of the page with a red quotation mark and a soft glow, and it appears first. Your task, the
 * quiet word "breathe" and the buttons are smaller and fade in a moment later.
 */
class NudgeView(
    context: Context,
    task: String,
    quote: String,
    spentMs: Long,
    private val holdSeconds: Int,
    topPadPx: Int,
    private val onClose: (Int) -> Unit, // your answer to "did you do what you came for?" (Prefs.INTENT_*), or 0
    private val onKeep: () -> Unit,
    topLine: String? = null, // replaces "N min in" (used when the daily limit is what stopped you)
    private val askIntent: Boolean = false, // "I'm done" first asks whether you did what you came for
    facts: List<String> = emptyList(), // a few lines about today, already chosen for this moment
    week: List<String> = emptyList(), // the same for the last 7 days
    song: String? = null // what is playing, for the Music tab (null: music is off)
) : FrameLayout(context) {

    private var holdLeft = holdSeconds
    private val keepBtn: TextView

    private val hero = LinearLayout(context) // the quote and its mark
    private val rest = ArrayList<View>() // everything else, which fades in after the quote
    private val actions = LinearLayout(context) // "I'm done" and "Keep scrolling", later the question

    private val tick: Runnable = object : Runnable {
        override fun run() {
            holdLeft--
            updateKeep()
            if (holdLeft > 0) postDelayed(this, 1000)
        }
    }

    init {
        setBackgroundColor(Ui.NIGHT)
        val d = { v: Int -> Ui.dp(context, v) }

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(28), topPadPx, d(28), d(36))

        // one quiet line at the top
        val top = Ui.text(context, topLine ?: "${Ui.spentLabel(spentMs)} in", 15f, Ui.NIGHT_SOFT, Ui.SANS)
        col.addTo(top, 6)
        rest.add(top)

        col.addTo(View(context), 0, MATCH, 0, 1f)

        // the quote: a red opening mark, then big bold type with a faint glow
        hero.orientation = LinearLayout.VERTICAL
        val mark = Ui.text(context, "“", 64f, Ui.ACCENT_LIGHT, Ui.QUOTE_BOLD)
        mark.includeFontPadding = false
        hero.addView(mark, LinearLayout.LayoutParams(WRAP, WRAP))
        val q = Ui.text(context, quote, quoteSize(quote), Ui.PAPER, Ui.QUOTE_BOLD)
        q.setLineSpacing(0f, 1.05f)
        q.setShadowLayer(d(12).toFloat(), 0f, 0f, Color.parseColor("#55F3EEE2"))
        val qLp = LinearLayout.LayoutParams(MATCH, WRAP)
        qLp.topMargin = -d(12)
        hero.addView(q, qLp)
        col.addTo(hero)
        hero.alpha = 0f
        hero.translationY = d(24).toFloat()

        col.addTo(View(context), 0, MATCH, 0, 1.3f)

        // your task, small (left out when there is none: the stop screen that comes before the question)
        if (task.isNotBlank()) {
            val youCame = Ui.text(context, "You came here to…", 15f, Ui.NIGHT_SOFT, Ui.SANS)
            col.addTo(youCame)
            rest.add(youCame)
            val taskView = Ui.text(context, task, 22f, Ui.PAPER, Ui.SANS_BOLD)
            taskView.maxLines = 3
            taskView.ellipsize = TextUtils.TruncateAt.END
            col.addTo(taskView, 4)
            rest.add(taskView)
        }

        // today in a few small lines, under a hairline (only the ones that matter right now)
        // Small tabs: Today, Week and Music. A tab with nothing to show is left out.
        val tabNames = ArrayList<String>()
        if (facts.isNotEmpty()) tabNames.add("Today")
        if (week.isNotEmpty()) tabNames.add("Week")
        if (song != null) tabNames.add("Music")
        if (tabNames.isNotEmpty()) {
            val box = LinearLayout(context)
            box.orientation = LinearLayout.VERTICAL
            box.background = Ui.box(context, Ui.NIGHT_SURFACE, 0, 0f, 20)
            box.setPadding(d(16), d(6), d(16), d(16))
            val tabRow = LinearLayout(context)
            tabRow.orientation = LinearLayout.HORIZONTAL
            val panel = LinearLayout(context)
            panel.orientation = LinearLayout.VERTICAL
            val labels = ArrayList<TextView>()

            fun show(name: String) {
                labels.forEachIndexed { i, t ->
                    val on = tabNames[i] == name
                    t.setTextColor(if (on) Ui.NIGHT else Ui.NIGHT_SOFT)
                    t.background = if (on) Ui.round(context, Ui.PAPER, 14) else null
                }
                panel.removeAllViews()
                when (name) {
                    "Today", "Week" -> {
                        val lines = if (name == "Today") facts else week
                        lines.forEachIndexed { i, f ->
                            panel.addTo(Ui.text(context, f, 15f, Ui.NIGHT_SOFT, Ui.SANS), if (i == 0) 0 else 4)
                        }
                    }
                    else -> {
                        val title = Ui.text(context, song ?: "", 17f, Ui.PAPER, Ui.SANS_BOLD)
                        title.maxLines = 2
                        title.ellipsize = TextUtils.TruncateAt.END
                        panel.addTo(Ui.text(context, "Playing", 13f, Ui.NIGHT_SOFT, Ui.SANS), 0)
                        panel.addTo(title, 2)
                        val toggle = Ui.text(
                            context, if (MusicPlayer.paused) "Play" else "Pause", 15f, Ui.PAPER, Ui.SANS_BOLD
                        )
                        toggle.background = Ui.box(context, Color.TRANSPARENT, Ui.NIGHT_SOFT, 1f, 14)
                        toggle.setPadding(d(22), d(11), d(22), d(11))
                        toggle.setOnClickListener {
                            val nowPaused = MusicPlayer.togglePause()
                            toggle.text = if (nowPaused) "Play" else "Pause"
                        }
                        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
                        lp.topMargin = d(10)
                        panel.addView(toggle, lp)
                    }
                }
            }

            for (name in tabNames) {
                val t = Ui.text(context, name, 14f, Ui.NIGHT_SOFT, Ui.SANS_BOLD)
                t.setPadding(d(14), d(8), d(14), d(8))
                t.setOnClickListener { show(name) }
                tabRow.addView(t, LinearLayout.LayoutParams(WRAP, WRAP).also { it.topMargin = d(6); it.rightMargin = d(6) })
                labels.add(t)
            }
            box.addView(tabRow)
            box.addView(panel)
            show(tabNames[0])
            col.addTo(box, 18)
            rest.add(box)
        }

        // just the word, quiet and centred; it should not compete with the quote
        val breatheWord = Ui.text(context, "breathe", 17f, Ui.NIGHT_SOFT, Ui.SANS)
        breatheWord.gravity = Gravity.CENTER_HORIZONTAL
        breatheWord.letterSpacing = 0.1f
        col.addTo(breatheWord, 26)
        rest.add(breatheWord)

        // Without a task (the stop screen that comes before the question) there is nothing to ask about.
        val ask = askIntent && task.isNotBlank()
        actions.orientation = LinearLayout.VERTICAL
        val doneBtn = Ui.button(context, "I'm done", true, ink = Ui.PAPER, paper = Ui.NIGHT) {
            if (ask) showQuestion() else onClose(Prefs.INTENT_NONE)
        }
        actions.addTo(doneBtn, 0)
        keepBtn = Ui.button(context, "Keep scrolling", false, ink = Ui.PAPER, paper = Ui.NIGHT) {
            if (holdLeft <= 0) onKeep()
        }
        actions.addTo(keepBtn, 10)
        col.addTo(actions, 22)
        rest.add(actions)
        updateKeep()

        for (v in rest) v.alpha = 0f

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** "I'm done" was tapped: swap the two buttons for one question. Either answer closes the app; Skip does too. */
    private fun showQuestion() {
        actions.removeAllViews()
        val q = Ui.text(context, "Did you do what you came for?", 19f, Ui.PAPER, Ui.SANS_BOLD)
        q.gravity = Gravity.CENTER_HORIZONTAL
        actions.addTo(q, 0)
        actions.addTo(
            Ui.button(context, "Yes", true, ink = Ui.PAPER, paper = Ui.NIGHT) { onClose(Prefs.INTENT_MET) }, 14
        )
        actions.addTo(
            Ui.button(context, "Not quite", false, ink = Ui.PAPER, paper = Ui.NIGHT) { onClose(Prefs.INTENT_NOT) }, 10
        )
        val skip = Ui.text(context, "Skip", 15f, Ui.NIGHT_SOFT, Ui.SANS)
        skip.gravity = Gravity.CENTER_HORIZONTAL
        skip.setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 4))
        skip.setOnClickListener { onClose(Prefs.INTENT_NONE) }
        actions.addTo(skip, 4)
    }

    private fun updateKeep() {
        if (holdLeft > 0) {
            keepBtn.text = "Keep scrolling ($holdLeft)"
            keepBtn.setTextColor(Color.parseColor("#66F3EEE2"))
        } else {
            keepBtn.text = "Keep scrolling"
            keepBtn.setTextColor(Ui.PAPER)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        // the quote rises into place first ...
        hero.animate().alpha(1f).translationY(0f)
            .setStartDelay(150).setDuration(650)
            .setInterpolator(DecelerateInterpolator())
            .start()
        // ... and only then does everything else appear
        for (v in rest) v.animate().alpha(1f).setStartDelay(900).setDuration(600).start()

        if (holdSeconds > 0) postDelayed(tick, 1000)
    }

    override fun onDetachedFromWindow() {
        hero.animate().cancel()
        for (v in rest) v.animate().cancel()
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onClose(Prefs.INTENT_NONE) // Back: close it, no question
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/**
 * Shown over the app when you tap Done on the timer: your task and one question. Yes or Not quite is one tap,
 * and either one sends you home. Skip (or Back) goes home without answering.
 */
class AskView(
    context: Context,
    task: String,
    private val onAnswer: (Int) -> Unit // Prefs.INTENT_MET, INTENT_NOT or INTENT_NONE
) : FrameLayout(context) {

    init {
        setBackgroundColor(Color.parseColor("#B318231E"))
        val d = { v: Int -> Ui.dp(context, v) }

        val card = LinearLayout(context)
        card.orientation = LinearLayout.VERTICAL
        card.background = Ui.card(context, Ui.SURFACE, Ui.HAIR, 22)
        card.setPadding(d(22), d(20), d(22), d(10))

        card.addView(Ui.label(context, "You came here to"), LinearLayout.LayoutParams(WRAP, WRAP))
        val t = Ui.text(context, task, 22f, Ui.INK, Ui.SANS_BOLD)
        t.maxLines = 3
        t.ellipsize = TextUtils.TruncateAt.END
        card.addTo(t, 4)
        card.addTo(Ui.text(context, "Did you do it?", 17f, Ui.INK_SOFT, Ui.SANS), 12)

        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        val yes = Ui.button(context, "Yes", true) { onAnswer(Prefs.INTENT_MET) }
        val no = Ui.button(context, "Not quite", false) { onAnswer(Prefs.INTENT_NOT) }
        val yesLp = LinearLayout.LayoutParams(0, WRAP, 1f)
        yesLp.rightMargin = d(5)
        val noLp = LinearLayout.LayoutParams(0, WRAP, 1f)
        noLp.leftMargin = d(5)
        row.addView(yes, yesLp)
        row.addView(no, noLp)
        card.addTo(row, 16)

        val skip = Ui.text(context, "Skip", 15f, Ui.INK_SOFT, Ui.SANS)
        skip.gravity = Gravity.CENTER_HORIZONTAL
        skip.setPadding(0, d(12), 0, d(6))
        skip.setOnClickListener { onAnswer(Prefs.INTENT_NONE) }
        card.addTo(skip, 4)

        val lp = FrameLayout.LayoutParams(MATCH, WRAP)
        lp.gravity = Gravity.CENTER
        lp.leftMargin = d(24)
        lp.rightMargin = d(24)
        addView(card, lp)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onAnswer(Prefs.INTENT_NONE)
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
