package com.pause.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View

/**
 * Plain bars on paper: one ink baseline, flat bars, small serif labels. If [mark] is set, that bar is
 * drawn in full ink and the others in a lighter tone, so "today" or "now" stands out. Give it an explicit
 * height when you add it to a layout.
 */
class BarChart(context: Context) : View(context) {

    private var values: List<Long> = emptyList()
    private var labels: List<String> = emptyList()
    private var mark = -1
    private var showValues = false

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint()

    init {
        textPaint.typeface = Ui.SANS
        textPaint.textAlign = Paint.Align.CENTER
        basePaint.color = Ui.HAIR
        basePaint.strokeWidth = Ui.px(context, 1f).toFloat().coerceAtLeast(1f)
    }

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun dpf(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    /**
     * [values] are milliseconds, one per bar. [labels] has one entry per bar ("" for none). [mark] is the
     * index of the bar to highlight, or -1. [showValues] prints the minutes above each bar.
     */
    fun set(values: List<Long>, labels: List<String>, mark: Int, showValues: Boolean) {
        this.values = values
        this.labels = labels
        this.mark = mark
        this.showValues = showValues
        invalidate()
    }

    private fun minutesLabel(ms: Long): String {
        val m = (ms + 30_000L) / 60_000L
        return if (m == 0L) "<1" else m.toString()
    }

    override fun onDraw(canvas: Canvas) {
        val n = values.size
        if (n == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val textSize = sp(11f)
        val bottom = h - textSize * 1.7f
        val top = if (showValues) textSize * 1.8f else dpf(4f)

        var max = 1L
        for (v in values) if (v > max) max = v

        val slot = w / n
        val gap = minOf(slot * 0.3f, dpf(10f))
        val barW = slot - gap

        canvas.drawLine(0f, bottom, w, bottom, basePaint)

        for (i in 0 until n) {
            val v = values[i]
            val x = i * slot + gap / 2f
            var bh = (v.toFloat() / max.toFloat()) * (bottom - top)
            if (v > 0L && bh < dpf(2f)) bh = dpf(2f)
            if (v == 0L) bh = dpf(1.5f)
            barPaint.color = when {
                v == 0L -> Ui.HAIR
                mark < 0 || i == mark -> Ui.PRIMARY
                else -> Ui.BAR
            }
            canvas.drawRect(x, bottom - bh, x + barW, bottom, barPaint)

            if (showValues && v > 0L) {
                textPaint.textSize = textSize
                textPaint.color = if (i == mark) Ui.PRIMARY else Ui.INK_SOFT
                canvas.drawText(minutesLabel(v), x + barW / 2f, bottom - bh - dpf(4f), textPaint)
            }

            val label = if (i < labels.size) labels[i] else ""
            if (label.isNotEmpty()) {
                textPaint.textSize = textSize
                textPaint.color = if (i == mark) Ui.PRIMARY else Ui.INK_SOFT
                val half = textPaint.measureText(label) / 2f
                val centre = x + barW / 2f
                val cx = if (w - half >= half) centre.coerceIn(half, w - half) else centre
                canvas.drawText(label, cx, h - textSize * 0.35f, textPaint)
            }
        }
    }
}

/**
 * One column per day, built from small squares: a filled square for each check-in where you got what you came
 * for, a hollow one for each "not quite". Days without an answer stay empty. Give it an explicit height.
 */
class IntentChart(context: Context) : View(context) {

    private var yes: List<Int> = emptyList()
    private var no: List<Int> = emptyList()
    private var labels: List<String> = emptyList()
    private var mark = -1

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint()

    init {
        fill.style = Paint.Style.FILL
        fill.color = Ui.PRIMARY
        line.style = Paint.Style.STROKE
        line.color = Ui.PRIMARY
        line.strokeWidth = Ui.px(context, 1.4f).toFloat().coerceAtLeast(1f)
        textPaint.typeface = Ui.SANS
        textPaint.textAlign = Paint.Align.CENTER
        basePaint.color = Ui.HAIR
        basePaint.strokeWidth = Ui.px(context, 1f).toFloat().coerceAtLeast(1f)
    }

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun dpf(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    /** [yes] and [no] are counts per day, [labels] has one entry per day ("" for none), [mark] is today's index or -1. */
    fun set(yes: List<Int>, no: List<Int>, labels: List<String>, mark: Int) {
        this.yes = yes
        this.no = no
        this.labels = labels
        this.mark = mark
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val n = yes.size
        if (n == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val textSize = sp(11f)
        val bottom = h - textSize * 1.7f
        val top = dpf(4f)

        canvas.drawLine(0f, bottom, w, bottom, basePaint)

        var most = 1
        for (i in 0 until n) {
            val total = yes[i] + (if (i < no.size) no[i] else 0)
            if (total > most) most = total
        }
        val slot = w / n
        val gap = if (n > 12) dpf(2f) else dpf(4f)
        val side = minOf(slot - gap, (bottom - top) / most - gap, dpf(20f)).coerceAtLeast(dpf(3f))
        val half = line.strokeWidth / 2f

        for (i in 0 until n) {
            val x0 = i * slot + (slot - side) / 2f
            val ys = yes[i]
            val ns = if (i < no.size) no[i] else 0
            for (k in 0 until ys + ns) {
                val sTop = bottom - gap - (k + 1) * side - k * gap
                if (k < ys) {
                    canvas.drawRect(x0, sTop, x0 + side, sTop + side, fill)
                } else {
                    canvas.drawRect(x0 + half, sTop + half, x0 + side - half, sTop + side - half, line)
                }
            }

            val label = if (i < labels.size) labels[i] else ""
            if (label.isNotEmpty()) {
                textPaint.textSize = textSize
                textPaint.color = if (i == mark) Ui.PRIMARY else Ui.INK_SOFT
                val halfW = textPaint.measureText(label) / 2f
                val centre = i * slot + slot / 2f
                val cx = if (w - halfW >= halfW) centre.coerceIn(halfW, w - halfW) else centre
                canvas.drawText(label, cx, h - textSize * 0.35f, textPaint)
            }
        }
    }
}

/**
 * One day's answers on a 24-hour line: a filled dot for each check-in where you got what you came for, a ring for
 * each "not quite", placed at the hour the check-in started (dots in the same hour stack). [mark] is the dot to
 * highlight (the answer just given), or -1. Give it an explicit height.
 */
class IntentPlot(context: Context, private val dark: Boolean = false) : View(context) {

    private var hours: List<Float> = emptyList()
    private var answers: List<Int> = emptyList() // Prefs.INTENT_MET or INTENT_NOT
    private var mark = -1

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint()

    init {
        fill.color = if (dark) Ui.PAPER else Ui.PRIMARY
        line.style = Paint.Style.STROKE
        line.color = if (dark) Ui.ACCENT_LIGHT else Ui.ACCENT
        line.strokeWidth = Ui.px(context, 2f).toFloat().coerceAtLeast(1f)
        halo.color = if (dark) Ui.NIGHT_HAIR else Ui.PRIMARY_SOFT
        textPaint.typeface = Ui.SANS
        textPaint.textAlign = Paint.Align.CENTER
        basePaint.color = if (dark) Ui.NIGHT_HAIR else Ui.HAIR
        basePaint.strokeWidth = Ui.px(context, 1f).toFloat().coerceAtLeast(1f)
    }

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun dpf(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    fun set(hours: List<Float>, answers: List<Int>, mark: Int) {
        this.hours = hours
        this.answers = answers
        this.mark = mark
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val textSize = sp(11f)
        val bottom = h - textSize * 1.7f
        val pad = dpf(10f)
        val span = w - pad * 2f

        canvas.drawLine(0f, bottom, w, bottom, basePaint)
        textPaint.textSize = textSize
        textPaint.color = if (dark) Ui.NIGHT_SOFT else Ui.INK_SOFT
        val ticks = listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p", 24 to "12a")
        for ((hr, label) in ticks) {
            val x = pad + span * hr / 24f
            canvas.drawLine(x, bottom, x, bottom + dpf(3f), basePaint)
            val half = textPaint.measureText(label) / 2f
            canvas.drawText(label, x.coerceIn(half, w - half), h - textSize * 0.35f, textPaint)
        }

        val side = dpf(11f)
        val stack = IntArray(24)
        for (i in hours.indices) {
            val hr = hours[i].coerceIn(0f, 23.99f)
            val x = pad + span * hr / 24f
            val k = stack[hr.toInt()]++
            val y = bottom - dpf(10f) - side / 2f - k * (side * 1.15f)
            if (i == mark) canvas.drawCircle(x, y, side * 1.05f, halo)
            if (answers[i] == Prefs.INTENT_MET) {
                canvas.drawCircle(x, y, side / 2f, fill)
            } else {
                canvas.drawCircle(x, y, side / 2f - line.strokeWidth / 2f, line)
            }
        }
    }
}

/** One flat bar cut into proportional pieces, each with its own colour. Give it an explicit height. */
class SplitBar(context: Context) : View(context) {

    private var parts: List<Pair<Long, Int>> = emptyList()
    private val paint = Paint()

    /** Each part is (size, colour). Parts of size 0 are skipped. */
    fun set(parts: List<Pair<Long, Int>>) {
        this.parts = parts
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        var total = 0L
        for (p in parts) total += p.first
        if (total <= 0L) {
            paint.color = Ui.HAIR
            canvas.drawRect(0f, h / 2f - 1f, w, h / 2f + 1f, paint)
            return
        }
        val shown = parts.filter { it.first > 0L }
        val gap = Ui.px(context, 2f).toFloat()
        val usable = w - gap * (shown.size - 1)
        var x = 0f
        for (p in shown) {
            val seg = usable * p.first.toFloat() / total.toFloat()
            paint.color = p.second
            canvas.drawRect(x, 0f, x + seg, h, paint)
            x += seg + gap
        }
    }
}
