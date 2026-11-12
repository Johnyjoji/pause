package com.pause.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The look: a printed newspaper. Newsprint paper, one ink, one red, hairline and thick rules, square
 * corners, serif type with condensed small caps for labels. No gradients, no rounded cards.
 */
object Ui {
    val PAPER = Color.parseColor("#F3EEE2")
    val PAPER_SHADE = Color.parseColor("#E9E2D0")
    val INK = Color.parseColor("#151515")
    val INK_SOFT = Color.parseColor("#55524A")
    val HAIR = Color.parseColor("#B7AF9C")
    val RED = Color.parseColor("#B3261E")

    // The stop-scrolling screen is printed in reverse: paper on ink.
    val NIGHT = Color.parseColor("#141414")
    val NIGHT_SOFT = Color.parseColor("#B9B2A2")
    val NIGHT_HAIR = Color.parseColor("#4A463E")

    val SERIF: Typeface = Typeface.create("serif", Typeface.NORMAL)
    val SERIF_BOLD: Typeface = Typeface.create("serif", Typeface.BOLD)
    val SERIF_ITALIC: Typeface = Typeface.create("serif", Typeface.ITALIC)
    val SERIF_BOLD_ITALIC: Typeface = Typeface.create("serif", Typeface.BOLD_ITALIC)
    val LABEL: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun px(c: Context, v: Float): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun statusBarHeight(c: Context): Int {
        val id = c.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) c.resources.getDimensionPixelSize(id) else dp(c, 28)
    }

    /** A square box with an optional ink outline. */
    fun box(c: Context, fill: Int, stroke: Int = 0, strokeDp: Float = 0f): GradientDrawable {
        val g = GradientDrawable()
        g.setShape(GradientDrawable.RECTANGLE)
        g.setColor(fill)
        if (strokeDp > 0f) g.setStroke(px(c, strokeDp), stroke)
        return g
    }

    /** A thin circle outline (used for the breathing ring). */
    fun ring(c: Context, color: Int, widthDp: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setShape(GradientDrawable.OVAL)
        g.setColor(Color.TRANSPARENT)
        g.setStroke(px(c, widthDp), color)
        return g
    }

    fun text(c: Context, s: CharSequence, sp: Float, color: Int = INK, face: Typeface = SERIF): TextView {
        val tv = TextView(c)
        tv.text = s
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        tv.setTextColor(color)
        tv.typeface = face
        return tv
    }

    /** Small, condensed, letter-spaced capitals: section flags, bylines, buttons. */
    fun label(c: Context, s: String, color: Int = INK_SOFT, sp: Float = 11f): TextView {
        val t = text(c, s.uppercase(), sp, color, LABEL)
        t.letterSpacing = 0.12f
        return t
    }

    /**
     * A square, ruled button. Filled = [ink] block with [paper] text; otherwise an outline.
     * Pass ink = PAPER and paper = INK for the reversed (dark screen) version.
     */
    fun button(
        c: Context,
        label: String,
        filled: Boolean,
        ink: Int = INK,
        paper: Int = PAPER,
        onClick: () -> Unit
    ): TextView {
        val b = text(c, label.uppercase(), 14f, if (filled) paper else ink, LABEL)
        b.letterSpacing = 0.1f
        b.gravity = Gravity.CENTER
        b.background = box(c, if (filled) ink else Color.TRANSPARENT, ink, 2f)
        b.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
        b.isClickable = true
        b.setOnClickListener { onClick() }
        b.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.alpha = 0.6f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            false
        }
        return b
    }

    /** A small ON / OFF stamp. Tap to flip. */
    fun toggle(c: Context, on: Boolean, onChange: (Boolean) -> Unit): TextView {
        val t = TextView(c)
        var state = on

        fun paint() {
            t.text = if (state) "ON" else "OFF"
            t.setTextColor(if (state) PAPER else INK)
            t.background = box(c, if (state) INK else Color.TRANSPARENT, INK, 1.5f)
        }

        t.typeface = LABEL
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        t.letterSpacing = 0.1f
        t.gravity = Gravity.CENTER
        t.minWidth = dp(c, 52)
        t.setPadding(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7))
        paint()
        t.setOnClickListener {
            state = !state
            paint()
            onChange(state)
        }
        return t
    }

    fun spentLabel(ms: Long): String {
        val m = ms / 60000
        return if (m < 1) "under a minute" else "$m min"
    }
}

/** Adds [v] to a LinearLayout with a top margin (in dp). Sizes are in pixels. */
fun LinearLayout.addTo(
    v: View,
    topDp: Int = 0,
    w: Int = LinearLayout.LayoutParams.MATCH_PARENT,
    h: Int = LinearLayout.LayoutParams.WRAP_CONTENT,
    weight: Float = 0f
): LinearLayout {
    val p = LinearLayout.LayoutParams(w, h, weight)
    p.topMargin = Ui.dp(context, topDp)
    addView(v, p)
    return this
}

/** A horizontal rule across the column. */
fun LinearLayout.rule(thickDp: Float = 1f, topDp: Int = 0, color: Int = Ui.INK): LinearLayout {
    val v = View(context)
    v.setBackgroundColor(color)
    val p = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        Ui.px(context, thickDp).coerceAtLeast(1)
    )
    p.topMargin = Ui.dp(context, topDp)
    addView(v, p)
    return this
}

/** The classic thick-over-thin newspaper rule. */
fun LinearLayout.doubleRule(topDp: Int = 0, color: Int = Ui.INK): LinearLayout {
    rule(3f, topDp, color)
    rule(1f, 2, color)
    return this
}
