package com.pause.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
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
        private const val YOUTUBE = "com.google.android.youtube"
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
    private var pillLp: WindowManager.LayoutParams? = null // the pill's window position, changed while you drag it
    private var dragStartX = 0
    private var dragStartY = 0
    private var nudgeView: NudgeView? = null // only used by the overlay fallback of the stop screen
    private var askView: AskView? = null // "did you do what you came for?", after Done on the timer

    // The stop screen is a full-screen Activity (NudgeActivity), so Instagram is covered and pauses.
    private var nudgeLaunching = false // asked for, not on screen yet
    private var nudgeIsPreview = false
    private var nudgeArgs: NudgeArgs? = null
    private var ignoreOwnUntil = 0L // Pause's own screens open and close around now: not "you left Instagram"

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

    // For the stats
    private var fgPkg: String? = null // the app the running foreground stretch is in
    private var sessionStartWall = 0L // wall-clock time the check-in began
    private var sessionPkg: String? = null
    private var sessionNudges = 0 // stop screens shown during this check-in
    private var sessionIntent = Prefs.INTENT_NONE // your answer on the stop screen's Check-in tab, once given
    private var sessionKept = 0 // times you chose "Keep scrolling" during this check-in

    private val nudgeRunnable = Runnable {
        if (inTarget && sessionActive && !nudgeUp()) showNudge(false)
    }

    /** The full-screen stop screen did not open in time: the phone blocked it. Fall back to the overlay. */
    private val launchCheck = Runnable {
        if (nudgeLaunching) {
            nudgeLaunching = false
            Prefs.setNudgeBlocked(this, true)
            showNudgeOverlay()
        }
    }

    /** After "Keep scrolling": Instagram is back in front, so bring the pill and the clock back. */
    private val restoreRunnable = Runnable {
        if (inTarget && !nudgeUp() && askView == null) {
            if (sessionActive) {
                if (fgStart == 0L) startClock()
                showPill()
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
                scheduleNudge()
            } else if (gateView == null) {
                // The stop screen came up as soon as you opened the app (daily limit) and you chose to
                // carry on: now ask what you are here for.
                showGate(labelFor(targetPkg ?: ""))
            }
        }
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
                    stopYtWatch()
                    handler.removeCallbacks(resumeRunnable)
                    endLimbo()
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
        stopYtWatch()
        endLimbo()
        handler.removeCallbacksAndMessages(null)
        removeGate()
        removePill()
        removeAsk()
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
        if (event == null) return
        val type = event.eventType
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED || type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            onAppTouched(event) // only ever delivered while we are waiting to see if you are back (see "limbo")
            return
        }
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: ""

        // Our own screens can raise window events; they must not look like "you left Instagram".
        if (pkg == packageName && (overlaysShowing() || SystemClock.elapsedRealtime() < ignoreOwnUntil)) return
        if (isTransient(pkg, cls)) return

        sleepPendingPkg = null
        if (pkg == YOUTUBE && Prefs.guarded(this).contains(pkg) && Prefs.youtubeShortsOnly(this)) {
            // YouTube: only Shorts are guarded. Normal videos are left alone (see "YouTube: Shorts only").
            if (isFloating(event)) {
                stopYtWatch()
                if (inTarget && targetPkg == pkg) onLeave()
                return
            }
            if (inTarget && targetPkg != pkg) onLeave() // jumped here from another guarded app
            endLimbo()
            startYtWatch()
            return
        }
        stopYtWatch()
        if (Prefs.guarded(this).contains(pkg) && isFloating(event)) {
            // A floating / picture-in-picture window of a guarded app: leave it alone, and drop any check-in
            // that was running for the full-screen version.
            if (inTarget && targetPkg == pkg) onLeave()
            return
        }
        if (Prefs.guarded(this).contains(pkg)) {
            endLimbo()
            onEnter(pkg)
        } else {
            val wasIn = inTarget
            val was = targetPkg
            val hadGate = gateView != null
            val short = cls.substringAfterLast('.')
            val cause = if (short.isEmpty()) pkg else "$pkg · $short"
            if (wasIn) Prefs.setLastLeft(this, cause) // shown in the app, to spot wrong guesses
            onLeave()
            // Some window we did not recognise took the screen. If it was only a panel and you are still in
            // Instagram, no event will ever say so, so wait for a sign that you are back (see below).
            if (wasIn && was != null) startLimbo(was, cause, hadGate)
        }
    }

    // ---- "limbo": did you really leave? ---------------------------------------------------------
    //
    // Android sends no event when a panel (the notification shade, a side bar, a pop-up) closes and the app
    // underneath is simply in front again. So after any window we did not recognise takes the screen, Pause
    // tears the pill down (you may really have left) and then, for at most the "same task" time, also
    // listens for a tap or scroll inside the guarded app. A touch in Instagram proves you are still there:
    // the check-in carries on, with the time spent in the panel left out. Nothing is listened for outside
    // this short wait, and it ends the moment a touch, a screen-off or the time limit settles it.

    private var limboPkg: String? = null // the guarded app we think we left, while we wait
    private var limboCause = ""
    private var limboHadGate = false // the question screen was up when it began (already counted)
    private var gateAlreadyCounted = false
    private var listening = false
    private val limboEndRunnable = Runnable { endLimbo() }

    private fun startLimbo(pkg: String, cause: String, hadGate: Boolean) {
        limboPkg = pkg
        limboCause = cause
        limboHadGate = hadGate
        listenForTouches(true)
        handler.removeCallbacks(limboEndRunnable)
        handler.postDelayed(limboEndRunnable, Prefs.graceMin(this) * 60_000L)
    }

    private fun endLimbo() {
        if (limboPkg == null && !listening) return
        handler.removeCallbacks(limboEndRunnable)
        limboPkg = null
        listenForTouches(false)
    }

    /** Switches the extra "tap / scroll" events on or off. Only the event types change; the service still
     *  only looks at window sizes, never at what is inside a window. */
    private fun listenForTouches(on: Boolean) {
        if (listening == on) return
        try {
            val info = serviceInfo ?: return
            info.eventTypes = if (on) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_VIEW_SCROLLED or
                    AccessibilityEvent.TYPE_VIEW_CLICKED
            } else {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            }
            serviceInfo = info
            listening = on
        } catch (e: Exception) {
        }
    }

    /** A tap or scroll somewhere while we are in limbo. Inside a guarded app it means you never left. */
    private fun onAppTouched(event: AccessibilityEvent) {
        val waiting = limboPkg ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != waiting) return // a plain string compare: this runs for every tap while we wait
        if (isFloating(event)) return // a tap in a small floating window does not bring the check-in back
        Prefs.setLastLeft(this, "$limboCause (you were still in the app, so Pause carried on)")
        gateAlreadyCounted = limboHadGate
        endLimbo()
        onEnter(pkg)
        gateAlreadyCounted = false
    }

    // ---- YouTube: Shorts only -------------------------------------------------------------------
    //
    // Shorts and normal videos live in the same YouTube screen, so Android's "a window changed" event cannot
    // tell them apart. So while YouTube is in front (and only then) Pause looks, about every second, at the
    // NAMES of the screen's parts (never their text) for the big full-screen Shorts player. Found: Shorts, the
    // check-in runs. Gone for a few seconds: a normal video, nothing is shown and the clock pauses.
    // YouTube may rename these parts in an update; if so, Shorts will stop being noticed until Pause is updated.

    private var ytWatching = false
    private var ytMisses = 0

    private val ytRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!ytWatching) return
            ytCheck()
            if (ytWatching) handler.postDelayed(this, 1000)
        }
    }

    private fun startYtWatch() {
        if (ytWatching) return
        ytWatching = true
        ytMisses = 0
        handler.removeCallbacks(ytRunnable)
        handler.post(ytRunnable)
    }

    private fun stopYtWatch() {
        if (!ytWatching) return
        ytWatching = false
        handler.removeCallbacks(ytRunnable)
        if (inTarget && targetPkg == YOUTUBE) onLeave()
    }

    private fun ytCheck() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return
        val shorts = youtubeShortsOnScreen() ?: return // null: YouTube is not the app on screen right now
        if (shorts) {
            ytMisses = 0
            if (!(inTarget && targetPkg == YOUTUBE)) onEnter(YOUTUBE)
        } else if (inTarget && targetPkg == YOUTUBE) {
            ytMisses++
            if (ytMisses >= 3) { // a normal video, three looks in a row: not just a loading moment
                ytMisses = 0
                onLeave()
            }
        }
    }

    /** True if a full-screen Shorts player is showing in YouTube, false if a normal YouTube screen is, null if
     *  YouTube's window could not be found. Looks only at the names of the parts and their sizes. */
    private fun youtubeShortsOnScreen(): Boolean? {
        return try {
            var yt: AccessibilityNodeInfo? = null
            var h = 0
            var w = 0
            for (win in windows) {
                if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = win.root ?: continue
                if (root.packageName?.toString() == YOUTUBE) {
                    val r = Rect()
                    win.getBoundsInScreen(r)
                    h = r.height()
                    w = r.width()
                    yt = root
                    break
                }
                root.recycle()
            }
            val root = yt ?: return null
            val found = try {
                scanForShorts(root, w, h, IntArray(1))
            } finally {
                root.recycle()
            }
            found
        } catch (e: Exception) {
            null
        }
    }

    private fun scanForShorts(node: AccessibilityNodeInfo, winW: Int, winH: Int, budget: IntArray): Boolean {
        if (++budget[0] > 1500) return false
        val id = node.viewIdResourceName
        if (id != null && node.isVisibleToUser) {
            val l = id.lowercase()
            if (l.contains("reel") || l.contains("shorts")) {
                val r = Rect()
                node.getBoundsInScreen(r)
                // The Shorts player fills the screen. Small things with the same name (the row of Shorts on the
                // home feed, a Shorts button) are ignored.
                if (winH > 0 && r.height() * 100L >= winH * 60L && r.width() * 100L >= winW * 90L) return true
            }
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val hit = try {
                scanForShorts(c, winW, winH, budget)
            } finally {
                c.recycle()
            }
            if (hit) return true
        }
        return false
    }

    /**
     * True when the window this event came from is not a full-screen one: picture-in-picture, or smaller
     * than about 80% of the screen (a floating or pop-up window, split screen). Only the window's size is
     * looked at, never what is inside it. If Android gives no answer, it counts as full screen.
     */
    private fun isFloating(event: AccessibilityEvent): Boolean {
        if (!Prefs.skipFloating(this)) return false
        return try {
            val w = windows.firstOrNull { it.id == event.windowId } ?: return false
            if (Build.VERSION.SDK_INT >= 26 && w.isInPictureInPictureMode) return true
            val r = Rect()
            w.getBoundsInScreen(r)
            val dm = resources.displayMetrics
            r.width().toLong() * r.height().toLong() < (dm.widthPixels.toLong() * dm.heightPixels.toLong()) * 8L / 10L
        } catch (e: Exception) {
            false
        }
    }

    /** Called when "Rest Pause" is switched on or off. Switching it on ends any check-in that is running. */
    fun onRestChanged() {
        handler.post {
            if (Prefs.resting(this)) {
                endLimbo()
                if (inTarget) onLeave()
                endSession()
            }
        }
    }

    private fun overlaysShowing(): Boolean = gateView != null || pillView != null || askView != null || nudgeUp()

    /** True while the stop screen is on its way up, or on screen (as the Activity or as the fallback overlay). */
    private fun nudgeUp(): Boolean {
        if (nudgeView != null || nudgeLaunching) return true
        val a = NudgeActivity.current
        return a != null && !a.closing
    }

    private fun isTransient(pkg: String, cls: String = ""): Boolean {
        if (pkg == packageName) return false
        if (pkg in TRANSIENT_PKGS) return true
        // Some phones give the shade / control centre a package of their own. Its window class gives it away.
        if (looksLikeShade(cls) && !Prefs.guarded(this).contains(pkg)) return true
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

    private fun looksLikeShade(cls: String): Boolean {
        if (cls.isEmpty()) return false
        val l = cls.lowercase()
        return l.contains("notificationshade") || l.contains("notificationpanel") ||
            l.contains("statusbar") || l.contains("controlcenter") || l.contains("quicksettings") ||
            l.contains("qspanel") || l.contains("shadewindow")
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

        // Outside the guard hours you chose, Instagram simply opens. A check-in already running is left alone.
        if (!Prefs.guardActiveNow(this)) return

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
            // The question screen was already counted if it is only coming back after a panel covered it.
            val count = !gateAlreadyCounted
            gateAlreadyCounted = false
            if (limitReached(pkg)) {
                // Today's time in this app is already used up: the stop screen comes first, the question after.
                showNudge(false, atOpen = true)
            } else {
                showGate(labelFor(pkg), count)
            }
        }
    }

    // ---- daily limit ----------------------------------------------------------------------------

    private fun limitMs(): Long = Prefs.dailyLimitMin(this) * 60_000L

    /** Time in [pkg] today: what is banked in the stats plus the stretch that is still running. */
    private fun usedTodayMs(pkg: String): Long {
        var ms = Prefs.todayMsIn(this, pkg)
        if (fgStart != 0L && fgPkg == pkg) ms += SystemClock.elapsedRealtime() - fgStart
        return ms
    }

    /** True when a limit is set and today's time in [pkg] has reached it (1.5 s of slack for timer rounding). */
    private fun limitReached(pkg: String?): Boolean {
        val limit = limitMs()
        if (limit <= 0L || pkg == null) return false
        return usedTodayMs(pkg) + 1500L >= limit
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
        handler.removeCallbacks(restoreRunnable)
        removeGate()
        removePill()
        removeAsk()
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
        fgPkg = targetPkg
    }

    private fun pauseClock() {
        if (fgStart != 0L) {
            val delta = SystemClock.elapsedRealtime() - fgStart
            accumulatedMs += delta
            Prefs.statTime(this, delta, fgPkg)
            fgStart = 0L
        }
    }

    private fun fgTotalMs(): Long =
        accumulatedMs + if (fgStart != 0L) SystemClock.elapsedRealtime() - fgStart else 0L

    // ---- session flow -------------------------------------------------------------------------

    private fun showGate(app: String, count: Boolean = true) {
        if (gateView != null) return
        val chips = (Prefs.recentTasks(this) + DEFAULT_TASKS).distinctBy { it.lowercase() }.take(6)
        val v = GateView(
            this, app, Prefs.randomQuote(this).text, chips,
            onStart = { task -> startSession(task) },
            onBack = { cancelGate() }
        )
        gateView = v
        if (count) Prefs.statOpened(this)
        addOverlay(v, full = true, ime = true)
    }

    private fun startSession(task: String) {
        if (!inTarget) return
        removeGate()
        sessionActive = true
        sessionTask = task
        sessionIntent = Prefs.INTENT_NONE
        accumulatedMs = 0L
        nextNudgeAtMs = Prefs.firstMin(this) * 60_000L
        sessionStartWall = System.currentTimeMillis()
        sessionPkg = targetPkg
        sessionNudges = 0
        sessionKept = 0
        Prefs.statCheckIn(this)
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
        var delay = (nextNudgeAtMs - fgTotalMs()).coerceAtLeast(0L)
        // The daily limit can bring the stop screen forward. Once it has been reached it no longer does:
        // the repeat interval decides, so "Keep scrolling" is not answered by another stop screen at once.
        val pkg = targetPkg
        val limit = limitMs()
        if (limit > 0L && pkg != null) {
            val left = limit - usedTodayMs(pkg)
            if (left > 1500L && left < delay) delay = left
        }
        handler.postDelayed(nudgeRunnable, delay)
    }

    /**
     * [atOpen] is the stop screen that comes instead of the question screen, because today's daily limit for
     * this app was already used up when you opened it. There is no check-in yet, so it has no task.
     */
    private fun showNudge(preview: Boolean, atOpen: Boolean = false) {
        if (nudgeUp()) return
        val limitHit = !preview && (atOpen || limitReached(targetPkg))
        if (!preview) {
            if (!atOpen) {
                Prefs.statNudge(this)
                sessionNudges++
            }
            if (limitHit) Prefs.statLimit(this)
        }
        // The quote decides the song: each quote can have its own, or shuffle from your library.
        val quote = Prefs.randomQuote(this)
        val task = if (preview) "Find a movie to watch" else (sessionTask ?: "")
        val spent = if (preview) 4 * 60_000L else fgTotalMs()

        // The wait before "Keep scrolling": a fixed few seconds, growing with every time you have already
        // kept scrolling in this check-in, and never shorter than 10 s once the daily limit is used up.
        val base = if (Prefs.hardMode(this)) (if (preview) 3 else 8) else 0
        val grow = if (!preview && !atOpen && Prefs.growWait(this)) 6 * sessionKept else 0
        var hold = (base + grow).coerceAtMost(45)
        if (limitHit) hold = maxOf(hold, 10)
        val top = if (limitHit) {
            "Today's ${Prefs.dailyLimitMin(this)} min in ${labelFor(targetPkg ?: "")} are used up"
        } else {
            null
        }
        // "I'm done" asks whether you did what you came for. The preview shows it too (the answer is not kept).
        val facts = if (Prefs.showFacts(this)) stopFacts(atOpen, limitHit, spent) else emptyList<String>()
        val showStats = Prefs.showFacts(this)
        val week = if (showStats) weekFacts() else emptyList<String>()
        val song = Prefs.songFor(this, quote)
        // The Music tab: what is playing (nothing when music is switched off in the app).
        val songName: String? = if (Prefs.musicEnabled(this)) (song?.name ?: "The built-in calm loop") else null
        val args = NudgeArgs(task, quote.text, spent, hold, top, Prefs.askIntent(this) && task.isNotBlank(), facts, week, songName, sessionIntent, Prefs.todayAnswers(this))

        nudgeArgs = args
        nudgeIsPreview = preview
        MusicPlayer.start(this, song?.uri, parts = song?.parts ?: emptyList())
        if (!preview) removePill() // the pill would sit on top of the stop screen

        // Open the stop screen as a full screen of its own. Instagram is then covered, Android stops it,
        // and the reel pauses. If the phone refuses to open it from the background, launchCheck shows
        // the overlay version instead after a moment.
        nudgeLaunching = true
        ignoreOwnUntil = SystemClock.elapsedRealtime() + 2500
        val i = Intent(this, NudgeActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        i.putExtra(NudgeActivity.EXTRA_TASK, args.task)
        i.putExtra(NudgeActivity.EXTRA_QUOTE, args.quote)
        i.putExtra(NudgeActivity.EXTRA_SPENT, args.spent)
        i.putExtra(NudgeActivity.EXTRA_HOLD, args.hold)
        if (args.top != null) i.putExtra(NudgeActivity.EXTRA_TOP, args.top)
        i.putExtra(NudgeActivity.EXTRA_ASK, args.ask)
        i.putStringArrayListExtra(NudgeActivity.EXTRA_FACTS, ArrayList<String>(args.facts))
        i.putStringArrayListExtra(NudgeActivity.EXTRA_WEEK, ArrayList<String>(args.week))
        if (args.song != null) i.putExtra(NudgeActivity.EXTRA_SONG, args.song)
        i.putExtra(NudgeActivity.EXTRA_ANSWERED, args.answered)
        i.putExtra(NudgeActivity.EXTRA_PLOT_H, args.plot.map { it.first }.toFloatArray())
        i.putExtra(NudgeActivity.EXTRA_PLOT_A, args.plot.map { it.second }.toIntArray())
        try {
            startActivity(i)
            handler.removeCallbacks(launchCheck)
            handler.postDelayed(launchCheck, 1500)
        } catch (e: Exception) {
            nudgeLaunching = false
            Prefs.setNudgeBlocked(this, true)
            showNudgeOverlay()
        }
    }

    /** The stop screen's Week tab: the last 7 days in a few lines (nothing when there is nothing to say). */
    private fun weekFacts(): List<String> {
        val out = ArrayList<String>()
        val w = Prefs.sum(Prefs.lastDays(this, 7))
        if (w.ms >= 60_000L) {
            out.add("${Ui.duration(w.ms, true)}\tin guarded apps")
            out.add("${Ui.duration(w.ms / 7, true)}\ta day on average")
        }
        if (w.nudges > 0) {
            out.add("${w.nudges}\tstop screens")
            out.add("${w.closed}\tyou closed it")
            out.add("${w.kept}\tkept scrolling")
        }
        val answered = w.met + w.notMet
        if (answered > 0) out.add("${w.met}/$answered\tgot what you came for")
        val s = Prefs.streak(this)
        if (s[1] >= 2) {
            out.add("${s[0]}\tday streak now")
            out.add("${s[1]}\tbest streak")
        }
        return out
    }

    /**
     * A few lines about today for the stop screen, and only the ones that bear on this moment:
     *  - time today (against your daily limit if there is one; when the limit is what stopped you, the top line
     *    already says so, and without a limit only when today holds more than this one stretch),
     *  - how many of today's check-ins you got what you came for (not before the question screen: no task yet),
     *  - the streak "Keep scrolling" would end, or how often you have already kept scrolling.
     * Nothing relevant means no lines at all.
     */
    private fun stopFacts(atOpen: Boolean, limitHit: Boolean, spentMs: Long): List<String> {
        val out = ArrayList<String>()
        val t = Prefs.today(this)
        val pkg = targetPkg
        val where = if (pkg != null) labelFor(pkg) else "your guarded apps"
        val used = if (pkg != null) usedTodayMs(pkg) else t.ms
        val limit = Prefs.dailyLimitMin(this)

        if (!limitHit) {
            if (limit > 0) {
                if (used >= 60_000L) {
                    val frac = (used.toFloat() / (limit * 60_000L).toFloat()).coerceIn(0f, 1f)
                    out.add("${Ui.duration(used, true)}\tof $limit min in $where\t$frac")
                }
            } else if (used >= spentMs + 60_000L) {
                out.add("${Ui.duration(used, true)}\tin $where today")
            }
        }

        val answered = t.met + t.notMet
        if (!atOpen && answered > 0) out.add("${t.met}/$answered\tgot what you came for")

        val keptNow = if (sessionActive) sessionKept else 0
        val run = Prefs.streak(this)[0]
        if (keptNow >= 1) {
            out.add("$keptNow\tkept scrolling this check-in")
        } else if (t.kept == 0 && run >= 2) {
            out.add("$run\tday streak ends if you keep scrolling")
        } else if (t.kept >= 1) {
            out.add("${t.kept}\tkept scrolling today")
        }
        return out
    }

    /** The old way: a screen drawn over Instagram. It works everywhere but cannot pause the reel. */
    private fun showNudgeOverlay() {
        val args = nudgeArgs ?: return
        if (nudgeView != null) return
        val v = NudgeView(
            this, args.task, args.quote, args.spent, args.hold,
            statusBarHeight() + Ui.dp(this, 10),
            onClose = { answer -> onNudgeClose(answer) },
            onKeep = { onNudgeKeep() },
            topLine = args.top,
            askIntent = args.ask,
            facts = args.facts,
            week = args.week,
            song = args.song,
            answered = args.answered,
            plotHours = args.plot.map { it.first },
            plotAnswers = args.plot.map { it.second },
            onAnswer = { a -> onNudgeAnswered(a) }
        )
        nudgeView = v
        addOverlay(v, full = true)
    }

    /** "I'm done" on the stop screen (either kind). [answer] is the reply to "did you do what you came for?". */
    fun onNudgeClose(answer: Int = Prefs.INTENT_NONE) {
        if (nudgeIsPreview) removeNudge() else exitApp(Prefs.END_CLOSED, answer)
    }

    /** You answered the Check-in tab on the stop screen. Kept with this check-in and counted when it ends. */
    fun onNudgeAnswered(answer: Int) {
        if (nudgeIsPreview || !sessionActive) return
        if (answer == Prefs.INTENT_MET || answer == Prefs.INTENT_NOT) sessionIntent = answer
    }

    /** "Keep scrolling" on the stop screen (either kind). */
    fun onNudgeKeep() {
        if (nudgeIsPreview) removeNudge() else snooze()
    }

    /** True while a stop screen has been asked for. A screen that opens when none was asked for (you left
     *  Instagram a moment after it was requested) closes itself instead of sitting over your home screen. */
    fun nudgeWanted(): Boolean = nudgeLaunching || nudgeView != null

    /** The full-screen stop screen is now on screen. */
    fun onNudgeActivityUp() {
        nudgeLaunching = false
        handler.removeCallbacks(launchCheck)
        if (Prefs.nudgeBlocked(this)) Prefs.setNudgeBlocked(this, false)
        // It opened after all (slowly): drop the fallback overlay, keep the music going.
        val v = nudgeView
        if (v != null) {
            nudgeView = null
            removeOverlay(v)
        }
        // Instagram is covered, so the time on this screen is not time spent scrolling.
        if (!nudgeIsPreview) pauseClock()
    }

    /** The stop screen Activity was destroyed. [byUs] is true when this service asked it to close. */
    fun onNudgeActivityGone(byUs: Boolean) {
        if (byUs) return
        // Something else closed it. If you left the app, the "left" event cleans up; wait a moment for it,
        // and if you are still in Instagram, treat it as "Keep scrolling" so the session is not left
        // without a pill or a next nudge.
        MusicPlayer.stop()
        if (nudgeIsPreview) return
        nextNudgeAtMs = fgTotalMs() + Prefs.repeatMin(this) * 60_000L
        handler.removeCallbacks(restoreRunnable)
        handler.postDelayed(restoreRunnable, 700)
    }

    /** "Keep scrolling": close the stop screen, ask again after the repeat interval. */
    private fun snooze() {
        Prefs.statKept(this)
        sessionKept++
        nextNudgeAtMs = fgTotalMs() + Prefs.repeatMin(this) * 60_000L
        removeNudge()
        // Give Instagram a moment to come back to the front before the pill is drawn over it.
        handler.removeCallbacks(restoreRunnable)
        handler.postDelayed(restoreRunnable, 250)
    }

    /** "Never mind" on the gate screen. */
    private fun cancelGate() {
        Prefs.statTurnedBack(this) // no check-in happened: this is the question screen, before Start
        onLeave()
        goHome()
    }

    /**
     * "I'm done" on the stop screen ([how] = END_CLOSED), or "Done" on the pill (END_DONE). [answer] is what you
     * said to "did you do what you came for?" (Prefs.INTENT_*), which is saved with the check-in.
     */
    private fun exitApp(how: String, answer: Int = Prefs.INTENT_NONE) {
        // Ask for Home first and keep the stop screen up a moment longer, so Instagram never shows (and
        // never starts playing) in the gap between the stop screen closing and the home screen arriving.
        goHome()
        removeNudge(finishDelayMs = 600)
        onLeave() // banks the time spent
        endSession(how, answer)
    }

    /** "Done" on the timer: the check-in ends. (Whether you did what you came for is asked later, on Home.) */
    private fun onPillDone() {
        exitApp(Prefs.END_DONE)
    }

    private fun goHome() {
        suppressUntil = SystemClock.elapsedRealtime() + 1200
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /** Ends the check-in. [how] says why; "left" is the default (you went away and the grace time ran out). */
    private fun endSession(how: String = Prefs.END_LEFT, answer: Int = Prefs.INTENT_NONE) {
        if (sessionActive) {
            val result = if (answer != Prefs.INTENT_NONE) answer else sessionIntent
            Prefs.statEnded(this, how)
            if (result != Prefs.INTENT_NONE) Prefs.statIntent(this, result)
            Prefs.logVisit(
                this,
                Visit(
                    sessionStartWall, sessionTask ?: "", sessionPkg ?: "", fgTotalMs(),
                    sessionNudges, sessionKept, how, result
                )
            )
        }
        sessionActive = false
        sessionTask = null
        sessionIntent = Prefs.INTENT_NONE
        accumulatedMs = 0L
        fgStart = 0L
        nextNudgeAtMs = 0L
        handler.removeCallbacks(nudgeRunnable)
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(restoreRunnable)
        removeGate()
        removePill()
        removeAsk()
        removeNudge()
    }

    /** Called from the app's "Preview the stop screen" button. Uses the same launch path as the real one. */
    fun previewNudge() {
        handler.post { showNudge(true) }
    }

    // ---- overlays -----------------------------------------------------------------------------

    private fun showPill() {
        if (pillView != null) return
        val maxLabel = (resources.displayMetrics.widthPixels * 0.46f).toInt()
        val v = PillView(
            this, maxLabel,
            onDone = { onPillDone() },
            onDragStart = { pillDragStart() },
            onDragBy = { dx, dy -> pillDragBy(dx, dy) },
            onDragEnd = { pillDragEnd() }
        )
        pillView = v
        v.setInfo(sessionTask ?: "", fgTotalMs())
        pillLp = addOverlay(v, full = false, x = Prefs.pillX(this), y = Prefs.pillY(this))
        // A longer task makes a wider pill than the one the position was saved with: pull it back on screen.
        v.post { pillMove(pillLp?.x ?: 0, pillLp?.y ?: 0) }
    }

    // ---- dragging the pill --------------------------------------------------------------------

    private fun pillDragStart() {
        val lp = pillLp ?: return
        dragStartX = lp.x
        dragStartY = lp.y
    }

    private fun pillDragBy(dx: Int, dy: Int) {
        pillMove(dragStartX + dx, dragStartY + dy)
    }

    private fun pillDragEnd() {
        val lp = pillLp ?: return
        Prefs.setPill(this, lp.x, lp.y)
    }

    /** Puts the pill at x (from the screen's centre) and y (from the top), kept fully on screen. */
    private fun pillMove(x: Int, y: Int) {
        val lp = pillLp ?: return
        val v = pillView ?: return
        val m = resources.displayMetrics
        val edge = Ui.dp(this, 8)
        val maxX = ((m.widthPixels - v.width) / 2 - edge).coerceAtLeast(0)
        val maxY = (m.heightPixels - v.height - edge).coerceAtLeast(0)
        lp.x = x.coerceIn(-maxX, maxX)
        lp.y = y.coerceIn(0, maxY)
        try {
            wm.updateViewLayout(v, lp)
        } catch (e: Exception) {
        }
    }

    private fun addOverlay(
        v: View, full: Boolean, ime: Boolean = false, x: Int = 0, y: Int = -1
    ): WindowManager.LayoutParams {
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
            lp.x = x
            lp.y = if (y >= 0) y else statusBarHeight() + Ui.dp(this, 6)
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
        return lp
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
        pillLp = null
        removeOverlay(v)
    }

    private fun removeAsk() {
        val v = askView
        askView = null
        removeOverlay(v)
    }

    /**
     * Closes the stop screen, whichever kind is up (Activity, fallback overlay, or still launching), and
     * stops the music. [finishDelayMs] keeps the Activity up a little longer (used when going Home).
     */
    private fun removeNudge(finishDelayMs: Long = 0L) {
        var had = false
        if (nudgeLaunching) {
            nudgeLaunching = false
            had = true
        }
        handler.removeCallbacks(launchCheck)

        val v = nudgeView
        nudgeView = null
        if (v != null) {
            removeOverlay(v)
            had = true
        }

        val a = NudgeActivity.current
        if (a != null && !a.closing) {
            a.closing = true
            if (finishDelayMs > 0L) handler.postDelayed({ a.dismiss() }, finishDelayMs) else a.dismiss()
            had = true
        }

        if (had) {
            ignoreOwnUntil = SystemClock.elapsedRealtime() + 1500
            MusicPlayer.stop()
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else Ui.dp(this, 28)
    }
}

/** What the stop screen shows. Kept so the overlay fallback can show the same thing. */
private class NudgeArgs(
    val task: String, val quote: String, val spent: Long, val hold: Int,
    val top: String? = null, val ask: Boolean = false, val facts: List<String> = emptyList(),
    val week: List<String> = emptyList(), val song: String? = null,
    val answered: Int = 0, val plot: List<Pair<Float, Int>> = emptyList()
)
