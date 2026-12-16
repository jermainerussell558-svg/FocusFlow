package com.example.focusflow.guard

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// The alarm that goes off when a focus period or a break ends.
// The setting "alarm_mode" is "sound" (alarm sound and vibration), "vibrate" or "silent" (notification only).
object TimerAlarm {
    private val _ringing = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = _ringing

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())

    fun mode(c: Context): String = c.getSharedPreferences("focusflow_prefs", Context.MODE_PRIVATE).getString("alarm_mode", "sound") ?: "sound"
    fun setMode(c: Context, mode: String) { c.getSharedPreferences("focusflow_prefs", Context.MODE_PRIVATE).edit().putString("alarm_mode", mode).apply() }

    fun fire(context: Context) {
        val c = context.applicationContext
        stop()
        val mode = mode(c)
        if (mode == "silent") return

        vibrator = vibratorOf(c)?.also {
            it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400, 700, 400, 700), 0))   // repeats until stopped
        }
        if (mode == "sound") {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(c, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)           // alarms still ring in Do Not Disturb
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        }
        _ringing.value = true
        handler.postDelayed({ stop() }, 20_000)                      // stops by itself after 20 seconds
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        ringtone?.stop(); ringtone = null
        vibrator?.cancel(); vibrator = null
        _ringing.value = false
    }

    private fun vibratorOf(c: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION") c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
