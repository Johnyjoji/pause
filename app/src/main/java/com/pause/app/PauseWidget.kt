package com.pause.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/**
 * The home-screen widget: today's time in your guarded apps, check-ins and your streak. It is redrawn when a
 * number changes (and by Android about every half hour), never on a timer of its own. With no widget on the
 * home screen, refresh() finds nothing to do and returns at once.
 */
class PauseWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = build(context)
        for (id in ids) manager.updateAppWidget(id, views)
    }

    companion object {
        /** Redraws every Pause widget on the home screen. Safe to call often; does nothing if there are none. */
        fun refresh(c: Context) {
            try {
                val app = c.applicationContext
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, PauseWidget::class.java))
                if (ids.isEmpty()) return
                val views = build(app)
                for (id in ids) manager.updateAppWidget(id, views)
            } catch (e: Exception) {
            }
        }

        private fun build(c: Context): RemoteViews {
            val t = Prefs.today(c)
            val streak = Prefs.streak(c)[0]
            val v = RemoteViews(c.packageName, R.layout.widget_pause)

            val night = Reflection.isNight()
            v.setImageViewResource(R.id.w_mascot, if (night) R.drawable.mascot_night else R.drawable.mascot_day)
            v.setTextViewText(R.id.w_head, if (night) "PAUSE  ·  TONIGHT" else "PAUSE  ·  TODAY")
            v.setViewVisibility(R.id.w_stats, if (night) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.w_note, if (night) View.VISIBLE else View.GONE)
            if (night) {
                // After 9 pm the widget turns into the day's reflection.
                val (ms, caption, tomorrow) = Reflection.lines(c)
                v.setTextViewText(R.id.w_time, Ui.duration(ms, true))
                v.setTextViewText(R.id.w_caption, caption)
                v.setTextViewText(R.id.w_note, tomorrow)
            } else {
                v.setTextViewText(R.id.w_time, Ui.duration(t.ms, true))
                v.setTextViewText(R.id.w_caption, "in your guarded apps today")
            }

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

            val open = Intent(c, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            v.setOnClickPendingIntent(R.id.widget_root, pi)
            return v
        }
    }
}
