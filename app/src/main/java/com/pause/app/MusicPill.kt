package com.pause.app

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.media.MediaMetadataRetriever
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

/*
 * The stop screen's music: a small pill on the right edge (MusicPill) and, when you tap it, a calm player
 * (MusicScreen) with the cover, the name, a progress line and controls. All drawn in code, no libraries.
 */

/** A round "record": the song's embedded cover if it has one, otherwise a soft gradient with a note. */
class ArtView(context: Context, private val seed: String) : View(context) {

    private var bmp: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val src = Rect()
    private val dst = RectF()

    init {
        line.style = Paint.Style.STROKE
        paint.typeface = Ui.SANS_BOLD
        paint.textAlign = Paint.Align.CENTER
    }

    /** Looks for a cover inside the song file, off the main thread. Quietly keeps the gradient if there is none. */
    fun load(uri: String?) {
        if (uri == null) return
        val app = context.applicationContext
        Thread {
            var out: Bitmap? = null
            try {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(app, Uri.parse(uri))
                    val bytes = r.embeddedPicture
                    if (bytes != null) {
                        val o = BitmapFactory.Options()
                        o.inJustDecodeBounds = true
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                        var s = 1
                        while (o.outWidth / s > 700) s *= 2
                        val o2 = BitmapFactory.Options()
                        o2.inSampleSize = s
                        out = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
                    }
                } finally {
                    r.release()
                }
            } catch (e: Exception) {
            }
            val b = out
            if (b != null) {
                post {
                    bmp = b
                    invalidate()
                }
            }
        }.start()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = minOf(w, h) / 2f
        val cx = w / 2f
        val cy = h / 2f

        canvas.save()
        clip.reset()
        clip.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.clipPath(clip)
        val b = bmp
        if (b != null) {
            val side = minOf(b.width, b.height)
            src.set((b.width - side) / 2, (b.height - side) / 2, (b.width + side) / 2, (b.height + side) / 2)
            dst.set(0f, 0f, w, h)
            canvas.drawBitmap(b, src, dst, paint)
        } else {
            val pairs = arrayOf(
                intArrayOf(Color.parseColor("#3E6B58"), Color.parseColor("#D9957A")),
                intArrayOf(Color.parseColor("#2F4A3E"), Color.parseColor("#A9C2B0")),
                intArrayOf(Color.parseColor("#7A4F3C"), Color.parseColor("#E8CDAE")),
                intArrayOf(Color.parseColor("#2E4A5A"), Color.parseColor("#9CC0CE"))
            )
            val p = pairs[abs(seed.hashCode()) % pairs.size]
            paint.shader = LinearGradient(0f, 0f, w, h, p[0], p[1], Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, paint)
            paint.shader = null
            paint.color = Color.parseColor("#CCFFFFFF")
            paint.textSize = r * 0.9f
            canvas.drawText("♪", cx, cy + r * 0.32f, paint)
        }
        canvas.restore()

        // grooves and the centre hole make it read as a record
        line.color = Color.parseColor("#22000000")
        line.strokeWidth = maxOf(1f, r * 0.012f)
        canvas.drawCircle(cx, cy, r * 0.82f, line)
        canvas.drawCircle(cx, cy, r * 0.64f, line)
        line.color = Color.parseColor("#33FFFFFF")
        line.strokeWidth = maxOf(1f, r * 0.02f)
        canvas.drawCircle(cx, cy, r - line.strokeWidth / 2f, line)
        paint.shader = null
        paint.color = Ui.NIGHT
        canvas.drawCircle(cx, cy, r * 0.11f, paint)
        line.color = Color.parseColor("#55FFFFFF")
        line.strokeWidth = maxOf(1f, r * 0.014f)
        canvas.drawCircle(cx, cy, r * 0.11f, line)
    }
}

/** Three little bars that dance while the music plays and rest while it is paused. */
class EqView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        paint.color = Ui.ACCENT_LIGHT
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val n = 3
        val gap = w * 0.16f
        val bw = (w - gap * (n - 1)) / n
        val t = SystemClock.uptimeMillis() / 1000f
        val playing = !MusicPlayer.paused
        for (i in 0 until n) {
            val f = if (playing) 0.3f + 0.7f * abs(sin(t * 3.4f + i * 1.9f)) else 0.28f
            val bh = h * f
            val x = i * (bw + gap)
            canvas.drawRoundRect(x, h - bh, x + bw, h, bw / 2f, bw / 2f, paint)
        }
        if (playing) postInvalidateOnAnimation()
    }

    /** Call when play/pause changes, so a resting bar set starts dancing again. */
    fun kick() = invalidate()
}

