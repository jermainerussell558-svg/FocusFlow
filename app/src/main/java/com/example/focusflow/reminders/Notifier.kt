package com.example.focusflow.reminders
import com.example.focusflow.Prefs
import com.example.focusflow.Lang
import com.example.focusflow.R

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.focusflow.MainActivity

// Small helper for the focus timer's "session finished" notifications.
object Notifier {
    private const val CHANNEL_ID = "focus_timer"
    private const val NOTIFICATION_ID = 900001

    @SuppressLint("MissingPermission")
    fun show(context: Context, title: String, text: String) {
        // The user can turn alerts off in Settings.
        if (!context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
                .getBoolean("notifications_enabled", true)) return

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(Lang.ctx(context).getString(R.string.channel_focus_timer))
                .build()
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
