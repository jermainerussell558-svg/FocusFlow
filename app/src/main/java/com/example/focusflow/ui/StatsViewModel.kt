package com.example.focusflow.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.focusflow.data.AppDatabase
import com.example.focusflow.data.FocusSession
import com.example.focusflow.data.Task
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class DayStat(val label: String, val minutes: Int, val isToday: Boolean)

data class StatsUi(
    val days: List<DayStat> = emptyList(),   // last 7 days, oldest first
    val totalMinutes: Int = 0,
    val sessionCount: Int = 0,
    val tasksCompleted: Int = 0,
    val streak: Int = 0,
    val longestStreak: Int = 0
)

class StatsViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    // Recalculated whenever tasks OR focus sessions change.
    val stats: StateFlow<StatsUi> = combine(
        db.taskDao().observeAll(),
        db.focusSessionDao().observeAll()
    ) { tasks, sessions -> compute(tasks, sessions) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatsUi())

    private fun compute(tasks: List<Task>, sessions: List<FocusSession>): StatsUi {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val from = today.minusDays(6)
        fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

        // Seconds focused on each calendar day.
        val secondsByDay = sessions.groupBy { dateOf(it.startedAt) }
            .mapValues { (_, list) -> list.sumOf { it.durationSeconds } }

        val days = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayStat(
                label = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                minutes = (secondsByDay[d] ?: 0) / 60,
                isToday = back == 0
            )
        }

        val recentSessions = sessions.filter { dateOf(it.startedAt) >= from }
        val tasksCompleted = tasks.count {
            val c = it.completedAt
            c != null && dateOf(c) >= from
        }

        // Streak: consecutive days with at least one session, ending today
        // (or yesterday, if nothing has been done yet today).
        val daysWithSessions = sessions.map { dateOf(it.startedAt) }.toSet()
        var d = if (today in daysWithSessions) today else today.minusDays(1)
        var streak = 0
        while (d in daysWithSessions) { streak++; d = d.minusDays(1) }

        // Longest streak ever: the longest run of consecutive days with a session.
        var longest = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in daysWithSessions.sorted()) {
            run = if (previous != null && day == previous.plusDays(1)) run + 1 else 1
            if (run > longest) longest = run
            previous = day
        }

        return StatsUi(
            days = days,
            totalMinutes = days.sumOf { it.minutes },
            sessionCount = recentSessions.size,
            tasksCompleted = tasksCompleted,
            streak = streak,
            longestStreak = longest
        )
    }
}
