package com.pause.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A line you want to read when it's time to stop. [song] is null (shuffle), Prefs.SONG_BUILTIN, or a Song id. */
data class Quote(val text: String, val song: String? = null)

/** A stretch of a song to play, in milliseconds from the start of the file. */
data class Part(val startMs: Long, val endMs: Long)

/**
 * A song from your phone. [uri] is kept readable with a persistable permission. [parts] are the stretches
 * to play, in order; empty means the whole song.
 */
data class Song(val id: String, val uri: String, val name: String, val parts: List<Part> = emptyList())

/**
 * One day's numbers. Every outcome has its own counter, so nothing is counted twice:
 *  - [opened]     the question screen was shown (you opened a guarded app)
 *  - [checkIns]   you typed a task and tapped Start
 *  - [turnedBack] you tapped "Never mind" on the question screen (so no check-in happened)
 *  - [nudges]     the stop screen came up during a check-in (the preview does not count)
 *  - [kept]       "Keep scrolling" on the stop screen
 *  - [closed]     "Close it" on the stop screen
 *  - [done]       "Done" on the timer pill
 *  - [left]       the check-in ended because you simply left the app
 *  - [limits]     the stop screen came up because your daily limit for an app was used up
 *                 (while checked in, or straight away when you opened the app)
 *  - [met]        you said "Yes" to "Did you do what you came for?" when a check-in ended
 *  - [notMet]     you said "Not quite" to it (a check-in you skipped the question for, or left, is in neither)
 * [ms] is the time spent inside guarded apps; [hours] splits it by hour of the day, [apps] by app.
 */
class DayStats {
    var opened = 0
    var checkIns = 0
    var turnedBack = 0
    var nudges = 0
    var kept = 0
    var closed = 0
    var done = 0
    var left = 0
    var limits = 0
    var met = 0
    var notMet = 0
    var ms = 0L
    val hours = LongArray(24)
    val apps = HashMap<String, Long>()

    fun add(o: DayStats) {
        opened += o.opened
        checkIns += o.checkIns
        turnedBack += o.turnedBack
        nudges += o.nudges
        kept += o.kept
        closed += o.closed
        done += o.done
        left += o.left
        limits += o.limits
        met += o.met
        notMet += o.notMet
        ms += o.ms
        for (i in 0 until 24) hours[i] += o.hours[i]
        for ((k, v) in o.apps) apps[k] = (apps[k] ?: 0L) + v
    }
}

/**
 * One finished check-in, for the "Recent check-ins" list. [end] is Prefs.END_DONE, END_CLOSED or END_LEFT.
 * [intent] is your answer to "Did you do what you came for?": Prefs.INTENT_MET, INTENT_NOT, or INTENT_NONE
 * (not asked, skipped, or you simply left the app).
 */
data class Visit(
    val at: Long, val task: String, val app: String, val ms: Long,
    val nudges: Int, val kept: Int, val end: String, val intent: Int = 0
)

/** All settings + stats. Plain SharedPreferences, read on demand (no listeners, no polling). */
object Prefs {
    const val INSTAGRAM = "com.instagram.android"

    /** Quote.song value meaning "the built-in calm loop". */
    const val SONG_BUILTIN = "builtin"

    /** Apps Pause can guard: package name to label. Instagram is on by default. */
    val APPS: List<Pair<String, String>> = listOf(
        "com.instagram.android" to "Instagram",
        "com.instagram.lite" to "Instagram Lite",
        "com.google.android.youtube" to "YouTube",
        "com.facebook.katana" to "Facebook",
        "com.snapchat.android" to "Snapchat",
        "com.twitter.android" to "X (Twitter)",
        "com.reddit.frontpage" to "Reddit"
    )

