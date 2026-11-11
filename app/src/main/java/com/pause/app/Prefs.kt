package com.pause.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** All settings + tiny daily stats. Plain SharedPreferences, read on demand (no listeners, no polling). */
object Prefs {
    const val INSTAGRAM = "com.instagram.android"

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

    val DEFAULT_QUOTES: List<String> = listOf(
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
    )

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("pause_prefs", Context.MODE_PRIVATE)

    // ---- guarded apps -------------------------------------------------------------------------
    fun guarded(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("guarded", setOf(INSTAGRAM)) ?: setOf(INSTAGRAM))

    fun setGuarded(c: Context, s: Set<String>) {
        sp(c).edit().putStringSet("guarded", HashSet(s)).apply()
    }

    // ---- quotes -------------------------------------------------------------------------------
    fun quotes(c: Context): List<String> {
        val raw = sp(c).getString("quotes", null) ?: return DEFAULT_QUOTES
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) {
            DEFAULT_QUOTES
        }
    }

    fun setQuotes(c: Context, list: List<String>) {
        sp(c).edit().putString("quotes", JSONArray(list).toString()).apply()
    }

    fun randomQuote(c: Context): String = quotes(c).ifEmpty { DEFAULT_QUOTES }.random()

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

    // ---- music --------------------------------------------------------------------------------
    fun musicEnabled(c: Context): Boolean = sp(c).getBoolean("music_on", true)
    fun setMusicEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("music_on", v).apply()

    fun musicUri(c: Context): String? = sp(c).getString("music_uri", null)
    fun musicName(c: Context): String? = sp(c).getString("music_name", null)

    fun setMusic(c: Context, uri: String?, name: String?) {
        sp(c).edit().putString("music_uri", uri).putString("music_name", name).apply()
    }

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
