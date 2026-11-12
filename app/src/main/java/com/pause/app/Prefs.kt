package com.pause.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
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

/** All settings + tiny daily stats. Plain SharedPreferences, read on demand (no listeners, no polling). */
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
        "Discipline is choosing what you want most over what you want now."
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

    // ---- daily stats --------------------------------------------------------------------------
    private fun day(): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    private fun bump(c: Context, prefix: String, by: Long) {
        val p = sp(c)
        val key = prefix + day()
        p.edit().putLong(key, p.getLong(key, 0L) + by).apply()
    }

    fun addSession(c: Context) = bump(c, "s_", 1)
    fun addExit(c: Context) = bump(c, "e_", 1)
    fun addMs(c: Context, ms: Long) = bump(c, "t_", ms)

    fun todaySessions(c: Context): Int = sp(c).getLong("s_" + day(), 0L).toInt()
    fun todayExits(c: Context): Int = sp(c).getLong("e_" + day(), 0L).toInt()
    fun todayMs(c: Context): Long = sp(c).getLong("t_" + day(), 0L)
}