    val DEFAULT_QUOTES: List<Quote> = listOf(
        "Your future self is watching. Make them proud.",
        "You came here for one thing. Do it, then leave.",
        "Every scroll is a tiny vote against the life you want.",
        "The feed has no end. Your day does.",
        "Be where your hands are.",
        "Nobody ever looked back and wished for more scrolling.",
        "Attention is the most valuable thing you own. Spend it on purpose.",
        "You can scroll later. You can't get this hour back.",
        "Close it. Breathe. Go do the thing.",
        "Boredom is the doorway to your best ideas.",
        "Done is better than distracted.",
        "Discipline is choosing what you want most over what you want now.",
        // quieter, sadder ones: about the time that does not come back
        "One day you will miss these ordinary days. Don't spend them looking at a screen.",
        "Somewhere, someone you love is waiting for you to look up.",
        "Your parents are getting older while you scroll.",
        "In ten years you won't remember a single video from this week. You'll remember who you were with.",
        "You'll forget what you watched tonight. You won't get the night back.",
        "The years go fast. Scrolling just makes them go faster.",
        "You are not tired. You are avoiding the life you meant to start.",
        "The version of you with big plans is still waiting. They have been waiting a long time.",
        "Your phone remembers everything you watched. You won't.",
        "Someone is hoping you'll call. You're watching strangers instead.",
        "The feed won't hold you when the night gets quiet. People will.",
        "At the end, nobody asks for their screen time report.",
        "Tomorrow is not a plan. It's a place you keep sending the things you'll never do.",
        // a few lines from films
        "What we do in life echoes in eternity. — Gladiator",
        "Get busy living, or get busy dying. — The Shawshank Redemption",
        "Carpe diem. Seize the day, boys. Make your lives extraordinary. — Dead Poets Society",
        "The things you own end up owning you. — Fight Club",
        "We used to look up at the sky and wonder at our place in the stars. Now we just look down. — Interstellar",
        "Make it count. Make each day count. — Titanic"
    ).map { Quote(it) }

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("pause_prefs", Context.MODE_PRIVATE)

    // ---- remembers that the guard has been switched on at least once -----------------------------
    // Lets the app say "Android switched the guard off" instead of the first-time "needs permission".
    fun guardSeen(c: Context): Boolean = sp(c).getBoolean("guard_seen", false)
    fun setGuardSeen(c: Context, v: Boolean) = sp(c).edit().putBoolean("guard_seen", v).apply()

    // ---- guarded apps -------------------------------------------------------------------------
    fun guarded(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("guarded", setOf(INSTAGRAM)) ?: setOf(INSTAGRAM))

    fun setGuarded(c: Context, s: Set<String>) {
        sp(c).edit().putStringSet("guarded", HashSet(s)).apply()
    }

    // ---- guard health -------------------------------------------------------------------------
    /** True while the accessibility service is connected; cleared when you switch it off yourself. If it is
     *  true but the guard shows as off, the phone's task cleaner killed it. */
    fun guardWasOn(c: Context): Boolean = sp(c).getBoolean("guard_was_on", false)
    fun setGuardWasOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("guard_was_on", v).apply()

    /** The last window that made Pause think you had left a guarded app. Shown at the bottom of the app so a
     *  wrong guess (a volume panel, a pop-up) can be spotted and fixed. */
    fun lastLeft(c: Context): String? = sp(c).getString("last_left", null)
    fun setLastLeft(c: Context, pkg: String) = sp(c).edit().putString("last_left", pkg).apply()

    /** True if the last try to open the full-screen stop screen from the background was blocked by the phone
     *  (Pause then shows the overlay version, which cannot pause Instagram). Cleared when one opens. */
    fun nudgeBlocked(c: Context): Boolean = sp(c).getBoolean("nudge_blocked", false)
    fun setNudgeBlocked(c: Context, v: Boolean) = sp(c).edit().putBoolean("nudge_blocked", v).apply()

    // ---- where you put the timer pill -----------------------------------------------------------
    /** Pixels right (+) or left (-) of the screen's centre. */
    fun pillX(c: Context): Int = sp(c).getInt("pill_x", 0)

    /** Pixels from the top of the screen, or -1 for the default spot just under the status bar. */
    fun pillY(c: Context): Int = sp(c).getInt("pill_y", -1)

    fun setPill(c: Context, x: Int, y: Int) = sp(c).edit().putInt("pill_x", x).putInt("pill_y", y).apply()
    fun resetPill(c: Context) = sp(c).edit().remove("pill_x").remove("pill_y").apply()

