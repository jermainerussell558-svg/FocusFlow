package com.example.focusflow.guard
import com.example.focusflow.Prefs
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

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

    // Visual alarm: the screen pulses and the camera light blinks about once a second (a slow rate that is safe for
    // people who are sensitive to flashing). flashOn is true during the "bright" half of each second.
    private const val AUTO_STOP_MS = 20_000L        // the alarm silences itself after 20 seconds

    private val _flashOn = MutableStateFlow(false)
    val flashOn: StateFlow<Boolean> = _flashOn
    private var flashing = false
    private var torchId: String? = null
    private var appCtx: Context? = null

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())

    fun mode(c: Context): String = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString("alarm_mode", "sound") ?: "sound"
    fun setMode(c: Context, mode: String) { c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putString("alarm_mode", mode).apply() }

    fun flashEnabled(c: Context): Boolean = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getBoolean("alarm_flash", false)
    fun setFlash(c: Context, on: Boolean) { c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean("alarm_flash", on).apply() }

    private val flashStep = object : Runnable {
        override fun run() {
            if (!flashing) return
            val on = !_flashOn.value
            _flashOn.value = on
            setTorch(on)
            handler.postDelayed(this, 500)
        }
    }

    private fun setTorch(on: Boolean) {
        val c = appCtx ?: return
        runCatching {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = torchId ?: cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }?.also { torchId = it } ?: return
            cm.setTorchMode(id, on)          // no camera permission is needed for the torch
        }
    }

    fun fire(context: Context) {
        val c = context.applicationContext
        stop()
        appCtx = c
        val mode = mode(c)
        val flash = flashEnabled(c)
        if (mode == "silent" && !flash) return           // silent with no flash: the notification is the only signal

        if (mode != "silent") vibrator = vibratorOf(c)?.also {
            it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400, 700, 400, 700), 0))   // repeats until stopped
        }
        if (flash) {
            flashing = true
            handler.post(flashStep)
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
        handler.postDelayed({ stop() }, AUTO_STOP_MS)                      // stops by itself after 20 seconds
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        if (flashing) { flashing = false; setTorch(false) }
        _flashOn.value = false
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
