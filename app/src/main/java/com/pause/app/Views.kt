package com.pause.app

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT

/** A pull-quote: a vertical rule down the left, italic serif text beside it. */
private fun pullQuote(c: Context, quote: String, sp: Float, textColor: Int, ruleColor: Int): LinearLayout {
    val row = LinearLayout(c)
    row.orientation = LinearLayout.HORIZONTAL
    val bar = View(c)
    bar.setBackgroundColor(ruleColor)
    row.addView(bar, LinearLayout.LayoutParams(Ui.dp(c, 3), MATCH))
    val q = Ui.text(c, "“$quote”", sp, textColor, Ui.SERIF_ITALIC)
    q.setLineSpacing(0f, 1.12f)
    q.setPadding(Ui.dp(c, 12), 0, 0, 0)
    row.addView(q, LinearLayout.LayoutParams(0, WRAP, 1f))
    return row
}

/**
 * Full-screen "what are you here for?" front page, shown the moment a guarded app opens.
 * Everything that matters (headline, your quote, the box, Start) sits in the top half so the
 * on-screen keyboard never covers it, and "Never mind" lives in the top bar for the same reason.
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
        col.setPadding(d(22), Ui.statusBarHeight(context) + d(10), d(22), d(24))

        // top bar: paper name on the left, the way out on the right
        val bar = LinearLayout(context)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.addView(Ui.text(context, "The Pause", 18f, Ui.INK, Ui.SERIF_BOLD_ITALIC), LinearLayout.LayoutParams(0, WRAP, 1f))
        val never = Ui.label(context, "Never mind  ✕", Ui.RED, 11.5f)
        never.setPadding(d(12), d(10), 0, d(10))
        never.setOnClickListener { onBack() }
        bar.addView(never)
        col.addTo(bar)
        col.doubleRule(4)

        col.addTo(Ui.label(context, "Before you open $appLabel", Ui.RED, 11.5f), 16)
        val head = Ui.text(context, "What are you here for?", 34f, Ui.INK, Ui.SERIF_BOLD)
        head.setLineSpacing(0f, 0.95f)
        col.addTo(head, 4)

        // your quote, above the box
        col.addTo(pullQuote(context, quote, 17f, Ui.INK, Ui.INK), 14)

        input.hint = "e.g. find a movie to watch"
        input.setHintTextColor(Color.parseColor("#8C8576"))
        input.setTextColor(Ui.INK)
        input.typeface = Ui.SERIF
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        input.background = Ui.box(context, Ui.PAPER_SHADE, Ui.INK, 2f)
        input.setPadding(d(14), d(14), d(14), d(14))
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
        col.addTo(input, 16)

        if (chips.isNotEmpty()) {
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            for (t in chips) {
                val chip = Ui.text(context, t, 14f, Ui.INK, Ui.SERIF_ITALIC)
                chip.background = Ui.box(context, Color.TRANSPARENT, Ui.INK, 1f)
                chip.setPadding(d(12), d(8), d(12), d(8))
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
            col.addTo(hs, 12)
        }

        col.addTo(Ui.button(context, "Start — I'll be quick", true) { submit() }, 16)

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

/** Small ruled strip at the top of the guarded app: your task, a timer, and a Done stamp. */
class PillView(
    context: Context,
    maxLabelPx: Int,
    private val onDone: () -> Unit
) : LinearLayout(context) {

    private val label = Ui.text(context, "", 13.5f, Ui.INK, Ui.SERIF_ITALIC)
    private val time = Ui.label(context, "0:00", Ui.INK, 13f)

    init {
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.maxWidth = maxLabelPx

        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.box(context, Ui.PAPER, Ui.INK, 1.5f)
        setPadding(Ui.dp(context, 12), 0, 0, 0)

        val v8 = Ui.dp(context, 8)
        label.setPadding(0, v8, 0, v8)
        addView(label, LinearLayout.LayoutParams(WRAP, WRAP))

        val rule = View(context)
        rule.setBackgroundColor(Ui.HAIR)
        val ruleLp = LinearLayout.LayoutParams(Ui.px(context, 1f), Ui.dp(context, 16))
        ruleLp.leftMargin = Ui.dp(context, 10)
        ruleLp.rightMargin = Ui.dp(context, 10)
        addView(rule, ruleLp)

        time.setPadding(0, v8, 0, v8)
        addView(time, LinearLayout.LayoutParams(WRAP, WRAP))

        val done = Ui.label(context, "Done", Ui.PAPER, 12f)
        done.gravity = Gravity.CENTER
        done.setBackgroundColor(Ui.INK)
        done.setPadding(Ui.dp(context, 14), 0, Ui.dp(context, 14), 0)
        done.setOnClickListener { onDone() }
        val doneLp = LinearLayout.LayoutParams(WRAP, MATCH)
        doneLp.leftMargin = Ui.dp(context, 12)
        addView(done, doneLp)
    }

    fun setInfo(task: String, ms: Long) {
        label.text = task
        val s = ms / 1000
        time.text = "%d:%02d".format(s / 60, s % 60)
    }
}