    // ---- quotes -------------------------------------------------------------------------------
    fun quotes(c: Context): List<Quote> {
        val raw = sp(c).getString("quotes", null) ?: return DEFAULT_QUOTES
        return try {
            val a = JSONArray(raw)
            val out = ArrayList<Quote>()
            for (i in 0 until a.length()) {
                val o = a.get(i)
                if (o is JSONObject) {
                    val song = if (o.has("s") && !o.isNull("s")) o.getString("s") else null
                    out.add(Quote(o.getString("t"), song))
                } else {
                    // The first version saved quotes as plain strings.
                    out.add(Quote(o.toString(), null))
                }
            }
            out
        } catch (e: Exception) {
            DEFAULT_QUOTES
        }
    }

    fun setQuotes(c: Context, list: List<Quote>) {
        val a = JSONArray()
        for (q in list) {
            val o = JSONObject()
            o.put("t", q.text)
            o.put("s", q.song ?: JSONObject.NULL)
            a.put(o)
        }
        sp(c).edit().putString("quotes", a.toString()).apply()
    }

    fun randomQuote(c: Context): Quote = quotes(c).ifEmpty { DEFAULT_QUOTES }.random()

    /** Once, after an update that brought new starter quotes: adds the missing ones (never touches yours). */
    fun addNewStartersOnce(c: Context) {
        if (sp(c).getBoolean("starter_v3_added", false)) return
        addStarterQuotes(c)
        sp(c).edit().putBoolean("starter_v3_added", true).apply()
    }

    /** Adds back any starter quotes that are missing. Never removes or changes yours. */
    fun addStarterQuotes(c: Context) {
        val have = quotes(c)
        val texts = have.map { it.text }.toSet()
        setQuotes(c, have + DEFAULT_QUOTES.filter { it.text !in texts })
    }

    // ---- songs --------------------------------------------------------------------------------
    private fun newId(): String = UUID.randomUUID().toString().take(8)

