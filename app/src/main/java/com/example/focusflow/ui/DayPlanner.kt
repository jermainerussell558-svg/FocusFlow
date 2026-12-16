package com.example.focusflow.ui
import android.content.Context
import com.example.focusflow.R

import com.example.focusflow.data.Task
import com.example.focusflow.data.subtaskList
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// Builds a plan for ONE chosen day from the open tasks and their due dates.
// It uses plain rules (no network), so the same input always gives the same plan and it is easy to test.
//
// Every task is placed in one of four groups, relative to the day being planned:
//   BEFORE_DAY  due before that day starts (or already passed, when planning today): needed first
//   ON_DAY      due during that day: placed so the work ends before the due time
//   AFTER_DAY   due on a later day: nearest deadline first; big tasks (tests, presentations...) get preparation time now
//   NO_DATE     no due date: filled in last, only if there is room
object DayPlanner {
    enum class Tier { BEFORE_DAY, ON_DAY, AFTER_DAY, NO_DATE }

    class Item(val task: Task, val tier: Tier, val blocks: Int, val sortKey: Long, val deadline: Long?, val reason: String, val prepAhead: Boolean = false)
    class Result(val blocks: List<PlanBlock>, val summary: String, val skipped: List<String>, val dueCount: Int)

    // Words that show a task is big and needs preparation in advance.
    private val bigWords = listOf(
        "exam", "test", "quiz", "midterm", "final", "presentation", "present", "defense", "defence",
        "project", "report", "essay", "paper", "thesis", "assignment", "lab", "interview", "proposal",
        "study", "revise", "revision", "homework"
    )
    private val examWords = listOf("exam", "test", "quiz", "midterm", "final", "presentation", "defense", "defence", "interview")

    fun plan(
        tasks: List<Task>, day: LocalDate, startMin: Int, endMin: Int,
        focusMin: Int, breakMin: Int, nowMs: Long, ctx: Context, zone: ZoneId = ZoneId.systemDefault()
    ): Result {
        val dayStart = day.atStartOfDay(zone)
        val dayStartMs = dayStart.toInstant().toEpochMilli()
        val dayEndMs = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val isToday = day == today
        val cutoff = if (isToday) nowMs else dayStartMs           // "due before this" counts as needed first
        val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        fun ms(minute: Int) = dayStart.plusMinutes(minute.toLong()).toInstant().toEpochMilli()

        // Never plan in the past when planning today.
        val nowMin = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }
        val first = if (isToday) maxOf(startMin, ((nowMin + 4) / 5) * 5) else startMin

        // 1. Put every task in a group and decide how many focus blocks it needs.
        val items = tasks.map { t ->
            classify(t, day, cutoff, dayEndMs, nowMs, isToday, zone, dayFmt, timeFmt, ctx)
        }

        // 2. Order: groups first, then the earliest deadline, then the task with more work left.
        val ordered = items.sortedWith(
            compareBy<Item> { it.tier.ordinal }.thenBy { it.sortKey }.thenByDescending { it.blocks }
        )

        // 3. Fill the day with focus blocks, each followed by a break, in that order.
        val blocks = mutableListOf<PlanBlock>()
        val skipped = mutableListOf<String>()
        var cursor = first
        for (item in ordered) {
            var placed = 0
            while (placed < item.blocks) {
                val end = cursor + focusMin
                if (end > endMin) break
                if (item.tier == Tier.ON_DAY && item.deadline != null && ms(end) > item.deadline) break   // would finish after the due time
                blocks += PlanBlock(ms(cursor), ms(end), "focus", item.task.title, reason = item.reason)
                cursor = end
                placed++
                if (cursor + breakMin <= endMin) {
                    blocks += PlanBlock(ms(cursor), ms(cursor + breakMin), "break", null)
                    cursor += breakMin
                }
            }
            if (placed == 0 && item.tier != Tier.NO_DATE) skipped += item.task.title
        }
        while (blocks.isNotEmpty() && blocks.last().type == "break") blocks.removeAt(blocks.lastIndex)

