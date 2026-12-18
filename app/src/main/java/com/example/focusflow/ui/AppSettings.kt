package com.example.focusflow.ui
import com.example.focusflow.Prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream

// The user's settings. Each value is Compose state, so the whole app updates the moment one changes,
// and each is also saved in SharedPreferences so it is remembered next time.
object AppSettings {
    var themeMode by mutableStateOf("system")        // "system", "light" or "dark"
    var fontScale by mutableStateOf(1.0f)            // 0.85 small, 1.0 normal, 1.15 large, 1.3 extra large
    var bgColor by mutableStateOf(0L)                // 0 = the theme's own background
    var bgImage by mutableStateOf<String?>(null)     // path of the chosen picture, or null
    var notifications by mutableStateOf(true)        // reminders and timer alerts on or off

    private fun prefs(c: Context) = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        themeMode = p.getString("theme_mode", "system") ?: "system"
        fontScale = p.getFloat("font_scale", 1.0f)
        bgColor = p.getLong("bg_color", 0L)
        bgImage = p.getString("bg_image", null)?.takeIf { File(it).exists() }
        notifications = p.getBoolean("notifications_enabled", true)
    }

    fun setThemeMode(c: Context, value: String) {
        themeMode = value
        prefs(c).edit().putString("theme_mode", value).apply()
    }

    fun setFontScale(c: Context, value: Float) {
        fontScale = value
        prefs(c).edit().putFloat("font_scale", value).apply()
    }

    fun setNotifications(c: Context, value: Boolean) {
        notifications = value
        prefs(c).edit().putBoolean("notifications_enabled", value).apply()
    }

    // Choosing a colour replaces any picture.
    fun setBackgroundColor(c: Context, value: Long) {
        removePicture(c)
        bgColor = value
        prefs(c).edit().putLong("bg_color", value).apply()
    }

    // The picture is shrunk and copied into the app's own storage, so it keeps working
    // even if the original is moved or deleted.
    fun setBackgroundPicture(c: Context, uri: Uri): Boolean {
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return false

        removePicture(c)
        val file = File(c.filesDir, "background_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bgImage = file.absolutePath
        prefs(c).edit().putString("bg_image", file.absolutePath).apply()
        return true
    }

    fun removePicture(c: Context) {
        bgImage?.let { File(it).delete() }
        bgImage = null
        prefs(c).edit().remove("bg_image").apply()
    }
}