    fun songs(c: Context): List<Song> {
        val raw = sp(c).getString("songs", null)
        if (raw == null) {
            // The first version had a single chosen song. Carry it over once.
            val old = sp(c).getString("music_uri", null) ?: return emptyList()
            val s = Song(newId(), old, sp(c).getString("music_name", null) ?: "Your song")
            saveSongs(c, listOf(s))
            return listOf(s)
        }
        return try {
            val a = JSONArray(raw)
            val out = ArrayList<Song>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val parts = ArrayList<Part>()
                val pa = o.optJSONArray("p")
                if (pa != null) {
                    for (j in 0 until pa.length()) {
                        val pr = pa.getJSONArray(j)
                        parts.add(Part(pr.getLong(0), pr.getLong(1)))
                    }
                }
                out.add(Song(o.getString("id"), o.getString("u"), o.getString("n"), parts))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveSongs(c: Context, list: List<Song>) {
        val a = JSONArray()
        for (s in list) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("u", s.uri)
            o.put("n", s.name)
            val pa = JSONArray()
            for (p in s.parts) pa.put(JSONArray().put(p.startMs).put(p.endMs))
            o.put("p", pa)
            a.put(o)
        }
        sp(c).edit().putString("songs", a.toString()).apply()
    }

    /** Returns false if that song was already in the library. */
    fun addSong(c: Context, uri: String, name: String): Boolean {
        val l = songs(c)
        if (l.any { it.uri == uri }) return false
        saveSongs(c, l + Song(newId(), uri, name))
        return true
    }

    fun removeSong(c: Context, id: String) {
        saveSongs(c, songs(c).filter { it.id != id })
        // Quotes that used this song go back to shuffle.
        setQuotes(c, quotes(c).map { if (it.song == id) it.copy(song = null) else it })
    }

    fun songById(c: Context, id: String): Song? = songs(c).firstOrNull { it.id == id }

    /** Saves which parts of a song to play. An empty list means the whole song. */
    fun setSongParts(c: Context, id: String, parts: List<Part>) {
        saveSongs(c, songs(c).map { if (it.id == id) it.copy(parts = parts) else it })
    }

    /** The song to play with this quote (with its parts), or null for the built-in calm loop. */
    fun songFor(c: Context, q: Quote): Song? {
        if (q.song == SONG_BUILTIN) return null
        val all = songs(c)
        if (q.song != null) {
            val s = all.firstOrNull { it.id == q.song }
            if (s != null) return s
        }
        return if (all.isEmpty()) null else all.random()
    }

    /** What to show next to a quote in settings. */
    fun songLabel(c: Context, q: Quote): String {
        if (q.song == SONG_BUILTIN) return "Built-in calm loop"
        if (q.song != null) {
            val s = songs(c).firstOrNull { it.id == q.song }
            if (s != null) return s.name
        }
        return "Shuffle my songs"
    }

    fun musicEnabled(c: Context): Boolean = sp(c).getBoolean("music_on", true)
    fun setMusicEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("music_on", v).apply()

    // ---- recent tasks -------------------------------------------------------------------------
    fun recentTasks(c: Context): List<String> {
        val raw = sp(c).getString("recent", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addRecent(c: Context, task: String) {
        val l = recentTasks(c).filter { !it.equals(task, ignoreCase = true) }.toMutableList()
        l.add(0, task)
        sp(c).edit().putString("recent", JSONArray(l.take(5)).toString()).apply()
    }

    // ---- timing -------------------------------------------------------------------------------
    fun firstMin(c: Context): Int = sp(c).getInt("first_min", 3)
    fun setFirstMin(c: Context, v: Int) = sp(c).edit().putInt("first_min", v).apply()

    fun repeatMin(c: Context): Int = sp(c).getInt("repeat_min", 2)
    fun setRepeatMin(c: Context, v: Int) = sp(c).edit().putInt("repeat_min", v).apply()

    fun graceMin(c: Context): Int = sp(c).getInt("grace_min", 2)
    fun setGraceMin(c: Context, v: Int) = sp(c).edit().putInt("grace_min", v).apply()

    fun hardMode(c: Context): Boolean = sp(c).getBoolean("hard_mode", true)
    fun setHardMode(c: Context, v: Boolean) = sp(c).edit().putBoolean("hard_mode", v).apply()

    /** The wait before "Keep scrolling" gets longer every time you tap it within one check-in. */
    fun growWait(c: Context): Boolean = sp(c).getBoolean("grow_wait", true)
    fun setGrowWait(c: Context, v: Boolean) = sp(c).edit().putBoolean("grow_wait", v).apply()

    /** A few lines about today on the stop screen (time, whether you got what you came for, your streak). */
    fun showFacts(c: Context): Boolean = sp(c).getBoolean("show_facts", true)
    fun setShowFacts(c: Context, v: Boolean) = sp(c).edit().putBoolean("show_facts", v).apply()

    /** The stop screen's Check-in tab asks "Did you do what you came for?" and then shows the day's results. */
    fun askIntent(c: Context): Boolean = sp(c).getBoolean("ask_intent", true)
    fun setAskIntent(c: Context, v: Boolean) = sp(c).edit().putBoolean("ask_intent", v).apply()

    // ---- daily limit ----------------------------------------------------------------------------
    /** Minutes you allow yourself in each guarded app per day. 0 means no limit. */
    fun dailyLimitMin(c: Context): Int = sp(c).getInt("limit_min", 0)
    fun setDailyLimitMin(c: Context, v: Int) = sp(c).edit().putInt("limit_min", v).apply()

    /** Time already banked today inside [pkg] (a stretch still running is added by the service). */
    fun todayMsIn(c: Context, pkg: String): Long = today(c).apps[pkg] ?: 0L

    // ---- guard hours ----------------------------------------------------------------------------
    /** When on, Pause only guards inside the chosen hours and on the chosen days. */
    fun hoursOn(c: Context): Boolean = sp(c).getBoolean("hours_on", false)
    fun setHoursOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("hours_on", v).apply()

    fun hoursFrom(c: Context): Int = sp(c).getInt("hours_from", 22)
    fun setHoursFrom(c: Context, v: Int) = sp(c).edit().putInt("hours_from", v).apply()

    fun hoursTo(c: Context): Int = sp(c).getInt("hours_to", 6)
    fun setHoursTo(c: Context, v: Int) = sp(c).edit().putInt("hours_to", v).apply()

    /** Wall-clock time (ms) until which Pause is resting; 0 = not resting, Long.MAX_VALUE = until you turn it back on. */
    fun restUntil(c: Context): Long = sp(c).getLong("rest_until", 0L)
    fun setRestUntil(c: Context, v: Long) {
        sp(c).edit().putLong("rest_until", v).apply()
        PauseService.instance?.onRestChanged()
        PauseWidget.refresh(c)
    }
    fun resting(c: Context): Boolean = System.currentTimeMillis() < restUntil(c)

    /** When on (the default), a guarded app in a floating, pop-up, split or picture-in-picture window is left alone. */
    fun youtubeShortsOnly(c: Context): Boolean = sp(c).getBoolean("youtube_shorts_only", true)
    fun setYoutubeShortsOnly(c: Context, v: Boolean) = sp(c).edit().putBoolean("youtube_shorts_only", v).apply()
    fun skipFloating(c: Context): Boolean = sp(c).getBoolean("skip_floating", true)
    fun setSkipFloating(c: Context, v: Boolean) = sp(c).edit().putBoolean("skip_floating", v).apply()

    /** One bit per weekday, bit 0 = Sunday ... bit 6 = Saturday (Calendar.DAY_OF_WEEK minus 1). All on by default. */
    fun daysMask(c: Context): Int = sp(c).getInt("days_mask", 127)
    fun setDaysMask(c: Context, v: Int) = sp(c).edit().putInt("days_mask", v).apply()

    /**
     * False when guard hours are on and it is outside them. "From" later than "to" runs past midnight
     * (22 to 6 is the night), and the small hours count as part of the evening before for the day choice.
     * From equal to "to" means the whole day, so only the days then matter.
     */
    fun guardActiveNow(c: Context): Boolean {
        if (resting(c)) return false
        if (!hoursOn(c)) return true
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val from = hoursFrom(c)
        val to = hoursTo(c)
        var dayIdx = cal.get(Calendar.DAY_OF_WEEK) - 1
        val inWindow: Boolean
        if (from == to) {
            inWindow = true
        } else if (from < to) {
            inWindow = hour >= from && hour < to
        } else {
            inWindow = hour >= from || hour < to
            if (hour < to) dayIdx = (dayIdx + 6) % 7
        }
        if (!inWindow) return false
        return ((daysMask(c) shr dayIdx) and 1) == 1
    }

    // ---- stats --------------------------------------------------------------------------------
    // One small record per day ("d_yyyyMMdd") plus a short list of recent check-ins. Written only when
    // something happens (a tap, or a stretch of time ending), never on a timer.

    /** How a check-in ended. */
    const val END_DONE = "done"
    const val END_CLOSED = "closed"
    const val END_LEFT = "left"

    /** Your answer to "Did you do what you came for?" */
    const val INTENT_NONE = 0
    const val INTENT_MET = 1
    const val INTENT_NOT = 2

    private fun dayKey(timeMs: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(timeMs))

    private fun day(): String = dayKey(System.currentTimeMillis())

    private fun dayToJson(d: DayStats): String {
        val o = JSONObject()
        o.put("o", d.opened)
        o.put("s", d.checkIns)
        o.put("g", d.turnedBack)
        o.put("n", d.nudges)
        o.put("k", d.kept)
        o.put("c", d.closed)
        o.put("d", d.done)
        o.put("l", d.left)
        o.put("m", d.limits)
        o.put("y", d.met)
        o.put("x", d.notMet)
        o.put("t", d.ms)
        val h = JSONArray()
        for (v in d.hours) h.put(v)
        o.put("h", h)
        val a = JSONObject()
        for ((k, v) in d.apps) a.put(k, v)
        o.put("a", a)
        return o.toString()
    }

    private fun dayFromJson(raw: String): DayStats {
        val o = JSONObject(raw)
        val d = DayStats()
        d.opened = o.optInt("o")
        d.checkIns = o.optInt("s")
        d.turnedBack = o.optInt("g")
        d.nudges = o.optInt("n")
        d.kept = o.optInt("k")
        d.closed = o.optInt("c")
        d.done = o.optInt("d")
        d.left = o.optInt("l")
        d.limits = o.optInt("m")
        d.met = o.optInt("y")
        d.notMet = o.optInt("x")
        d.ms = o.optLong("t")
        val h = o.optJSONArray("h")
        if (h != null) {
            for (i in 0 until minOf(24, h.length())) d.hours[i] = h.optLong(i)
        }
        val a = o.optJSONObject("a")
        if (a != null) {
            val keys = a.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                d.apps[k] = a.optLong(k)
            }
        }
        return d
    }

    /**
     * The numbers for one day ("yyyyMMdd"). A day saved by an older version still shows its check-ins and
     * time; the old "closed early" counter mixed several things and can't be split, so it is dropped.
     */
    fun dayStats(c: Context, key: String): DayStats {
        val p = sp(c)
        val raw = p.getString("d_$key", null)
        if (raw != null) {
            try {
                return dayFromJson(raw)
            } catch (e: Exception) {
            }
        }
        val d = DayStats()
        d.checkIns = p.getLong("s_$key", 0L).toInt()
        d.ms = p.getLong("t_$key", 0L)
        return d
    }

    fun today(c: Context): DayStats = dayStats(c, day())

    private fun change(c: Context, f: (DayStats) -> Unit) = changeDay(c, day(), f)

    private fun changeDay(c: Context, key: String, f: (DayStats) -> Unit) {
        val d = dayStats(c, key)
        f(d)
        sp(c).edit().putString("d_$key", dayToJson(d)).apply()
        PauseWidget.refresh(c)
    }

    fun statOpened(c: Context) = change(c) { it.opened++ }
    fun statCheckIn(c: Context) = change(c) { it.checkIns++ }
    fun statTurnedBack(c: Context) = change(c) { it.turnedBack++ }
    fun statNudge(c: Context) = change(c) { it.nudges++ }
    fun statKept(c: Context) = change(c) { it.kept++ }
    fun statLimit(c: Context) = change(c) { it.limits++ }

    /** A check-in ended: [how] is END_DONE, END_CLOSED or END_LEFT. */
    fun statEnded(c: Context, how: String) = change(c) {
        when (how) {
            END_DONE -> it.done++
            END_CLOSED -> it.closed++
            else -> it.left++
        }
    }

    /** You answered "Did you do what you came for?" as a check-in ended: [answer] is INTENT_MET or INTENT_NOT. */
    fun statIntent(c: Context, answer: Int) = change(c) {
        if (answer == INTENT_MET) it.met++ else if (answer == INTENT_NOT) it.notMet++
    }

    /** Today's answered check-ins, oldest first: (hour of day with minutes as a fraction, INTENT_MET or INTENT_NOT). */
    fun todayAnswers(c: Context): List<Pair<Float, Int>> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val from = cal.timeInMillis
        return visits(c)
            .filter { it.at >= from && (it.intent == INTENT_MET || it.intent == INTENT_NOT) }
            .sortedBy { it.at }
            .map {
                cal.timeInMillis = it.at
                Pair(cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f, it.intent)
            }
    }

    /** Adds [ms] spent in [pkg] that ended just now, split across the hours it covered. */
    fun statTime(c: Context, ms: Long, pkg: String?) {
        if (ms <= 0L) return
        val end = System.currentTimeMillis()
        change(c) { d ->
            d.ms += ms
            if (pkg != null) d.apps[pkg] = (d.apps[pkg] ?: 0L) + ms
            var t = end - minOf(ms, 12L * 3_600_000L)
            val cal = Calendar.getInstance()
            while (t < end) {
                cal.timeInMillis = t
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.add(Calendar.HOUR_OF_DAY, 1)
                val next = minOf(end, cal.timeInMillis)
                d.hours[hour] += next - t
                t = next
            }
        }
    }

    /** The last [days] days, oldest first, as (a time inside that day, its numbers). [endOffset] skips the most recent days. */
    fun lastDays(c: Context, days: Int, endOffset: Int = 0): List<Pair<Long, DayStats>> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12) // noon, so daylight-saving shifts can't change the date
        cal.add(Calendar.DAY_OF_YEAR, -endOffset)
        val times = ArrayList<Long>()
        for (i in 0 until days) {
            times.add(cal.timeInMillis)
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        times.reverse()
        val out = ArrayList<Pair<Long, DayStats>>()
        for (t in times) out.add(Pair(t, dayStats(c, dayKey(t))))
        return out
    }