/** The little drawn symbols for the player. */
class MusicIcon(context: Context, var kind: Int, private val color: Int) : View(context) {
    companion object {
        const val PLAY = 0
        const val PAUSE = 1
        const val NEXT = 2
        const val PREV = 3
        const val CHEVRON = 4
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun set(k: Int) {
        if (k == kind) return
        kind = k
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height) / 24f
        canvas.save()
        canvas.translate((width - 24f * s) / 2f, (height - 24f * s) / 2f)
        canvas.scale(s, s)
        paint.color = color
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = 2f
        path.reset()
        when (kind) {
            PLAY -> {
                path.moveTo(8.5f, 5.5f); path.lineTo(18.5f, 12f); path.lineTo(8.5f, 18.5f); path.close()
                canvas.drawPath(path, paint)
            }
            PAUSE -> {
                canvas.drawRoundRect(7.5f, 5.5f, 10.5f, 18.5f, 1.5f, 1.5f, paint)
                canvas.drawRoundRect(13.5f, 5.5f, 16.5f, 18.5f, 1.5f, 1.5f, paint)
            }
            NEXT -> {
                path.moveTo(6.5f, 6.5f); path.lineTo(15f, 12f); path.lineTo(6.5f, 17.5f); path.close()
                canvas.drawPath(path, paint)
                canvas.drawRoundRect(16.5f, 6.5f, 18.5f, 17.5f, 1f, 1f, paint)
            }
            PREV -> {
                path.moveTo(17.5f, 6.5f); path.lineTo(9f, 12f); path.lineTo(17.5f, 17.5f); path.close()
                canvas.drawPath(path, paint)
                canvas.drawRoundRect(5.5f, 6.5f, 7.5f, 17.5f, 1f, 1f, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.4f
                path.moveTo(6f, 9f); path.lineTo(12f, 15f); path.lineTo(18f, 9f)
                canvas.drawPath(path, paint)
            }
        }
        canvas.restore()
    }
}

/** A thin progress line with a small knob. Shows where you are; it is not a slider. */
class ProgressLine(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var fraction = 0f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = Ui.px(context, 4f).toFloat()
        val y = h / 2f
        val pad = Ui.px(context, 5f).toFloat()
        val x0 = pad
        val x1 = w - pad
        paint.color = Ui.NIGHT_HAIR
        canvas.drawRoundRect(x0, y - t / 2f, x1, y + t / 2f, t / 2f, t / 2f, paint)
        val x = x0 + (x1 - x0) * fraction
        paint.color = Ui.PAPER
        canvas.drawRoundRect(x0, y - t / 2f, x, y + t / 2f, t / 2f, t / 2f, paint)
        canvas.drawCircle(x, y, pad, paint)
    }
}

private fun View.pressScale(down: Float = 0.9f) {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(down).scaleY(down).setDuration(110).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2.2f)).start()
        }
        false
    }
}

/** The small, cute pill on the right edge of the stop screen: a spinning record and three dancing bars. */
class MusicPill(context: Context, title: String, uri: String?, onTap: () -> Unit) : LinearLayout(context) {

    private val art = ArtView(context, title)
    private val eq = EqView(context)
    private val spin = ObjectAnimator.ofFloat(art, View.ROTATION, 0f, 360f)

    init {
        val d = { v: Int -> Ui.dp(context, v) }
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(d(6), d(6), d(10), d(6))
        val r = d(22).toFloat()
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#EC25332C"))
        bg.cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        bg.setStroke(d(1), Ui.NIGHT_HAIR)
        background = bg
        addView(art, LayoutParams(d(32), d(32)))
        val eqLp = LayoutParams(d(13), d(15))
        eqLp.leftMargin = d(8)
        addView(eq, eqLp)

        spin.duration = 24000
        spin.interpolator = LinearInterpolator()
        spin.repeatCount = ObjectAnimator.INFINITE

        contentDescription = "Music: $title. Tap to open the player."
        isClickable = true
        setOnClickListener { onTap() }
        pressScale(0.94f)
        art.load(uri)
    }

    /** Spin while playing, rest while paused. */
    fun sync() {
        if (!spin.isStarted) spin.start()
        if (MusicPlayer.paused) spin.pause() else spin.resume()
        eq.kick()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        sync()
    }

