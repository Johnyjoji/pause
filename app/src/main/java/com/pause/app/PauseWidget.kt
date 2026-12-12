package com.pause.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * The home-screen widget. It comes in two sizes that switch as you resize it:
 *  - compact (2 cells wide or short): time in guarded apps, a line of caption and the streak;
 *  - full (4 x 2 and up): the same plus three small numbers, and from about 3 cells tall also an hourly chart and
 *    two buttons ("Rest Pause" and "All insights").
 * After 9 pm until 4 am it shows the day's reflection instead of the small numbers. It is redrawn when a number
 * changes, when Android asks (about every half hour) and at the next 4 am / 9 pm / end of a rest. With no widget
 * on the home screen, refresh() finds nothing to do and returns at once.
 */
class PauseWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, build(context, manager.getAppWidgetOptions(id)))
        schedule(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        manager.updateAppWidget(id, build(context, newOptions))
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REST -> {
                // The widget's "Rest Pause" button: rest for an hour, or end the rest.
                if (Prefs.resting(context)) Prefs.setRestUntil(context, 0L)
                else Prefs.setRestUntil(context, System.currentTimeMillis() + 60 * 60_000L)
                refresh(context)
            }
            ACTION_TICK -> refresh(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(tickIntent(context))
        } catch (e: Exception) {
        }
    }

    companion object {
        const val ACTION_REST = "com.pause.app.WIDGET_REST"
        const val ACTION_TICK = "com.pause.app.WIDGET_TICK"

        /** Redraws every Pause widget on the home screen. Safe to call often; does nothing if there are none. */
        fun refresh(c: Context) {
            try {
                val app = c.applicationContext
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, PauseWidget::class.java))
                if (ids.isEmpty()) return
                for (id in ids) manager.updateAppWidget(id, build(app, manager.getAppWidgetOptions(id)))
                schedule(app)
            } catch (e: Exception) {
            }
        }

        private fun tickIntent(c: Context): PendingIntent {
            val i = Intent(c, PauseWidget::class.java)
            i.action = ACTION_TICK
            return PendingIntent.getBroadcast(c, 9, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** One quiet alarm (no special permission, Android may shift it a little) for the next time the widget should change. */
        private fun schedule(c: Context) {
            try {
                val now = System.currentTimeMillis()
                val cal = Calendar.getInstance()
                var next = Long.MAX_VALUE
                for (h in intArrayOf(4, 21)) {
                    cal.timeInMillis = now
                    cal.set(Calendar.HOUR_OF_DAY, h)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 5)
                    cal.set(Calendar.MILLISECOND, 0)
                    if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_MONTH, 1)
                    next = minOf(next, cal.timeInMillis)
                }
                val rest = Prefs.restUntil(c)
                if (rest > now && rest != Long.MAX_VALUE) next = minOf(next, rest + 1000L)
                val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.set(AlarmManager.RTC, next, tickIntent(c))
            } catch (e: Exception) {
            }
        }

        private fun activity(c: Context, code: Int, tab: Int): PendingIntent {
            val open = Intent(c, MainActivity::class.java)
            open.putExtra(MainActivity.EXTRA_TAB, tab)
            return PendingIntent.getActivity(c, code, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /**
         * Minutes per hour as bars, with every hour labelled underneath, drawn into a bitmap (a widget cannot
         * hold a custom view). The bitmap is sized to the widget so the text is not stretched.
         */
        private fun chart(c: Context, minWidthDp: Int, hours: LongArray, nowHour: Int): Bitmap {
            val d = c.resources.displayMetrics.density
            val w = ((minWidthDp - 28) * d).toInt().coerceIn(360, 1500)
            val h = (66f * d).toInt().coerceAtLeast(120)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val text = Paint(Paint.ANTI_ALIAS_FLAG)
            text.typeface = Ui.SANS
            text.textAlign = Paint.Align.CENTER
            val slot = w / 24f
            text.textSize = minOf(slot * 0.52f, 10.5f * d)
            val labelH = text.textSize * 1.55f
            val base = h - labelH
            var max = 1L
            for (v in hours) if (v > max) max = v
            val gap = slot * 0.26f
            paint.color = Color.argb(70, 95, 104, 95)
            canvas.drawRect(0f, base, w.toFloat(), base + maxOf(2f, d), paint)
            val radius = minOf(slot * 0.22f, 4f * d)
            for (i in 0 until 24) {
                val v = hours[i]
                val bh = if (v > 0L) maxOf(5f * d, v.toFloat() / max.toFloat() * (base - 4f * d)) else 2f * d
                paint.color = when {
                    v == 0L -> Color.argb(90, 95, 104, 95)
                    i == nowHour -> Ui.ACCENT
                    else -> Ui.PRIMARY
                }
                val x = i * slot + gap / 2f
                canvas.drawRoundRect(x, base - bh, x + slot - gap, base, radius, radius, paint)
                val h12 = if (i % 12 == 0) 12 else i % 12
                val label = when (i) {
                    0 -> "12a"
                    12 -> "12p"
                    else -> h12.toString()
                }
                text.color = if (i == nowHour) Ui.ACCENT else Ui.INK_SOFT
                text.isFakeBoldText = i == nowHour || i == 0 || i == 12
                canvas.drawText(label, i * slot + slot / 2f, h - text.textSize * 0.25f, text)
            }
            return bmp
        }

        private fun build(c: Context, options: Bundle?): RemoteViews {
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) ?: 110
            val compact = minW < 180 || minH < 100
            val tall = !compact && minH >= 190

            val t = Prefs.today(c)
            val streak = Prefs.streak(c)[0]
            val resting = Prefs.resting(c)
            val night = Reflection.isNight()
            val v = RemoteViews(c.packageName, if (compact) R.layout.widget_pause_small else R.layout.widget_pause)

            // what to show: the day's reflection at night, otherwise today
            val sleepy = night || resting
            v.setImageViewResource(R.id.w_mascot, if (sleepy) R.drawable.mascot_night else R.drawable.mascot_day)
            v.setTextViewText(
                R.id.w_head,
                if (resting) "PAUSE · RESTING" else if (night) "PAUSE · TONIGHT" else "PAUSE · TODAY"
            )
            var note = ""
            if (night) {
                val (ms, caption, tomorrow) = Reflection.lines(c)
                v.setTextViewText(R.id.w_time, Ui.duration(ms, true))
                v.setTextViewText(R.id.w_caption, caption)
                note = tomorrow
            } else {
                v.setTextViewText(R.id.w_time, Ui.duration(t.ms, true))
                v.setTextViewText(R.id.w_caption, "in your guarded apps today")
            }

            if (compact) {
                v.setTextViewText(R.id.w_streak, "$streak ${if (streak == 1) "day" else "days"} streak")
                v.setOnClickPendingIntent(R.id.widget_root, activity(c, 0, 0))
                return v
            }

            v.setViewVisibility(R.id.w_stats, if (night) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.w_note, if (night) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.w_note, note)
            v.setTextViewText(R.id.w_n1, streak.toString())
            v.setTextViewText(R.id.w_c1, if (streak == 1) "day streak" else "days streak")
            v.setTextViewText(R.id.w_n2, t.checkIns.toString())
            v.setTextViewText(R.id.w_c2, if (t.checkIns == 1) "check-in" else "check-ins")
            val answered = t.met + t.notMet
            if (answered > 0) {
                v.setTextViewText(R.id.w_n3, "${t.met}/$answered")
                v.setTextViewText(R.id.w_c3, "did what you came for")
            } else {
                v.setTextViewText(R.id.w_n3, t.kept.toString())
                v.setTextViewText(R.id.w_c3, "kept scrolling")
            }

            // taller sizes: the hourly chart and two buttons
            v.setViewVisibility(R.id.w_extra, if (tall) View.VISIBLE else View.GONE)
            if (tall) {
                val late = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 4
                val day = if (night) Prefs.sum(Prefs.lastDays(c, 1, if (late) 1 else 0)) else t
                v.setImageViewBitmap(R.id.w_chart, chart(c, minW, day.hours, if (night) -1 else Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
                v.setTextViewText(R.id.w_rest, if (resting) "Resume Pause" else "Rest Pause")
                v.setTextColor(R.id.w_rest, if (resting) Ui.PAPER else Ui.PRIMARY)
                v.setInt(R.id.w_rest, "setBackgroundResource", if (resting) R.drawable.widget_btn_on else R.drawable.widget_btn)
                val rest = Intent(c, PauseWidget::class.java)
                rest.action = ACTION_REST
                v.setOnClickPendingIntent(
                    R.id.w_rest,
                    PendingIntent.getBroadcast(c, 8, rest, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                )
                v.setOnClickPendingIntent(R.id.w_more, activity(c, 2, 1))
                v.setOnClickPendingIntent(R.id.w_chart, activity(c, 2, 1))
            }
            v.setOnClickPendingIntent(R.id.widget_root, activity(c, 0, 0))
            if (!night) v.setOnClickPendingIntent(R.id.w_stats, activity(c, 2, 1))
            return v
        }
    }
}