    /**
     * Days in a row without tapping "Keep scrolling": [current, best]. Counted from the first day Pause has
     * numbers for (days you never opened a guarded app count as clean). Today counts until you tap it.
     * Looks back at most about four months, the same as the stats.
     */
    fun streak(c: Context): IntArray {
        val p = sp(c)
        val saved: String? = p.getString("since", null)
        val since: String
        if (saved != null) {
            since = saved
        } else {
            var first = day()
            for (k in p.all.keys) {
                if (k.length == 10 && k.startsWith("d_") && k.substring(2).all { it.isDigit() } &&
                    k.substring(2) < first
                ) {
                    first = k.substring(2)
                }
            }
            since = first
            p.edit().putString("since", first).apply()
        }
        val noon = Calendar.getInstance()
        noon.set(Calendar.HOUR_OF_DAY, 12)
        val sinceCal = Calendar.getInstance()
        sinceCal.time = SimpleDateFormat("yyyyMMdd", Locale.US).parse(since) ?: Date()
        sinceCal.set(Calendar.HOUR_OF_DAY, 12)
        val span = Math.round((noon.timeInMillis - sinceCal.timeInMillis) / 86_400_000.0).toInt().coerceIn(0, 125)

        var run = 0
        var best = 0
        for (back in span downTo 0) {
            val t = Calendar.getInstance()
            t.set(Calendar.HOUR_OF_DAY, 12)
            t.add(Calendar.DAY_OF_YEAR, -back)
            if (dayStats(c, dayKey(t.timeInMillis)).kept > 0) {
                run = 0
            } else {
                run++
                if (run > best) best = run
            }
        }
        return intArrayOf(run, best)
    }

