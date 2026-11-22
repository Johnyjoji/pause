package com.pause.app

import android.app.Activity
import android.os.Bundle

/**
 * The stop screen, as a real full-screen Activity.
 *
 * Why not an overlay: an overlay is only drawn on top of Instagram. Instagram is still the app in front
 * of the system, so it keeps playing the reel's sound underneath your music. A full-screen Activity
 * covers Instagram completely, so Android stops it (onPause/onStop) and the reel pauses by itself.
 * "Keep scrolling" closes this screen and Instagram is right back where you left it.
 *
 * It only draws the screen. The music, the timers and the decisions stay in PauseService.
 */
class NudgeActivity : Activity() {

    companion object {
        const val EXTRA_TASK = "task"
        const val EXTRA_QUOTE = "quote"
        const val EXTRA_SPENT = "spent"
        const val EXTRA_HOLD = "hold"
        const val EXTRA_TOP = "top"
        const val EXTRA_ASK = "ask"
        const val EXTRA_FACTS = "facts"
        const val EXTRA_WEEK = "week"
        const val EXTRA_SONG = "song"
        const val EXTRA_ANSWERED = "answered"
        const val EXTRA_PLOT_H = "plot_h"
        const val EXTRA_PLOT_A = "plot_a"

        /** The one open stop screen, if any. */
        @Volatile
        var current: NudgeActivity? = null
    }

    /** Set by the service when it has asked this screen to close, so it is not counted as still showing. */
    @Volatile
    var closing = false

    private var nudgeView: NudgeView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val svc = PauseService.instance
        if (svc == null || !svc.nudgeWanted()) {
            // The guard is not running, or it no longer wants this screen (you already left Instagram).
            // Nothing would close it, so don't open it.
            finish()
            return
        }
        current = this

        val i = intent
        val view = NudgeView(
            this,
            i.getStringExtra(EXTRA_TASK) ?: "",
            i.getStringExtra(EXTRA_QUOTE) ?: "",
            i.getLongExtra(EXTRA_SPENT, 0L),
            i.getIntExtra(EXTRA_HOLD, 0),
            Ui.dp(this, 16),
            onClose = { answer -> choose(true, answer) },
            onKeep = { choose(false) },
            topLine = i.getStringExtra(EXTRA_TOP),
            askIntent = i.getBooleanExtra(EXTRA_ASK, false),
            facts = i.getStringArrayListExtra(EXTRA_FACTS) ?: ArrayList<String>(),
            week = i.getStringArrayListExtra(EXTRA_WEEK) ?: ArrayList<String>(),
            song = i.getStringExtra(EXTRA_SONG),
            answered = i.getIntExtra(EXTRA_ANSWERED, 0),
            plotHours = (i.getFloatArrayExtra(EXTRA_PLOT_H) ?: FloatArray(0)).toList(),
            plotAnswers = (i.getIntArrayExtra(EXTRA_PLOT_A) ?: IntArray(0)).toList(),
            onAnswer = { a -> PauseService.instance?.onNudgeAnswered(a) }
        )
        nudgeView = view
        setContentView(view)
        svc.onNudgeActivityUp()
    }

    /** [answer] is the reply to "did you do what you came for?" (Prefs.INTENT_*), only meaningful when closing. */
    private fun choose(close: Boolean, answer: Int = Prefs.INTENT_NONE) {
        val s = PauseService.instance
        if (s == null) {
            finish()
        } else if (close) {
            s.onNudgeClose(answer)
        } else {
            s.onNudgeKeep()
        }
    }

    @Deprecated("Back means 'close it', the same as on the overlay version.")
    override fun onBackPressed() {
        if (nudgeView?.handleBack() == true) return // an open music player closes first
        choose(true)
    }

    /** Called by the service. Closes the screen without any animation. */
    fun dismiss() {
        closing = true
        if (!isFinishing) finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        if (current === this) {
            current = null
            PauseService.instance?.onNudgeActivityGone(closing)
        }
        super.onDestroy()
    }
}
