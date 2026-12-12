package com.example.focusflow.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.focusflow.data.Task
import java.util.concurrent.TimeUnit

// Schedules (or cancels) one reminder per task using WorkManager.
// The reminder fires at the task's due date AND time.
object ReminderScheduler {

    private fun workName(taskId: Long) = "reminder_$taskId"

    fun schedule(context: Context, task: Task) {
        val wm = WorkManager.getInstance(context)
        val due = task.dueDate

        // No reminder needed for finished tasks or tasks without a due date.
        if (task.isDone || task.archived || due == null) {
            wm.cancelUniqueWork(workName(task.id))
            return
        }

        val delay = due - System.currentTimeMillis()
        if (delay <= 0) {              // that moment has already passed
            wm.cancelUniqueWork(workName(task.id))
            return
        }

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReminderWorker.KEY_TASK_ID to task.id))
            .build()

        // "Unique" + REPLACE means editing a task replaces its old reminder.
        wm.enqueueUniqueWork(workName(task.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, taskId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(taskId))
    }
}
