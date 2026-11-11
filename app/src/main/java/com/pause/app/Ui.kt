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

/** Colours, fonts and tiny view helpers. Everything is built in code: no layout XML, no libraries. */
object Ui {
    val BG_TOP = Color.parseColor("#140B2B")
    val BG_MID = Color.parseColor("#26113F")
    val BG_BOT = Color.parseColor("#3A1748")

    val NUDGE_TOP = Color.parseColor("#1A0B2E")
    val NUDGE_MID = Color.parseColor("#3B1553")
    val NUDGE_BOT = Color.parseColor("#6A2350")

    val CARD = Color.parseColor("#B01D1238")
    val STROKE = Color.parseColor("#26FFFFFF")
    val TEXT = Color.parseColor("#F6EEFF")
    val MUTED = Color.parseColor("#A99BC9")
    val ACCENT = Color.parseColor("#FFB48A")
    val ACCENT2 = Color.parseColor("#FF7A9A")
    val ON_ACCENT = Color.parseColor("#2B1236")
    val GREEN = Color.parseColor("#7CE0A8")

    val SERIF: Typeface = Typeface.create("serif", Typeface.NORMAL)
    val SERIF_ITALIC: Typeface = Typeface.create("serif", Typeface.ITALIC)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun dpf(c: Context, v: Float): Float = v * c.resources.displayMetrics.density

    fun bg(): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_MID, BG_BOT))

    fun nudgeBg(): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(NUDGE_TOP, NUDGE_MID, NUDGE_BOT))

    fun rounded(c: Context, fill: Int, radiusDp: Float, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.setColor(fill)
        g.cornerRadius = dpf(c, radiusDp)
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor)
        return g
    }

    fun accentFill(c: Context, radiusDp: Float): GradientDrawable {
        val g = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ACCENT, ACCENT2))
        g.cornerRadius = dpf(c, radiusDp)
        return g
    }

    fun text(c: Context, s: CharSequence, sp: Float, color: Int = TEXT, face: Typeface? = null): TextView {
        val tv = TextView(c)
        tv.text = s
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        tv.setTextColor(color)
        if (face != null) tv.typeface = face
        return tv
    }

    fun button(c: Context, label: String, filled: Boolean, onClick: () -> Unit): TextView {
        val b = text(c, label, 16f, if (filled) ON_ACCENT else TEXT, MEDIUM)
        b.gravity = Gravity.CENTER
        b.background = if (filled) accentFill(c, 28f)
        else rounded(c, Color.TRANSPARENT, 28f, Color.parseColor("#55FFFFFF"), 1)
        b.setPadding(dp(c, 20), dp(c, 15), dp(c, 20), dp(c, 15))
        b.isClickable = true
        b.setOnClickListener { onClick() }
        b.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.alpha = 0.7f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            false
        }
        return b
    }

    fun spentLabel(ms: Long): String {
        val m = ms / 60000
        return if (m < 1) "under a minute" else "$m min"
    }
}

/** Adds [v] to a vertical/horizontal LinearLayout with a top margin (in dp). Sizes are in pixels. */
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
