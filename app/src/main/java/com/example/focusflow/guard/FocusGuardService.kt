package com.example.focusflow.guard
import com.example.focusflow.Lang
import com.example.focusflow.R

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

// Watches which app comes to the front. While a focus session is running and the app is on the
// limited list, it sends you back to the home screen (once any allowed time has been used up).
// It only reads the name of the app that opened. It does not read screen content.
class FocusGuardService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var current: String? = null
    private var enteredAt = 0L
    private var usedMs = 0L          // allowed time already used in this session
    private var session = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return                      // FocusFlow itself is always allowed

        if (!FocusGuard.isActive(this)) {                   // no focus session running
            handler.removeCallbacksAndMessages(null)
            current = null
            return
        }
        val sessionNow = FocusGuard.sessionId(this)
        if (sessionNow != session) { session = sessionNow; usedMs = 0L; current = null }   // new session starts fresh

        if (pkg == current) return
        val now = SystemClock.elapsedRealtime()
        val limited = FocusGuard.blockedApps(this)

        // Leaving a limited app: count the time spent in it.
        if (current != null && current in limited) {
            usedMs += now - enteredAt
            handler.removeCallbacksAndMessages(null)
        }
        current = pkg
        enteredAt = now

        if (pkg in limited) {
            val remaining = FocusGuard.allowSeconds(this) * 1000L - usedMs
            if (remaining <= 0) {
                sendHome(pkg)
            } else {
                Toast.makeText(this, Lang.ctx(this).getString(R.string.guard_left, (remaining / 1000).toInt(), labelOf(pkg)), Toast.LENGTH_SHORT).show()
                handler.postDelayed({
                    if (current == pkg && FocusGuard.isActive(this)) sendHome(pkg)
                }, remaining)
            }
        }
    }

    private fun labelOf(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun sendHome(pkg: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this, Lang.ctx(this).getString(R.string.guard_stay, labelOf(pkg)), Toast.LENGTH_SHORT).show()
        current = null
    }

    override fun onInterrupt() {}
}
