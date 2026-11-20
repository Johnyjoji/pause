package com.pause.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The look: warm modern editorial. Ivory surfaces, deep forest text, sage for selection, terracotta only
 * when something needs your attention. Sans type for the interface, serif for your own words.
 */
object Ui {
    // Warm modern editorial: ivory surfaces, deep forest text and accent, terracotta only for what needs attention.
    val PAPER = Color.parseColor("#F6F4EE") // page background
    val SURFACE = Color.parseColor("#FFFFFF") // cards, fields
    val PAPER_SHADE = Color.parseColor("#ECEFE7") // soft tonal surface
    val PRIMARY = Color.parseColor("#344B3F") // deep muted forest: buttons, selected states, chart bars
    val PRIMARY_SOFT = Color.parseColor("#DCE6DC") // soft sage: selected backgrounds, calm panels
    val INK = Color.parseColor("#202923") // main text
    val INK_SOFT = Color.parseColor("#5F685F") // secondary text (a little darker than the suggested #707970 for contrast)
    val HAIR = Color.parseColor("#D9DED6") // outlines and dividers
    val RED = Color.parseColor("#A85A41") // terracotta for warnings (text-safe on ivory)
    val ACCENT = Color.parseColor("#B96F56")
    val ACCENT_SOFT = Color.parseColor("#F2E3DC")
    val HINT = Color.parseColor("#7F877F")
    val BAR = Color.parseColor("#B4C5B8") // chart bars other than the highlighted one

    // The stop-scrolling screen: deep forest charcoal with warm off-white text.
    val NIGHT = Color.parseColor("#18231E")
    val NIGHT_SURFACE = Color.parseColor("#25332C")
    val NIGHT_SOFT = Color.parseColor("#BFC9C0")
    val NIGHT_HAIR = Color.parseColor("#3A4A41")
    val ACCENT_LIGHT = Color.parseColor("#D9957A") // terracotta that reads on the dark screen

    // Sans for the interface; serif only for your own words.
    val SANS: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val SANS_BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    val QUOTE: Typeface = Typeface.create("serif", Typeface.ITALIC)
    val QUOTE_BOLD: Typeface = Typeface.create("serif", Typeface.BOLD)
    val LABEL: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun px(c: Context, v: Float): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun statusBarHeight(c: Context): Int {
        val id = c.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) c.resources.getDimensionPixelSize(id) else dp(c, 28)
    }

    /** A softly rounded box with an optional outline. */
    fun box(c: Context, fill: Int, stroke: Int = 0, strokeDp: Float = 0f, radiusDp: Int = 12): GradientDrawable {
        val g = GradientDrawable()
        g.setShape(GradientDrawable.RECTANGLE)
        g.setColor(fill)
        g.cornerRadius = dp(c, radiusDp).toFloat()
        if (strokeDp > 0f) g.setStroke(px(c, strokeDp), stroke)
        return g
    }

    /** A card: [fill] with a hairline outline and a generous corner. */
    fun card(c: Context, fill: Int = SURFACE, stroke: Int = HAIR, radiusDp: Int = 20): GradientDrawable =
        box(c, fill, stroke, 1f, radiusDp)

    /** A solid rounded shape (the timer pill). */
    fun round(c: Context, fill: Int, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setShape(GradientDrawable.RECTANGLE)
        g.setColor(fill)
        g.cornerRadius = dp(c, radiusDp).toFloat()
        return g
    }

    fun text(c: Context, s: CharSequence, sp: Float, color: Int = INK, face: Typeface = SANS): TextView {
        val tv = TextView(c)
        tv.text = s
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        tv.setTextColor(color)
        tv.typeface = face
        return tv
    }

    /** Small letter-spaced capitals for a few short flags ("TODAY", "YOUR PAUSE STATUS"). */
    fun label(c: Context, s: String, color: Int = INK_SOFT, sp: Float = 12f): TextView {
        val t = text(c, s.uppercase(), sp, color, LABEL)
        t.letterSpacing = 0.08f
        return t
    }

    /**
     * A rounded button, at least 52 dp high. Filled = solid [ink] block with [paper] text; otherwise an outline.
     * Pass ink = PAPER and paper = INK for the reversed (dark screen) version.
     */
    fun button(
        c: Context,
        label: String,
        filled: Boolean,
        ink: Int = PRIMARY,
        paper: Int = PAPER,
        onClick: () -> Unit
    ): TextView {
        val b = text(c, label, 16f, if (filled) paper else ink, SANS_BOLD)
        b.gravity = Gravity.CENTER
        b.background = if (filled) box(c, ink, 0, 0f, 14) else box(c, Color.TRANSPARENT, ink, 1.2f, 14)
        b.minHeight = dp(c, 52)
        b.setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 12))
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

    /** Dims a view while a finger is on it, like a button. It never swallows the touch. */
    fun press(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.alpha = 0.55f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.alpha = 1f
            }
            false
        }
    }

    /** A small On / Off switch. Tap to flip. */
    fun toggle(c: Context, on: Boolean, onChange: (Boolean) -> Unit): TextView {
        val t = TextView(c)
        var state = on

        fun paint() {
            t.text = if (state) "On" else "Off"
            t.setTextColor(if (state) PAPER else INK_SOFT)
            t.background = if (state) box(c, PRIMARY, 0, 0f, 12) else box(c, SURFACE, HAIR, 1f, 12)
        }

        t.typeface = SANS_BOLD
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.gravity = Gravity.CENTER
        t.minWidth = dp(c, 56)
        t.minHeight = dp(c, 36)
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8))
        paint()
        t.setOnClickListener {
            state = !state
            paint()
            t.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onChange(state)
        }
        return t
    }

    /** 83000 -> "1:23" */
    fun clock(ms: Long): String {
        val s = (ms + 500) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    fun spentLabel(ms: Long): String {
        val m = ms / 60000
        return if (m < 1) "under a minute" else "$m min"
    }

    /** 4380000 -> "1 h 13 min" (compact: "1h 13m"). Under a minute it shows seconds. */
    fun duration(ms: Long, compact: Boolean = false): String {
        if (ms <= 0L) return if (compact) "0m" else "0 min"
        val secs = (ms + 500L) / 1000L
        if (secs < 60L) return if (compact) "${secs}s" else "$secs s"
        val m = (ms + 30_000L) / 60_000L
        val h = m / 60L
        val mm = m % 60L
        return when {
            h == 0L -> if (compact) "${mm}m" else "$mm min"
            mm == 0L -> if (compact) "${h}h" else "$h h"
            else -> if (compact) "${h}h ${mm}m" else "$h h $mm min"
        }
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
fun LinearLayout.rule(thickDp: Float = 1f, topDp: Int = 0, color: Int = Ui.HAIR): LinearLayout {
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
fun LinearLayout.doubleRule(topDp: Int = 0, color: Int = Ui.HAIR): LinearLayout {
    rule(3f, topDp, color)
    rule(1f, 2, color)
    return this
}
