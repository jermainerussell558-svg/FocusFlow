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
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.focusflow.MainActivity
import com.example.focusflow.data.AppDatabase
import com.example.focusflow.data.Task

// Runs in the background when a reminder is due and shows the notification.
class ReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_TASK_ID, -1L)
        if (id == -1L) return Result.failure()

        // Re-read the task so we use its latest title and skip it if it was finished.
        val task = AppDatabase.get(applicationContext).taskDao().getById(id)
        if (task == null || task.isDone) return Result.success()

        showNotification(task)
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(task: Task) {
        val ctx = applicationContext

        // The user can turn reminders off in Settings.
        if (!ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
                .getBoolean("notifications_enabled", true)) return

        // Android 13+ requires the user to have granted notification permission.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = NotificationManagerCompat.from(ctx)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(Lang.ctx(ctx).getString(R.string.channel_task_reminders))
                .build()
        )

        // Tapping the notification opens the app.
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(Lang.ctx(ctx).getString(R.string.notif_due_today))
            .setContentText(task.title)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        manager.notify(task.id.toInt(), notification)
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        private const val CHANNEL_ID = "task_reminders"
    }
}
