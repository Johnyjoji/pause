package com.pause.app

import android.content.Context
import java.util.Calendar

/** The night-time reflection as two short lines, for the home-screen widget. */
object Reflection {

    /** True from 9 pm until 4 am, the same hours as "Tonight's reflection" in the app. */
    fun isNight(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour !in 4..20
    }

    private fun hourName(h: Int): String {
        val hh = if (h % 12 == 0) 12 else h % 12
        return "$hh ${if (h < 12) "am" else "pm"}"
    }

    /** Returns (time in guarded apps that day, a caption for it, one thing for tomorrow). After midnight it still talks about the day that just ended. */
    fun lines(c: Context): Triple<Long, String, String> {
        val late = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 4
        val day = Prefs.sum(Prefs.lastDays(c, 1, if (late) 1 else 0))
        val before = Prefs.sum(Prefs.lastDays(c, 1, if (late) 2 else 1))

        val lead = if (day.ms < 30_000L && day.checkIns == 0) {
            "a quiet day: you hardly touched your guarded apps"
        } else {
            val diff = day.ms - before.ms
            val cmp = when {
                before.ms <= 0L -> ""
                Math.abs(diff) < 30_000L -> ", about the same as the day before"
                diff < 0L -> ", ${Ui.duration(-diff, true)} less than the day before"
                else -> ", ${Ui.duration(diff, true)} more than the day before"
            }
            "in your guarded apps$cmp"
        }

        var busiest = 0
        for (k in 1 until 24) if (day.hours[k] > day.hours[busiest]) busiest = k
        val busy = day.hours[busiest] >= 5 * 60_000L
        val tomorrow = when {
            day.kept == 0 && day.checkIns > 0 -> "Tomorrow: do it again."
            day.kept > 0 && busy -> "Tomorrow: at ${hourName(busiest)}, tap “I'm done” the first time."
            day.kept > 0 -> "Tomorrow: tap “I'm done” the first time the stop screen comes."
            else -> "Tomorrow: nothing to fix. Keep it that way."
        }
        return Triple(day.ms, lead, tomorrow)
    }
}
