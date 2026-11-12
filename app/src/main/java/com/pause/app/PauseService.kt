package com.pause.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

/**
 * The brain of Pause. Battery notes:
 *  - It is purely event driven. The only event it listens to is "a window changed", which fires a
 *    handful of times when you switch apps. No polling loop, no foreground notification, no wakelocks.
 *  - While Instagram is closed or the screen is off nothing is scheduled at all.
 *  - While Instagram is open it has one 1-second UI tick (just the small timer pill) plus one
 *    one-shot timer for the next nudge.
 *  - The overlays use TYPE_ACCESSIBILITY_OVERLAY, so no "draw over other apps" permission is needed.
 */
class PauseService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: PauseService? = null

        /** Windows that appear on top of apps without meaning you left them. */
        private val TRANSIENT_PKGS = setOf(
            "com.android.systemui",
            "android",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.intentresolver",
            "com.google.android.gms"
        )

        private val DEFAULT_TASKS = listOf(
            "Reply to a message",
            "Find a movie to watch",
            "Check one profile",
            "Post a story",
            "Look something up"
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var receiverRegistered = false

    private var gateView: GateView? = null
    private var pillView: PillView? = null
    private var nudgeView: NudgeView? = null

    // Which app is on screen
    private var inTarget = false
    private var targetPkg: String? = null
    private var sleepPendingPkg: String? = null // guarded app that was open when the screen turned off / is locked
    private var suppressUntil = 0L // ignore stale "app opened" events right after we send you Home
    private var imePkgs: Set<String> = emptySet()

    // Apps you can actually open (launcher icon) plus home screens. Anything else that takes a window,
    // such as the volume panel, the shade, a pop-up or an edge panel, is drawn over the app and does
    // not mean you left it.
    private var realApps: Set<String> = emptySet()
    private val notApps = HashSet<String>()

    // The current "I'm here to ..." session
    private var sessionActive = false
    private var sessionTask: String? = null
    private var accumulatedMs = 0L // foreground time already banked
    private var fgStart = 0L // elapsedRealtime when the current foreground stretch began, 0 if not in it
    private var nextNudgeAtMs = 0L // in "foreground time", not wall-clock time
    private var leftAt = 0L // elapsedRealtime when the guarded app was last left

    private val nudgeRunnable = Runnable {
        if (inTarget && sessionActive && nudgeView == null) showNudge(false)
    }

    private val resumeRunnable = Runnable { resumePending() }

    private val tickRunnable: Runnable = object : Runnable {
        override fun run() {
            val p = pillView
            if (p != null && fgStart != 0L) {
                p.setInfo(sessionTask ?: "", fgTotalMs())
                handler.postDelayed(this, 1000)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    handler.removeCallbacks(resumeRunnable)
                    if (inTarget) sleepPendingPkg = targetPkg
                    onLeave()
                }
                Intent.ACTION_SCREEN_ON -> handler.postDelayed(resumeRunnable, 900)
                Intent.ACTION_USER_PRESENT -> resumePending()
            }
        }
    }

    // ---- lifecycle ----------------------------------------------------------------------------

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Prefs.setGuardSeen(this, true)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        refreshIme()
        refreshRealApps()
        if (!receiverRegistered) {
            val f = IntentFilter()
            f.addAction(Intent.ACTION_SCREEN_OFF)
            f.addAction(Intent.ACTION_SCREEN_ON)
            f.addAction(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, f)
            }
            receiverRegistered = true
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        // Only runs when the guard is switched off properly, not when the process is killed.
        Prefs.setGuardWasOn(this, false)
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        removeGate()
        removePill()
        removeNudge()
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (e: Exception) {
            }
            receiverRegistered = false
        }
        if (instance === this) instance = null
    }

    // ---- events -------------------------------------------------------------------------------

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Our own overlays can raise window events; they must not look like "you left Instagram".
        if (pkg == packageName && overlaysShowing()) return
        if (isTransient(pkg)) return

        sleepPendingPkg = null
        if (Prefs.guarded(this).contains(pkg)) {
            onEnter(pkg)
        } else {
            if (inTarget) Prefs.setLastLeft(this, pkg) // shown in the app, to spot wrong guesses
            onLeave()
        }
    }

    private fun overlaysShowing(): Boolean = gateView != null || pillView != null || nudgeView != null

    private fun isTransient(pkg: String): Boolean {
        if (pkg == packageName) return false
        if (pkg in TRANSIENT_PKGS) return true
        if (pkg in imePkgs) return true
        val l = pkg.lowercase()
        if (l.contains("inputmethod") || l.contains("keyboard") || l.contains("systemui")) return true
        // While our screens are up, make sure an unknown package isn't just the on-screen keyboard.
        if (overlaysShowing()) {
            refreshIme()
            if (pkg in imePkgs) return true
        }
        // Only a real app or the home screen counts as leaving. The volume panel (a separate window on
        // many phones), pop-ups and edge panels are not launchable apps, so they are ignored. If the
        // list of apps could not be read at all, fall back to the rules above.
        if (realApps.isNotEmpty() && !isRealApp(pkg)) return true
        return false
    }

    private fun refreshRealApps() {
        try {
            val out = HashSet<String>()
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            for (r in packageManager.queryIntentActivities(launcher, 0)) out.add(r.activityInfo.packageName)
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (r in packageManager.queryIntentActivities(home, 0)) out.add(r.activityInfo.packageName)
            realApps = out
        } catch (e: Exception) {
        }
    }

    private fun isRealApp(pkg: String): Boolean {
        if (pkg in realApps) return true
        if (pkg in notApps) return false
        // Not seen before: it may be an app installed since the last scan, so look once more.
        refreshRealApps()
        if (pkg in realApps) return true
        notApps.add(pkg)
        return false
    }

    private fun refreshIme() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imePkgs = imm.enabledInputMethodList.map { it.packageName }.toSet()
        } catch (e: Exception) {
        }
    }

    private fun onEnter(pkg: String) {
        if (SystemClock.elapsedRealtime() < suppressUntil) return
        if (inTarget && pkg == targetPkg) return

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive || km.isKeyguardLocked) {
            // Screen is off or still locked: wait until the phone is actually unlocked.
            sleepPendingPkg = pkg
            return
        }

        if (inTarget) onLeave() // jumped from one guarded app straight to another

        inTarget = true
        targetPkg = pkg

        val away = SystemClock.elapsedRealtime() - leftAt
        if (sessionActive && away <= Prefs.graceMin(this) * 60_000L) {
            resumeSession()
        } else {
            endSession()
            showGate(labelFor(pkg))
        }
    }

    private fun onLeave() {
        if (inTarget) {
            inTarget = false
            targetPkg = null
            leftAt = SystemClock.elapsedRealtime()
            pauseClock()
        }
        handler.removeCallbacks(nudgeRunnable)
        handler.removeCallbacks(tickRunnable)
        removeGate()
        removePill()
        removeNudge()
    }

    private fun resumePending() {
        val p = sleepPendingPkg ?: return
        sleepPendingPkg = null
        onEnter(p)
    }

    private fun labelFor(pkg: String): String = Prefs.APPS.firstOrNull { it.first == pkg }?.second ?: "this app"

    // ---- session clock ------------------------------------------------------------------------

    private fun startClock() {
        fgStart = SystemClock.elapsedRealtime()
    }

    private fun pauseClock() {
        if (fgStart != 0L) {
            val delta = SystemClock.elapsedRealtime() - fgStart
            accumulatedMs += delta
            Prefs.addMs(this, delta)
            fgStart = 0L
        }
    }

    private fun fgTotalMs(): Long =
        accumulatedMs + if (fgStart != 0L) SystemClock.elapsedRealtime() - fgStart else 0L

    // ---- session flow -------------------------------------------------------------------------

    private fun showGate(app: String) {
        if (gateView != null) return
        val chips = (Prefs.recentTasks(this) + DEFAULT_TASKS).distinctBy { it.lowercase() }.take(6)
        val v = GateView(
            this, app, Prefs.randomQuote(this).text, chips,
            onStart = { task -> startSession(task) },
            onBack = { cancelGate() }
        )
        gateView = v
        addOverlay(v, full = true, ime = true)
    }

    private fun startSession(task: String) {
        if (!inTarget) return
        removeGate()
        sessionActive = true
        sessionTask = task
        accumulatedMs = 0L
        nextNudgeAtMs = Prefs.firstMin(this) * 60_000L
        Prefs.addSession(this)
        Prefs.addRecent(this, task)
        resumeSession()
    }

    private fun resumeSession() {
        startClock()
        showPill()
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
        scheduleNudge()
    }

    private fun scheduleNudge() {
        handler.removeCallbacks(nudgeRunnable)
        val delay = (nextNudgeAtMs - fgTotalMs()).coerceAtLeast(0L)
        handler.postDelayed(nudgeRunnable, delay)
    }

    private fun showNudge(preview: Boolean) {
        if (nudgeView != null) return
        // The quote decides the song: each quote can have its own, or shuffle from your library.
        val quote = Prefs.randomQuote(this)
        MusicPlayer.start(this, Prefs.songUriFor(this, quote))
        val task = if (preview) "Find a movie to watch" else (sessionTask ?: "something that matters")
        val spent = if (preview) 4 * 60_000L else fgTotalMs()
        val hold = if (Prefs.hardMode(this)) (if (preview) 3 else 8) else 0
        val v = NudgeView(
            this, task, quote.text, spent, hold,
            onClose = { if (preview) removeNudge() else exitApp() },
            onKeep = { if (preview) removeNudge() else snooze() }
        )
        nudgeView = v
        addOverlay(v, full = true)
    }

    /** "Keep scrolling": hide the nudge, ask again after the repeat interval. */
    private fun snooze() {
        nextNudgeAtMs = fgTotalMs() + Prefs.repeatMin(this) * 60_000L
        removeNudge()
        scheduleNudge()
    }

    /** "Never mind" on the gate screen. */
    private fun cancelGate() {
        Prefs.addExit(this)
        onLeave()
        goHome()
    }

    /** "Close it" on the nudge, or "Done" on the pill. */
    private fun exitApp() {
        Prefs.addExit(this)
        onLeave() // banks the time spent
        endSession()
        goHome()
    }

    private fun goHome() {
        suppressUntil = SystemClock.elapsedRealtime() + 1200
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun endSession() {
        sessionActive = false
        sessionTask = null
        accumulatedMs = 0L
        fgStart = 0L
        nextNudgeAtMs = 0L
        handler.removeCallbacks(nudgeRunnable)
        handler.removeCallbacks(tickRunnable)
        removeGate()
        removePill()
        removeNudge()
    }

    /** Called from the app's "Preview the nudge" button. */
    fun previewNudge() {
        handler.post { showNudge(true) }
    }

    // ---- overlays -----------------------------------------------------------------------------

    private fun showPill() {
        if (pillView != null) return
        val maxLabel = (resources.displayMetrics.widthPixels * 0.46f).toInt()
        val v = PillView(this, maxLabel) { exitApp() }
        pillView = v
        v.setInfo(sessionTask ?: "", fgTotalMs())
        addOverlay(v, full = false)
    }

    private fun addOverlay(v: View, full: Boolean, ime: Boolean = false) {
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val flags = if (full) {
            base // focusable + modal: swallows touches so you can't scroll underneath
        } else {
            base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL // touches outside the pill reach the app
        }
        val size = if (full) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        if (!full) {
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            lp.y = statusBarHeight() + Ui.dp(this, 6)
        }
        if (ime) {
            lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        try {
            wm.addView(v, lp)
        } catch (e: Exception) {
        }
    }

    private fun removeOverlay(v: View?) {
        if (v == null) return
        try {
            wm.removeViewImmediate(v)
        } catch (e: Exception) {
        }
    }

    private fun removeGate() {
        val v = gateView
        gateView = null
        removeOverlay(v)
    }

    private fun removePill() {
        val v = pillView
        pillView = null
        removeOverlay(v)
    }

    private fun removeNudge() {
        val v = nudgeView
        nudgeView = null
        if (v != null) {
            removeOverlay(v)
            MusicPlayer.stop()
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else Ui.dp(this, 28)
    }
}
