package dev.littleoften

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable data class TaskRule(val id: String, val name: String, val first: Int = 2, val repeat: Int = 1)
@Serializable data class LogEntry(val id: String, val taskId: String, val day: Long, val order: Long, val createdAt: Long, val note: String = "")
@Serializable data class GoalRun(
    val id: String, val title: String, val target: Int, val start: Long, val end: Long,
    val tasks: List<TaskRule>, val entries: List<LogEntry> = emptyList(), val closed: Long? = null
) {
    val lastDay: Long get() = closed?.coerceAtMost(end) ?: end
    val duration: Int get() = (lastDay - start + 1).toInt().coerceAtLeast(1)
    fun ended(today: Long) = closed != null || today > end
    fun canLog(day: Long, today: Long) = !ended(today) && day in start..end && day <= today
    fun nextPoints(taskId: String, day: Long): Int {
        val task = tasks.first { it.id == taskId }
        return if (entries.any { it.taskId == taskId && it.day == day }) task.repeat else task.first
    }
    fun dayPoints(day: Long): Int = tasks.sumOf { task ->
        val count = entries.count { it.taskId == task.id && it.day == day }
        if (count == 0) 0 else task.first + (count - 1) * task.repeat
    }
    val total: Int get() = entries.groupBy { it.day }.keys.sumOf(::dayPoints)
    fun pointsFor(entry: LogEntry): Int {
        val task = tasks.first { it.id == entry.taskId }
        val first = entries.filter { it.day == entry.day && it.taskId == entry.taskId }.minBy { it.order }
        return if (first.id == entry.id) task.first else task.repeat
    }
    fun elapsed(today: Long) = (today.coerceAtMost(lastDay) - start + 1).toInt().coerceIn(0, duration)
    fun remainingDays(today: Long) = if (ended(today)) 0 else (end - today.coerceAtLeast(start) + 1).toInt().coerceAtLeast(0)
    fun neededPerDay(today: Long): Double = if (remainingDays(today) == 0) 0.0 else (target-total).coerceAtLeast(0).toDouble()/remainingDays(today)
    fun distribution(today: Long): List<Int> {
        val counts = MutableList(6) { 0 }
        repeat(elapsed(today)) { counts[dayPoints(start+it).coerceAtMost(5)]++ }
        return counts
    }
    fun validated(): GoalRun {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "This run has an invalid identifier." }
        require(title.isNotBlank() && title.length <= 80) { "Give your goal a name of up to 80 characters." }
        require(target in 1..1_000_000) { "Choose a target between 1 and 1,000,000 points." }
        require(start in -25567L..47846L && end in -25567L..47846L) { "Choose dates between 1900 and 2100." }
        require(end >= start && end-start <= 3659) { "Choose a period between 1 day and 10 years." }
        require(tasks.size in 1..12 && tasks.map { it.id }.distinct().size == tasks.size && tasks.all { it.id.matches(Regex("[A-Za-z0-9_-]{1,80}")) }) { "Each run needs 1–12 uniquely identified tasks." }
        require(tasks.all { it.name.isNotBlank() && it.name.length<=60 && it.first in 1..10000 && it.repeat in 0..10000 }) { "Tasks need a name, a positive first score, and a repeat score of zero or more." }
        require(tasks.map { it.name.lowercase().trim() }.distinct().size == tasks.size) { "Give each task a different name." }
        require(entries.map { it.id }.distinct().size == entries.size && entries.all { it.id.matches(Regex("[A-Za-z0-9_-]{1,80}")) }) { "Entries must have unique valid identifiers." }
        require(entries.all { entry -> tasks.any { it.id==entry.taskId } && entry.day in start..lastDay && entry.note.length<=300 }) { "An entry has an invalid task, date, or note." }
        require(closed == null || closed in start..end) { "The end of a run must be within its original dates." }
        return this
    }
}
@Serializable data class Preferences(val appearance: String = "system", val mondayFirst: Boolean = true, val haptics: Boolean = true)
@Serializable data class JournalData(val version: Int = 1, val onboarded: Boolean = false, val runs: List<GoalRun> = emptyList(), val preferences: Preferences = Preferences(), val format: String = "little-often-journal") {
    fun active(today: Long) = runs.firstOrNull { !it.ended(today) }
    fun validated(today: Long): JournalData {
        require(format=="little-often-journal") { "Choose a Little Often backup." }
        require(version==1) { "This backup was made with a newer version of Little Often." }
        require(onboarded || runs.isEmpty()) { "This journal has not completed setup." }
        require(runs.map { it.id }.distinct().size==runs.size) { "Run identifiers must be unique." }
        runs.forEach { it.validated() }
        require(runs.count { !it.ended(today) } <= 1) { "Only one run can be active at a time." }
        require(preferences.appearance in listOf("system","light","dark")) { "Choose system, light, or dark appearance." }
        return this
    }
}

val JournalJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
fun decodeBackup(raw: String, today: Long): JournalData {
    require(raw.length<=5_000_000) { "Choose a backup smaller than 5 MB." }
    val root = JournalJson.parseToJsonElement(raw).jsonObject
    require(root["format"]?.jsonPrimitive?.content == "little-often-journal") { "Choose a backup saved by Little Often." }
    return JournalJson.decodeFromString<JournalData>(raw).validated(today)
}
