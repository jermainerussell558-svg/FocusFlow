package com.example.focusflow.ui
import com.example.focusflow.AiConfig
import com.example.focusflow.Prefs
import com.example.focusflow.Lang
import com.example.focusflow.R

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.focusflow.data.AppDatabase
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

// One block of the plan: a focus session for a task, or a break.
// "reason" says why the task is in the plan (overdue, due that day, preparing ahead...).
data class PlanBlock(
    val start: Long, val end: Long, val type: String, val title: String?,
    val picked: Boolean = true, val reason: String? = null
)

data class PlannerState(
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val blocks: List<PlanBlock> = emptyList(),
    val note: String? = null,
    val dueCount: Int = 0          // how many open tasks have a due date
)

// The plan itself is built by DayPlanner (plain rules, works offline).
// The AI is only asked for one short sentence of advice, and the plan is shown even if that fails.
class PlannerViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val appCtx = app.applicationContext
    private val prefs = app.getSharedPreferences(Prefs.NAME, android.content.Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(PlannerState())
    val state: StateFlow<PlannerState> = _state

    private val model by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(AiConfig.MODEL) }

    fun clear() { _state.value = PlannerState() }

    fun generate(day: LocalDate, startMin: Int, endMin: Int) {
        val ctx = Lang.ctx(appCtx)          // strings in the language chosen in Settings
        if (day.isBefore(LocalDate.now())) {
            _state.value = PlannerState(error = ctx.getString(R.string.err_choose_day))
            return
        }
        if (endMin <= startMin) {
            _state.value = PlannerState(error = ctx.getString(R.string.err_end_after_start))
            return
        }
        viewModelScope.launch {
            _state.value = PlannerState(busy = true)
            try {
                val tasks = db.taskDao().getOpenTasks()
                if (tasks.isEmpty()) {
                    _state.value = PlannerState(error = ctx.getString(R.string.err_no_tasks))
                    return@launch
                }
                val result = DayPlanner.plan(
                    tasks = tasks, day = day, startMin = startMin, endMin = endMin,
                    focusMin = prefs.getInt("focus_min", 25), breakMin = prefs.getInt("break_min", 5),
                    nowMs = System.currentTimeMillis(), ctx = ctx
                )
                if (result.blocks.none { it.type == "focus" }) {
                    _state.value = PlannerState(error = ctx.getString(R.string.err_nothing_fits))
                    return@launch
                }
                _state.value = PlannerState(
                    blocks = result.blocks, note = result.summary, dueCount = result.dueCount,
                    message = if (result.skipped.isNotEmpty()) ctx.getString(R.string.msg_no_room, result.skipped.joinToString(", ")) else null
                )

                // Optional: one sentence of AI advice. If the AI is unavailable, nothing changes.
                val advice = withTimeoutOrNull(AiConfig.ADVICE_TIMEOUT_MS) {
                    runCatching {
                        val list = result.blocks.filter { it.type == "focus" }.joinToString("; ") { "${it.title} (${it.reason})" }
                        model.generateContent("In one short, encouraging sentence, give a student advice for a day with these focus blocks in order: $list. ${Lang.aiInstruction(ctx)}").text
                    }.getOrNull()
                }?.trim()
                if (!advice.isNullOrBlank()) {
                    _state.value = _state.value.copy(note = listOfNotNull(_state.value.note, advice).joinToString("\n\n"))
                }
            } catch (e: Exception) {
                _state.value = PlannerState(error = ctx.getString(R.string.err_plan, e.localizedMessage ?: ""))
            }
        }
    }

    fun toggle(index: Int) {
        val blocks = _state.value.blocks.toMutableList()
        if (index !in blocks.indices) return
        blocks[index] = blocks[index].copy(picked = !blocks[index].picked)
        _state.value = _state.value.copy(blocks = blocks)
    }
}
