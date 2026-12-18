package com.example.focusflow.guard
import com.example.focusflow.Prefs

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

// The rules of the Focus guard: which apps are limited, how long they may be used,
// and whether sounds are muted while a focus session runs.
// The values live in SharedPreferences so the accessibility service can read them too.
object FocusGuard {
    data class App(val name: String, val packages: List<String>)

    val presets = listOf(
        App("Instagram", listOf("com.instagram.android")),
        App("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
        App("YouTube", listOf("com.google.android.youtube")),
        App("Facebook", listOf("com.facebook.katana")),
        App("Snapchat", listOf("com.snapchat.android")),
        App("X (Twitter)", listOf("com.twitter.android")),
        App("Reddit", listOf("com.reddit.frontpage"))
    )

    private val defaultBlocked = setOf(
        "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube"
    )

    private fun prefs(c: Context) = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("guard_enabled", false)
    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("guard_enabled", on).apply() }

    fun blockedApps(c: Context): Set<String> = prefs(c).getStringSet("guard_apps", null) ?: defaultBlocked
    fun setBlockedApps(c: Context, apps: Set<String>) { prefs(c).edit().putStringSet("guard_apps", HashSet(apps)).apply() }

    // Seconds of a limited app allowed per focus session (0 = blocked completely).
    fun allowSeconds(c: Context) = prefs(c).getInt("guard_allow_sec", 0)
    fun setAllowSeconds(c: Context, seconds: Int) { prefs(c).edit().putInt("guard_allow_sec", seconds).apply() }

    fun mute(c: Context) = prefs(c).getBoolean("guard_mute", false)
    fun setMute(c: Context, on: Boolean) { prefs(c).edit().putBoolean("guard_mute", on).apply() }

    // The guard is active only while a focus period runs. It also ends by itself at the end time.
    fun isActive(c: Context) = enabled(c) && System.currentTimeMillis() < prefs(c).getLong("guard_end", 0L)
    fun sessionId(c: Context) = prefs(c).getLong("guard_session", 0L)

    private fun notifications(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    fun hasDndAccess(c: Context) = notifications(c).isNotificationPolicyAccessGranted

    fun start(c: Context, endAtMillis: Long) {
        if (!enabled(c)) return
        prefs(c).edit().putLong("guard_end", endAtMillis).putLong("guard_session", System.currentTimeMillis()).apply()
        if (mute(c) && hasDndAccess(c)) {
            val nm = notifications(c)
            val previous = nm.currentInterruptionFilter
            if (previous != NotificationManager.INTERRUPTION_FILTER_ALARMS) {
                prefs(c).edit().putInt("guard_prev_filter", previous).apply()
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)   // only alarms can make sound
            }
        }
    }

    fun stop(c: Context) {
        prefs(c).edit().putLong("guard_end", 0L).apply()
        val previous = prefs(c).getInt("guard_prev_filter", -1)
        if (previous > 0 && hasDndAccess(c)) notifications(c).setInterruptionFilter(previous)   // put sounds back
        prefs(c).edit().remove("guard_prev_filter").apply()
    }

    // Is the accessibility service (the part that can stop other apps opening) switched on?
    fun serviceEnabled(c: Context): Boolean {
        val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(c, FocusGuardService::class.java)
        return list.split(':').any {
            it.equals(me.flattenToString(), ignoreCase = true) || it.equals(me.flattenToShortString(), ignoreCase = true)
        }
    }
}
