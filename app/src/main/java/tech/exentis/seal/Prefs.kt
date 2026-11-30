package tech.exentis.seal

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/**
 * All state lives in one small SharedPreferences file (cached in memory by Android,
 * so reading it on every event is essentially free).
 * Pause is a single timestamp: no alarms or timers are needed for it to expire.
 */
object Prefs {
    private const val FILE = "exentis_seal"
    private const val K_PAUSE_UNTIL = "pause_until"
    private const val K_DAY = "day"
    private const val K_TODAY_ALL = "today_all"
    private const val K_TOTAL = "total"
    private const val K_PAUSES_TODAY = "pauses_today"

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun today(): String = LocalDate.now().toString()

    // ---- per-platform switches ----
    fun isEnabled(c: Context, p: Platform): Boolean = sp(c).getBoolean("on_${p.key}", true)

    fun setEnabled(c: Context, p: Platform, on: Boolean) {
        sp(c).edit().putBoolean("on_${p.key}", on).apply()
    }

    fun enabledCount(c: Context): Int = Platform.entries.count { isEnabled(c, it) }

    // ---- diagnostics (hidden: tap the logo 5 times) ----
    fun isDebug(c: Context): Boolean = sp(c).getBoolean("debug", false)

    fun setDebug(c: Context, on: Boolean) {
        sp(c).edit().putBoolean("debug", on).apply()
    }

    fun lastScan(c: Context): String = sp(c).getString("last_scan", "") ?: ""

    fun setLastScan(c: Context, text: String) {
        sp(c).edit().putString("last_scan", text).apply()
    }

    fun capture(c: Context): String = sp(c).getString("capture", "") ?: ""

    fun setCapture(c: Context, text: String) {
        sp(c).edit().putString("capture", text).apply()
    }

    // ---- pause ----
    fun pauseRemainingMs(c: Context): Long =
        (sp(c).getLong(K_PAUSE_UNTIL, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isPaused(c: Context): Boolean = pauseRemainingMs(c) > 0L

    fun pause(c: Context, minutes: Int) {
        val s = sp(c)
        val e = s.edit()
        val fresh = rollDayIfNeeded(s, e)
        val pauses = (if (fresh) 0 else s.getInt(K_PAUSES_TODAY, 0)) + 1
        e.putLong(K_PAUSE_UNTIL, System.currentTimeMillis() + minutes * 60_000L)
            .putInt(K_PAUSES_TODAY, pauses)
            .apply()
    }

    fun resume(c: Context) {
        sp(c).edit().putLong(K_PAUSE_UNTIL, 0L).apply()
    }

    fun isActive(c: Context, p: Platform): Boolean = isEnabled(c, p) && !isPaused(c)

    // ---- stats ----
    /** Records one sealed reel and returns today's total. */
    fun recordBlock(c: Context, p: Platform): Int {
        val s = sp(c)
        val e = s.edit()
        val fresh = rollDayIfNeeded(s, e)
        val todayP = (if (fresh) 0 else s.getInt("today_${p.key}", 0)) + 1
        val todayAll = (if (fresh) 0 else s.getInt(K_TODAY_ALL, 0)) + 1
        e.putInt("today_${p.key}", todayP)
            .putInt(K_TODAY_ALL, todayAll)
            .putInt(K_TOTAL, s.getInt(K_TOTAL, 0) + 1)
            .apply()
        return todayAll
    }

    private fun isToday(s: SharedPreferences) = s.getString(K_DAY, "") == today()

    fun blocksToday(c: Context): Int = sp(c).let { if (isToday(it)) it.getInt(K_TODAY_ALL, 0) else 0 }

    fun blocksToday(c: Context, p: Platform): Int =
        sp(c).let { if (isToday(it)) it.getInt("today_${p.key}", 0) else 0 }

    fun pausesToday(c: Context): Int = sp(c).let { if (isToday(it)) it.getInt(K_PAUSES_TODAY, 0) else 0 }

    fun totalBlocks(c: Context): Int = sp(c).getInt(K_TOTAL, 0)

    /** Resets the daily counters when the date changes. Returns true if it reset. */
    private fun rollDayIfNeeded(s: SharedPreferences, e: SharedPreferences.Editor): Boolean {
        val d = today()
        if (s.getString(K_DAY, "") == d) return false
        e.putString(K_DAY, d).putInt(K_TODAY_ALL, 0).putInt(K_PAUSES_TODAY, 0)
        Platform.entries.forEach { e.putInt("today_${it.key}", 0) }
        return true
    }
}
