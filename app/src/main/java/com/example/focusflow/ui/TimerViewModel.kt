package com.example.focusflow.ui
import com.example.focusflow.Prefs
import com.example.focusflow.Lang
import com.example.focusflow.R

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.focusflow.data.AppDatabase
import com.example.focusflow.data.FocusSession
import com.example.focusflow.data.Task
import com.example.focusflow.guard.FocusGuard
import com.example.focusflow.guard.TimerAlarm
import com.example.focusflow.reminders.Notifier
import com.example.focusflow.sync.SyncManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Phase { FOCUS, BREAK }

// Everything the timer screen needs to draw itself.
data class TimerState(
    val phase: Phase = Phase.FOCUS,
    val running: Boolean = false,
    val remainingSeconds: Int = 25 * 60,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val taskId: Long? = null
)

class TimerViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val db = AppDatabase.get(app)
    private val prefs = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    // Only unfinished tasks can be picked for a focus session.
    val tasks: StateFlow<List<Task>> = db.taskDao().observeAll()
        .map { list -> list.filter { !it.isDone && !it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<FocusSession>> = db.focusSessionDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<TimerState> = _state

    private var ticker: Job? = null
    private var endAtMillis = 0L       // the clock time when the current phase ends
    private var startedAtMillis = 0L   // when the current focus phase began

    private fun loadInitialState(): TimerState {
        val focus = prefs.getInt("focus_min", 25)
        val rest = prefs.getInt("break_min", 5)
        return TimerState(focusMinutes = focus, breakMinutes = rest, remainingSeconds = focus * 60)
    }

    fun selectTask(id: Long?) {
        if (_state.value.running) return
        _state.value = _state.value.copy(taskId = id)
    }

    fun adjustFocus(delta: Int) {
        val s = _state.value
        if (s.running) return
        val minutes = (s.focusMinutes + delta).coerceIn(1, 90)
        prefs.edit().putInt("focus_min", minutes).apply()
        _state.value = s.copy(focusMinutes = minutes, remainingSeconds = minutes * 60)
    }

    fun adjustBreak(delta: Int) {
        val s = _state.value
        if (s.running) return
        val minutes = (s.breakMinutes + delta).coerceIn(1, 30)
        prefs.edit().putInt("break_min", minutes).apply()
        _state.value = s.copy(breakMinutes = minutes)
    }

    fun start() {
        val s = _state.value
        if (s.running) return
        startedAtMillis = System.currentTimeMillis()
        endAtMillis = startedAtMillis + s.remainingSeconds * 1000L
        _state.value = s.copy(running = true)
        if (s.phase == Phase.FOCUS) FocusGuard.start(ctx, endAtMillis)   // limit distracting apps for this session

        // Every quarter-second, work out the time left from the real clock.
        // (Using the clock instead of counting ticks keeps the timer accurate.)
        ticker = viewModelScope.launch {
            while (true) {
                delay(250)
                val left = ((endAtMillis - System.currentTimeMillis() + 999) / 1000).toInt()
                if (left <= 0) {
                    onPhaseFinished()
                    break
                }
                if (left != _state.value.remainingSeconds) {
                    _state.value = _state.value.copy(remainingSeconds = left)
                }
            }
        }
    }

    // Stop and reset. A focus session of at least a minute still counts.
    fun reset() {
        val s = _state.value
        ticker?.cancel()
        FocusGuard.stop(ctx)
        TimerAlarm.stop()
        if (s.running && s.phase == Phase.FOCUS) {
            val elapsed = s.focusMinutes * 60 - s.remainingSeconds
            if (elapsed >= 60) record(s.taskId, startedAtMillis, elapsed)
        }
        _state.value = s.copy(
            phase = Phase.FOCUS, running = false, remainingSeconds = s.focusMinutes * 60
        )
    }

    private fun onPhaseFinished() {
        val s = _state.value
        if (s.phase == Phase.FOCUS) {
            record(s.taskId, startedAtMillis, s.focusMinutes * 60)
            FocusGuard.stop(ctx)                 // apps and sounds come back
            if (AppSettings.notifications) TimerAlarm.fire(ctx)
            Lang.ctx(ctx).let { l -> Notifier.show(ctx, l.getString(R.string.notif_focus_title), l.getString(R.string.notif_focus_text, s.breakMinutes)) }
            _state.value = s.copy(phase = Phase.BREAK, remainingSeconds = s.breakMinutes * 60, running = false)
            start()   // the break starts automatically
        } else {
            if (AppSettings.notifications) TimerAlarm.fire(ctx)
            Lang.ctx(ctx).let { l -> Notifier.show(ctx, l.getString(R.string.notif_break_title), l.getString(R.string.notif_break_text)) }
            _state.value = s.copy(phase = Phase.FOCUS, remainingSeconds = s.focusMinutes * 60, running = false)
        }
    }

    fun stopAlarm() = TimerAlarm.stop()

    private fun record(taskId: Long?, startedAt: Long, seconds: Int) {
        viewModelScope.launch {
            db.focusSessionDao().insert(
                FocusSession(taskId = taskId, startedAt = startedAt, durationSeconds = seconds)
            )
            SyncManager.requestSync(ctx)
        }
    }
}