    override fun onDetachedFromWindow() {
        spin.cancel()
        super.onDetachedFromWindow()
    }
}

/** The player: cover, name, progress and controls. Its quote-moving and fading is driven by NudgeView. */
class MusicScreen(
    context: Context, private val title: String, uri: String?, topPad: Int, private val onBack: () -> Unit
) : LinearLayout(context) {

    private val d = { v: Int -> Ui.dp(context, v) }
    private val art: ArtView
    private val spin: ObjectAnimator
    private val header = LinearLayout(context)
    private val name: TextView
    private val sub: TextView
    private val progressBox = LinearLayout(context)
    private val progress = ProgressLine(context)
    private val elapsed: TextView
    private val total: TextView
    private val controls = LinearLayout(context)
    private val playIcon: MusicIcon
    private val nextBox: FrameLayout
    private val steps = ArrayList<View>()
    private var isOpen = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(d(28), topPad + d(4), d(28), 0)
        isClickable = true // the quote behind it should not be touched while the player is up

        // top row: a chevron to go back, "Now playing" in the middle
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = FrameLayout(context)
        back.setPadding(d(8), d(8), d(8), d(8))
        back.addView(MusicIcon(context, MusicIcon.CHEVRON, Ui.NIGHT_SOFT), FrameLayout.LayoutParams(d(24), d(24)))
        back.contentDescription = "Back to the quote"
        back.isClickable = true
        back.setOnClickListener { onBack() }
        back.pressScale(0.85f)
        header.addView(back, LayoutParams(d(40), d(40)))
        val now = Ui.text(context, "Now playing", 14f, Ui.NIGHT_SOFT, Ui.SANS_BOLD)
        now.gravity = Gravity.CENTER
        header.addView(now, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(View(context), LayoutParams(d(40), d(40)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        steps.add(header)

        // the record
        val dm = resources.displayMetrics
        val artPx = minOf(dm.widthPixels * 0.58f, dm.heightPixels * 0.27f).toInt()
        art = ArtView(context, title)
        art.load(uri)
        val artHolder = FrameLayout(context)
        artHolder.addView(art, FrameLayout.LayoutParams(artPx, artPx, Gravity.CENTER))
        val artLp = LayoutParams(LayoutParams.MATCH_PARENT, artPx)
        artLp.topMargin = d(24)
        addView(artHolder, artLp)
        spin = ObjectAnimator.ofFloat(art, View.ROTATION, 0f, 360f)
        spin.duration = 42000
        spin.interpolator = LinearInterpolator()
        spin.repeatCount = ObjectAnimator.INFINITE

        // name
        name = Ui.text(context, title, 22f, Ui.PAPER, Ui.SANS_BOLD)
        name.gravity = Gravity.CENTER
        name.maxLines = 2
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        val nameLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        nameLp.topMargin = d(26)
        addView(name, nameLp)
        sub = Ui.text(context, if (uri == null) "Pause" else "From your phone", 14f, Ui.NIGHT_SOFT, Ui.SANS)
        sub.gravity = Gravity.CENTER
        val subLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        subLp.topMargin = d(4)
        addView(sub, subLp)

        // progress
        progressBox.orientation = VERTICAL
        progressBox.addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, d(14)))
        val times = LinearLayout(context)
        times.orientation = HORIZONTAL
        elapsed = Ui.text(context, "0:00", 12f, Ui.NIGHT_SOFT, Ui.SANS)
        total = Ui.text(context, "0:00", 12f, Ui.NIGHT_SOFT, Ui.SANS)
        times.addView(elapsed, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        total.gravity = Gravity.END
        times.addView(total, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        progressBox.addView(times, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val pbLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        pbLp.topMargin = d(24)
        addView(progressBox, pbLp)

        // controls: restart, play / pause, and (with chosen parts) next part
        controls.orientation = HORIZONTAL
        controls.gravity = Gravity.CENTER
        val restart = control(MusicIcon.PREV, "Play from the start") {
            if (MusicPlayer.partCount > 1) MusicPlayer.skipPart(false) else MusicPlayer.restart()
            refresh()
        }
        controls.addView(restart, LayoutParams(d(52), d(52)))

        val playBtn = FrameLayout(context)
        val circle = GradientDrawable()
        circle.shape = GradientDrawable.OVAL
        circle.setColor(Ui.PAPER)
        playBtn.background = circle
        playIcon = MusicIcon(context, MusicIcon.PAUSE, Ui.NIGHT)
        playBtn.addView(playIcon, FrameLayout.LayoutParams(d(30), d(30), Gravity.CENTER))
        playBtn.isClickable = true
        playBtn.contentDescription = "Play or pause"
        playBtn.setOnClickListener {
            MusicPlayer.togglePause()
            refresh()
            playIcon.scaleX = 0.7f
            playIcon.scaleY = 0.7f
            playIcon.animate().scaleX(1f).scaleY(1f).setDuration(320)
                .setInterpolator(OvershootInterpolator(2.4f)).start()
        }
        playBtn.pressScale(0.92f)
        val playLp = LayoutParams(d(68), d(68))
        playLp.leftMargin = d(22)
        playLp.rightMargin = d(22)
        controls.addView(playBtn, playLp)

        nextBox = control(MusicIcon.NEXT, "Next part") {
            MusicPlayer.skipPart(true)
            refresh()
        }
        controls.addView(nextBox, LayoutParams(d(52), d(52)))
        val cLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        cLp.topMargin = d(20)
        addView(controls, cLp)

        steps.addAll(listOf<View>(name, sub, progressBox, controls))
        refresh()
        visibility = INVISIBLE
    }

    private fun control(kind: Int, desc: String, onTap: () -> Unit): FrameLayout {
        val f = FrameLayout(context)
        f.setPadding(d(12), d(12), d(12), d(12))
        f.addView(MusicIcon(context, kind, Ui.PAPER), FrameLayout.LayoutParams(d(28), d(28), Gravity.CENTER))
        f.isClickable = true
        f.contentDescription = desc
        f.setOnClickListener { onTap() }
        f.pressScale(0.85f)
        return f
    }

    private fun clock(ms: Long): String {
        val s = (ms / 1000L).toInt()
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    /** Brings the play icon, the times and the line up to date. */
    fun refresh() {
        playIcon.set(if (MusicPlayer.paused) MusicIcon.PLAY else MusicIcon.PAUSE)
        playIcon.contentDescription = if (MusicPlayer.paused) "Play" else "Pause"
        nextBox.visibility = if (MusicPlayer.partCount > 1) VISIBLE else GONE
        val (pos, len) = MusicPlayer.timeline()
        progress.fraction = if (len > 0L) pos.toFloat() / len.toFloat() else 0f
        elapsed.text = clock(pos)
        total.text = clock(len)
        if (isOpen) {
            if (!spin.isStarted) spin.start()
            if (MusicPlayer.paused) spin.pause() else spin.resume()
        }
    }

    private val ticker: Runnable = object : Runnable {
        override fun run() {
            if (!isOpen) return
            refresh()
            postDelayed(this, 250)
        }
    }

    /** Where the controls end, so the quote can settle underneath. */
    fun controlsBottom(): Int = controls.bottom

    fun enter() {
        isOpen = true
        visibility = VISIBLE
        refresh()
        val dec = DecelerateInterpolator(1.6f)
        steps.forEachIndexed { i, v ->
            v.animate().cancel()
            v.alpha = 0f
            v.translationY = d(26).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(160L + i * 70L).setDuration(520)
                .setInterpolator(dec).start()
        }
        // the record sweeps in from the pill's side, growing as it settles
        art.animate().cancel()
        art.alpha = 0f
        art.scaleX = 0.35f
        art.scaleY = 0.35f
        art.translationX = d(130).toFloat()
        art.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f).setStartDelay(60).setDuration(760)
            .setInterpolator(OvershootInterpolator(0.85f)).start()
        removeCallbacks(ticker)
        postDelayed(ticker, 250)
    }

    fun exit(done: () -> Unit) {
        isOpen = false
        removeCallbacks(ticker)
        spin.pause()
        steps.forEach { v ->
            v.animate().cancel()
            v.animate().alpha(0f).translationY(d(14).toFloat()).setStartDelay(0).setDuration(220).start()
        }
        art.animate().cancel()
        art.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).translationX(d(120).toFloat())
            .setStartDelay(0).setDuration(320).setInterpolator(DecelerateInterpolator())
            .withEndAction {
                visibility = INVISIBLE
                done()
            }.start()
    }

    override fun onDetachedFromWindow() {
        isOpen = false
        removeCallbacks(ticker)
        spin.cancel()
        super.onDetachedFromWindow()
    }
}
