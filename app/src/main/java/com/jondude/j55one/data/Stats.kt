package com.jondude.j55one.data

import java.util.Calendar
import java.util.TimeZone

object Stats {
    data class Day(val label: String, val minutes: Float)

    /** Minutes recorded on each of the last seven days, oldest first, ending today. */
    fun week(recordings: List<Recording>, now: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): List<Day> {
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        val names = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        return (0 until 7).map {
            val start = cal.timeInMillis
            val label = names[cal.get(Calendar.DAY_OF_WEEK) - 1]
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis
            val ms = recordings.filter { r -> r.startedAt in start until end }.sumOf { r -> r.durationMs }
            Day(label, ms / 60_000f)
        }
    }

    /** Open action items across recent recordings, newest first. */
    fun openActions(recordings: List<Recording>, limit: Int = 5): List<Pair<Recording, ActionItem>> =
        recordings.sortedByDescending { it.startedAt }.flatMap { r -> r.summary?.actionItems.orEmpty().map { r to it } }.take(limit)
}