    fun sum(list: List<Pair<Long, DayStats>>): DayStats {
        val t = DayStats()
        for (p in list) t.add(p.second)
        return t
    }

    // ---- recent check-ins ---------------------------------------------------------------------
    fun visits(c: Context): List<Visit> {
        val raw = sp(c).getString("visits", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            val out = ArrayList<Visit>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(
                    Visit(
                        o.optLong("at"), o.optString("task"), o.optString("app"), o.optLong("ms"),
                        o.optInt("n"), o.optInt("k"), o.optString("end", END_LEFT), o.optInt("i")
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Newest first; only the last 60 are kept. */
    fun logVisit(c: Context, v: Visit) {
        val list = ArrayList<Visit>(visits(c))
        list.add(0, v)
        val a = JSONArray()
        for (x in list.take(60)) {
            val o = JSONObject()
            o.put("at", x.at)
            o.put("task", x.task)
            o.put("app", x.app)
            o.put("ms", x.ms)
            o.put("n", x.nudges)
            o.put("k", x.kept)
            o.put("end", x.end)
            o.put("i", x.intent)
            a.put(o)
        }
        sp(c).edit().putString("visits", a.toString()).apply()
    }

    /** Drops day records older than about four months so the file stays small. */
    fun pruneStats(c: Context) {
        val p = sp(c)
        val cutoff = dayKey(System.currentTimeMillis() - 120L * 86_400_000L)
        val e = p.edit()
        var any = false
        for (k in p.all.keys) {
            if (k.length == 10 && k[1] == '_' && k[0] in "dset" && k.substring(2).all { it.isDigit() } &&
                k.substring(2) < cutoff
            ) {
                e.remove(k)
                any = true
            }
        }
        if (any) e.apply()
    }
}
