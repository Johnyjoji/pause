package com.pause.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * The five tab icons, drawn with a pen on a 24 x 24 grid: thin lines with round ends, a few solid
 * dots. Nothing to download and no image files. The chosen tab is drawn in the primary green with a
 * slightly heavier line; the others are softer grey-green.
 *
 * Give it an explicit size when you add it to a layout.
 */
class TabIcon(context: Context, private val kind: Int) : View(context) {

    companion object {
        const val HOME = 0
        const val STATS = 1
        const val WORDS = 2
        const val MUSIC = 3
        const val SETTINGS = 4
    }

    /** True for the tab that is open. */
    var chosen: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val oval = RectF()

    init {
        line.style = Paint.Style.STROKE
        line.strokeCap = Paint.Cap.ROUND
        line.strokeJoin = Paint.Join.ROUND
        solid.style = Paint.Style.FILL
        knob.style = Paint.Style.FILL
        knob.color = Ui.PAPER
    }

    override fun onDraw(canvas: Canvas) {
        val unit = minOf(width, height) / 24f
        if (unit <= 0f) return

        knob.color = if (chosen) Ui.PRIMARY_SOFT else Ui.PAPER
        val color = if (chosen) Ui.PRIMARY else Ui.INK_SOFT
        line.color = color
        line.strokeWidth = if (chosen) 1.9f else 1.5f
        solid.color = color

        canvas.save()
        canvas.translate((width - 24f * unit) / 2f, (height - 24f * unit) / 2f)
        canvas.scale(unit, unit)
        when (kind) {
            HOME -> drawHome(canvas)
            STATS -> drawStats(canvas)
            WORDS -> drawWords(canvas)
            MUSIC -> drawMusic(canvas)
            else -> drawSettings(canvas)
        }
        canvas.restore()
    }

    /** A house: roof, walls, a door. */
    private fun drawHome(c: Canvas) {
        path.reset()
        path.moveTo(3f, 11f)
        path.lineTo(12f, 3.5f)
        path.lineTo(21f, 11f)
        c.drawPath(path, line)

        path.reset()
        path.moveTo(5.5f, 9.5f)
        path.lineTo(5.5f, 20.5f)
        path.lineTo(18.5f, 20.5f)
        path.lineTo(18.5f, 9.5f)
        c.drawPath(path, line)

        c.drawRect(10f, 14f, 14f, 20.5f, line)
    }

    /** Three flat bars on a baseline, like the charts. */
    private fun drawStats(c: Canvas) {
        c.drawLine(3f, 20.5f, 21f, 20.5f, line)
        c.drawRect(5f, 13f, 9f, 20.5f, line)
        c.drawRect(10f, 5f, 14f, 20.5f, line)
        c.drawRect(15f, 9f, 19f, 20.5f, line)
    }

    /** A pair of opening quotation marks: a dot with a curl. */
    private fun drawWords(c: Canvas) {
        val tail = Paint(line)
        tail.strokeWidth = 3f
        for (cx in floatArrayOf(7.5f, 16.5f)) {
            c.drawCircle(cx, 14.6f, 3.1f, solid)
            path.reset()
            path.moveTo(cx + 2.3f, 13.2f)
            path.quadTo(cx + 2.7f, 9.2f, cx + 5.2f, 7f)
            c.drawPath(path, tail)
        }
    }

    /** Two beamed notes. */
    private fun drawMusic(c: Canvas) {
        c.drawLine(9.5f, 17f, 9.5f, 5.5f, line)
        c.drawLine(18.5f, 15.5f, 18.5f, 4.5f, line)

        path.reset()
        path.moveTo(9.5f, 5.2f)
        path.lineTo(18.5f, 3.8f)
        path.lineTo(18.5f, 7.4f)
        path.lineTo(9.5f, 8.8f)
        path.close()
        c.drawPath(path, solid)

        c.save()
        c.rotate(-20f, 7f, 17.5f)
        oval.set(3.8f, 15.2f, 10.2f, 19.8f)
        c.drawOval(oval, solid)
        c.restore()

        c.save()
        c.rotate(-20f, 16f, 16f)
        oval.set(12.8f, 13.7f, 19.2f, 18.3f)
        c.drawOval(oval, solid)
        c.restore()
    }

    /** Three sliders, the same as the ones in Settings. */
    private fun drawSettings(c: Canvas) {
        val ys = floatArrayOf(6f, 12f, 18f)
        val xs = floatArrayOf(15f, 8f, 16f)
        for (i in 0 until 3) {
            c.drawLine(3f, ys[i], 21f, ys[i], line)
            c.drawCircle(xs[i], ys[i], 2.6f, knob)
            c.drawCircle(xs[i], ys[i], 2.6f, line)
        }
    }
}