        return Result(blocks, summarise(items, blocks, day, isToday, dayFmt, ctx), skipped, tasks.count { it.dueDate != null })
    }

    private fun classify(
        t: Task, day: LocalDate, cutoff: Long, dayEndMs: Long, nowMs: Long, isToday: Boolean,
        zone: ZoneId, dayFmt: DateTimeFormatter, timeFmt: DateTimeFormatter, ctx: Context
    ): Item {
        val big = bigWords.any { t.title.contains(it, ignoreCase = true) }
        val exam = examWords.any { t.title.contains(it, ignoreCase = true) }
        val need = blocksNeeded(t, big, exam)
        val due = t.dueDate ?: return Item(t, Tier.NO_DATE, need, Long.MAX_VALUE, null, ctx.getString(R.string.pl_no_date))

        val dueAt = Instant.ofEpochMilli(due).atZone(zone)
        // A due time of exactly midnight means "any time that day", so it really ends when that day ends.
        val dateOnly = dueAt.toLocalTime() == LocalTime.MIDNIGHT
        val effective = if (dateOnly) dueAt.plusDays(1).toInstant().toEpochMilli() else due

        return when {
            effective <= cutoff -> {
                val why = if (due < nowMs) ctx.getString(R.string.pl_overdue, dueAt.format(dayFmt)) else ctx.getString(R.string.pl_before, dueAt.format(dayFmt))
                Item(t, Tier.BEFORE_DAY, need, effective, null, why)
            }
            effective <= dayEndMs -> {
                val why = if (dateOnly) ctx.getString(if (isToday) R.string.pl_due_today else R.string.pl_due_day)
                          else ctx.getString(if (isToday) R.string.pl_due_today_at else R.string.pl_due_day_at, dueAt.format(timeFmt))
                Item(t, Tier.ON_DAY, need, effective, effective, why)
            }
            else -> {
                val days = ChronoUnit.DAYS.between(day, dueAt.toLocalDate())
                // Big tasks get their preparation blocks now (all of them if the deadline is close); others only if there is spare time.
                val prep = if (!big) 1 else if (days <= 3) need else maxOf(1, need - 1)
                val whenText = if (days == 1L) ctx.getString(R.string.pl_day_after) else ctx.getString(R.string.pl_in_days, days.toInt())
                val why = ctx.getString(if (big) R.string.pl_prep else R.string.pl_later, dueAt.format(dayFmt), whenText)
                Item(t, Tier.AFTER_DAY, prep, effective, effective, why, prepAhead = big)
            }
        }
    }

    // One block, plus one for every step left (at most three more). Tests and presentations need more.
    private fun blocksNeeded(t: Task, big: Boolean, exam: Boolean): Int {
        val stepsLeft = t.subtaskList().count { !it.done }
        val base = 1 + minOf(stepsLeft, 3)
        return if (big) maxOf(base, if (exam) 4 else 3) else base
    }

    private fun summarise(items: List<Item>, blocks: List<PlanBlock>, day: LocalDate, isToday: Boolean, dayFmt: DateTimeFormatter, ctx: Context): String {
        val before = items.count { it.tier == Tier.BEFORE_DAY }
        val onDay = items.count { it.tier == Tier.ON_DAY }
        val after = items.filter { it.tier == Tier.AFTER_DAY }.sortedBy { it.sortKey }
        val prepared = after.filter { it.prepAhead && blocks.any { b -> b.title == it.task.title } }
        return buildString {
            append(if (isToday) ctx.getString(R.string.pl_sum_today) else ctx.getString(R.string.pl_sum_day, day.format(dayFmt))).append(' ')
            if (before > 0) append(if (isToday) ctx.getString(R.string.pl_sum_overdue, before) else ctx.getString(R.string.pl_sum_before, before)).append(' ')
            if (onDay > 0) append(if (isToday) ctx.getString(R.string.pl_sum_due_today, onDay) else ctx.getString(R.string.pl_sum_due_day, onDay)).append(' ')
            if (before == 0 && onDay == 0 && after.isNotEmpty())
                append(ctx.getString(if (isToday) R.string.pl_sum_none_today else R.string.pl_sum_none_day, after.first().task.title)).append(' ')
            if (prepared.isNotEmpty()) append(ctx.getString(R.string.pl_sum_prep, prepared.joinToString(", ") { it.task.title })).append(' ')
        }.trim()
    }
}
