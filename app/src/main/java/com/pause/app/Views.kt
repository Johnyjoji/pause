package com.pause.app

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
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

/** Full-screen "what are you here for?" screen shown the moment a guarded app opens. */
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
        background = Ui.bg()
        val d = { v: Int -> Ui.dp(context, v) }

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(28), d(92), d(28), d(24))

        col.addTo(
            Ui.text(context, "BEFORE YOU OPEN ${appLabel.uppercase()}", 12f, Ui.ACCENT, Ui.MEDIUM)
                .apply { letterSpacing = 0.16f }
        )
        col.addTo(Ui.text(context, "What are you here for?", 32f, Ui.TEXT, Ui.SERIF), 10)
        col.addTo(Ui.text(context, "Name one thing. Do it. Then leave.", 15f, Ui.MUTED), 8)

        input.hint = "e.g. find a movie to watch"
        input.setHintTextColor(Color.parseColor("#80A99BC9"))
        input.setTextColor(Ui.TEXT)
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        input.background = Ui.rounded(context, Color.parseColor("#2AFFFFFF"), 18f, Color.parseColor("#44FFB48A"), 1)
        input.setPadding(d(18), d(16), d(18), d(16))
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
        col.addTo(input, 22)

        if (chips.isNotEmpty()) {
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            for (t in chips) {
                val chip = Ui.text(context, t, 13.5f, Ui.TEXT)
                chip.background = Ui.rounded(context, Color.TRANSPARENT, 18f, Color.parseColor("#55FFFFFF"), 1)
                chip.setPadding(d(14), d(8), d(14), d(8))
                chip.setOnClickListener {
                    input.setText(t)
                    input.setSelection(t.length)
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.rightMargin = d(8)
                row.addView(chip, lp)
            }
            val hs = HorizontalScrollView(context)
            hs.isHorizontalScrollBarEnabled = false
            hs.overScrollMode = View.OVER_SCROLL_NEVER
            hs.addView(row)
            col.addTo(hs, 14)
        }

        col.addTo(Ui.button(context, "Start — I'll be quick", true) { submit() }, 22)

        // flexible spacer pushes the quote + escape hatch to the bottom on tall screens
        col.addTo(View(context), 0, LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)

        val q = Ui.text(context, "“$quote”", 16f, Ui.TEXT, Ui.SERIF_ITALIC)
        q.gravity = Gravity.CENTER
        q.setLineSpacing(0f, 1.15f)
        q.alpha = 0.85f
        col.addTo(q, 28)

        val never = Ui.text(context, "Never mind, take me back", 14f, Ui.MUTED)
        never.gravity = Gravity.CENTER
        never.paintFlags = never.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        never.setPadding(d(16), d(16), d(16), d(8))
        never.setOnClickListener { onBack() }
        col.addTo(never, 10)

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        addView(
            scroll,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
    }

    private fun submit() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) {
            ObjectAnimator.ofFloat(input, View.TRANSLATION_X, 0f, 14f, -14f, 10f, -10f, 0f)
                .setDuration(350)
                .start()
            input.setHintTextColor(Ui.ACCENT2)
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

/** Small floating capsule at the top of the guarded app: your task, a timer, and a Done button. */
class PillView(
    context: Context,
    maxLabelPx: Int,
    private val onDone: () -> Unit
) : LinearLayout(context) {

    private val label = Ui.text(context, "", 13f, Ui.TEXT, Ui.MEDIUM)
    private val time = Ui.text(context, "0:00", 13f, Ui.ACCENT, Ui.MEDIUM)

    init {
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.maxWidth = maxLabelPx

        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.rounded(context, Color.parseColor("#EB140B2B"), 22f, Color.parseColor("#66FFB48A"), 1)
        setPadding(Ui.dp(context, 14), Ui.dp(context, 6), Ui.dp(context, 6), Ui.dp(context, 6))

        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        addView(label, LinearLayout.LayoutParams(wrap, wrap))

        val timeLp = LinearLayout.LayoutParams(wrap, wrap)
        timeLp.leftMargin = Ui.dp(context, 10)
        timeLp.rightMargin = Ui.dp(context, 10)
        addView(time, timeLp)

        val done = Ui.text(context, "Done", 12.5f, Ui.ON_ACCENT, Ui.MEDIUM)
        done.gravity = Gravity.CENTER
        done.background = Ui.accentFill(context, 16f)
        done.setPadding(Ui.dp(context, 12), Ui.dp(context, 6), Ui.dp(context, 12), Ui.dp(context, 6))
        done.setOnClickListener { onDone() }
        addView(done, LinearLayout.LayoutParams(wrap, wrap))
    }

    fun setInfo(task: String, ms: Long) {
        label.text = "🎯 $task"
        val s = ms / 1000
        time.text = "%d:%02d".format(s / 60, s % 60)
    }
}

/** Full-screen "time to stop" screen: your task, a breathing orb, one of your quotes, and the exit. */
class NudgeView(
    context: Context,
    task: String,
    quote: String,
    spentMs: Long,
    private val holdSeconds: Int,
    private val onClose: () -> Unit,
    private val onKeep: () -> Unit
) : FrameLayout(context) {

    private val orb = View(context)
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
        background = Ui.nudgeBg()
        val d = { v: Int -> Ui.dp(context, v) }

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(d(28), d(64), d(28), d(28))

        val eyebrow = Ui.text(
            context, "TIME CHECK · ${Ui.spentLabel(spentMs).uppercase()} IN", 12f, Ui.ACCENT, Ui.MEDIUM
        )
        eyebrow.letterSpacing = 0.16f
        eyebrow.gravity = Gravity.CENTER
        col.addTo(eyebrow)

        col.addTo(View(context), 0, LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)

        val lead = Ui.text(context, "you came here to", 15f, Ui.MUTED)
        lead.gravity = Gravity.CENTER
        col.addTo(lead)

        val taskView = Ui.text(context, task, 30f, Ui.TEXT, Ui.SERIF)
        taskView.gravity = Gravity.CENTER
        taskView.maxLines = 4
        taskView.ellipsize = TextUtils.TruncateAt.END
        taskView.setLineSpacing(0f, 1.1f)
        col.addTo(taskView, 10)

        val glow = GradientDrawable()
        glow.setShape(GradientDrawable.OVAL)
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT)
        glow.setGradientRadius(Ui.dpf(context, 80f))
        glow.setColors(
            intArrayOf(Color.parseColor("#FFD9B8"), Color.parseColor("#55FF8FA3"), Color.TRANSPARENT)
        )
        orb.background = glow

        val orbBox = FrameLayout(context)
        orbBox.addView(orb, FrameLayout.LayoutParams(d(160), d(160), Gravity.CENTER))
        val breatheLabel = Ui.text(context, "breathe", 13f, Ui.ON_ACCENT, Ui.MEDIUM)
        orbBox.addView(
            breatheLabel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
        )
        col.addTo(orbBox, 26, d(160), d(160))

        val quoteView = Ui.text(context, "“$quote”", 20f, Ui.TEXT, Ui.SERIF_ITALIC)
        quoteView.gravity = Gravity.CENTER
        quoteView.setLineSpacing(0f, 1.2f)
        col.addTo(quoteView, 26)

        col.addTo(View(context), 0, LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)

        col.addTo(Ui.button(context, "Close it — I'm done", true) { onClose() })
        keepBtn = Ui.button(context, "Keep scrolling", false) { if (holdLeft <= 0) onKeep() }
        col.addTo(keepBtn, 12)
        updateKeep()

        addView(
            col,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
    }

    private fun updateKeep() {
        if (holdLeft > 0) {
            keepBtn.text = "Keep scrolling ($holdLeft)"
            keepBtn.setTextColor(Color.parseColor("#66F6EEFF"))
        } else {
            keepBtn.text = "Keep scrolling"
            keepBtn.setTextColor(Ui.TEXT)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        alpha = 0f
        animate().alpha(1f).setDuration(280).start()

        val anim = ObjectAnimator.ofPropertyValuesHolder(
            orb,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.82f, 1.08f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.82f, 1.08f)
        )
        anim.duration = 4000
        anim.repeatCount = ObjectAnimator.INFINITE
        anim.repeatMode = ObjectAnimator.REVERSE
        anim.interpolator = AccelerateDecelerateInterpolator()
        anim.start()
        breathe = anim

        if (holdSeconds > 0) postDelayed(tick, 1000)
    }

    override fun onDetachedFromWindow() {
        breathe?.cancel()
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