/** Full-screen "stop press" page, printed in reverse: your task as the headline, your quote, the exit. */
class NudgeView(
    context: Context,
    task: String,
    quote: String,
    spentMs: Long,
    private val holdSeconds: Int,
    private val onClose: () -> Unit,
    private val onKeep: () -> Unit
) : FrameLayout(context) {

    private val ring = View(context)
    private var breathe: ObjectAnimator? = null
    private var holdLeft = holdSeconds
    private val keepBtn: TextView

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
        col.setPadding(d(24), Ui.statusBarHeight(context) + d(10), d(24), d(40))

        val bar = LinearLayout(context)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.addView(Ui.text(context, "The Pause", 18f, Ui.PAPER, Ui.SERIF_BOLD_ITALIC), LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(Ui.label(context, "Extra edition", Ui.NIGHT_SOFT, 11f))
        col.addTo(bar)
        col.doubleRule(8, Ui.PAPER)

        val banner = Ui.label(context, "Stop press · ${Ui.spentLabel(spentMs)} in", Color.WHITE, 12.5f)
        banner.gravity = Gravity.CENTER
        banner.setBackgroundColor(Ui.RED)
        banner.setPadding(d(8), d(9), d(8), d(9))
        col.addTo(banner, 14)

        col.addTo(View(context), 0, MATCH, 0, 1f)

        col.addTo(Ui.text(context, "You came here to…", 17f, Ui.NIGHT_SOFT, Ui.SERIF_ITALIC))
        val headline = Ui.text(context, task, 36f, Ui.PAPER, Ui.SERIF_BOLD)
        headline.maxLines = 4
        headline.ellipsize = TextUtils.TruncateAt.END
        headline.setLineSpacing(0f, 0.95f)
        col.addTo(headline, 6)
        col.rule(1f, 18, Ui.NIGHT_HAIR)

        val ringBox = FrameLayout(context)
        ring.background = Ui.ring(context, Ui.PAPER, 2f)
        ringBox.addView(ring, FrameLayout.LayoutParams(MATCH, MATCH))
        val breatheLabel = Ui.label(context, "Breathe", Ui.PAPER, 12f)
        ringBox.addView(breatheLabel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        val ringLp = LinearLayout.LayoutParams(d(104), d(104))
        ringLp.topMargin = d(22)
        ringLp.gravity = Gravity.CENTER_HORIZONTAL
        col.addView(ringBox, ringLp)

        col.addTo(pullQuote(context, quote, 21f, Ui.PAPER, Ui.RED), 24)

        col.addTo(View(context), 0, MATCH, 0, 1f)

        col.addTo(Ui.button(context, "Close it — I'm done", true, ink = Ui.PAPER, paper = Ui.NIGHT) { onClose() }, 20)
        keepBtn = Ui.button(context, "Keep scrolling", false, ink = Ui.PAPER, paper = Ui.NIGHT) {
            if (holdLeft <= 0) onKeep()
        }
        col.addTo(keepBtn, 12)
        updateKeep()

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun updateKeep() {
        if (holdLeft > 0) {
            keepBtn.text = "KEEP SCROLLING ($holdLeft)"
            keepBtn.setTextColor(Color.parseColor("#66F3EEE2"))
        } else {
            keepBtn.text = "KEEP SCROLLING"
            keepBtn.setTextColor(Ui.PAPER)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        alpha = 0f
        animate().alpha(1f).setDuration(280).start()

        val anim = ObjectAnimator.ofFloat(ring, View.SCALE_X, 0.8f, 1.0f)
        val animY = ObjectAnimator.ofFloat(ring, View.SCALE_Y, 0.8f, 1.0f)
        for (a in listOf(anim, animY)) {
            a.duration = 4000
            a.repeatCount = ObjectAnimator.INFINITE
            a.repeatMode = ObjectAnimator.REVERSE
            a.interpolator = AccelerateDecelerateInterpolator()
        }
        anim.start()
        animY.start()
        breathe = anim
        breatheY = animY

        if (holdSeconds > 0) postDelayed(tick, 1000)
    }

    private var breatheY: ObjectAnimator? = null

    override fun onDetachedFromWindow() {
        breathe?.cancel()
        breatheY?.cancel()
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onClose()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
