package dev.littleoften

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Your own progress on the shared goal: this month's points and rank, streaks, and a month calendar. */
@Composable fun SharedProgressScreen(repository: JournalRepository, account: Account, mondayFirst: Boolean) {
    var monthDay by rememberSaveable { mutableLongStateOf(todayDay()) }
    var goalId by rememberSaveable { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf<SharedHistory?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(monthDay, account, reload) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                val id = goalId ?: repository.sharedOverview("month").goals.firstOrNull()?.id?.also { goalId = it }
                history = id?.let { repository.sharedHistory(it, monthDay) }
                error = if (id == null) "There's no shared goal on this server yet." else null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = e.message ?: "Your progress couldn't be loaded."
            }
        }
    }
    PageColumn {
        Space(16)
        val h = history
        when {
            error != null -> {
                Heading("Your progress", size = 32); Space(12)
                Muted(error!!, size = 15); Space(16)
                OutlinedButton(onClick = { reload++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Try again") }
            }
            h != null -> Progress(h, mondayFirst, onPrevious = { monthDay = h.monthStart - 1 }, onNext = { monthDay = h.monthEnd + 1 })
            else -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable private fun Progress(h: SharedHistory, mondayFirst: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    val first = LocalDate.ofEpochDay(h.monthStart)
    val currentMonth = h.today in h.monthStart..h.monthEnd
    val monthName = first.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
    Muted(h.goal.title, size = 15)
    Space(4)
    Heading(pointText(h.monthPoints), size = 44)
    Muted(if (currentMonth) "this month" else "in $monthName", size = 15)
    Space(24)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("#${h.rank}", "of ${h.members} ${if (currentMonth) "this month" else "that month"}", Modifier.weight(1f))
        Stat("${h.streak}", "day streak", Modifier.weight(1f))
        Stat("${h.allTimePoints}", "points all time", Modifier.weight(1f))
    }
    Space(28)
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month") }
                Text(monthName.replaceFirstChar { it.titlecase(Locale.getDefault()) }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = onNext, enabled = !currentMonth) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next month") }
            }
            Space(8)
            MonthCalendar(h, mondayFirst)
        }
    }
    Space(16)
    Muted("${h.activeDays} active ${if (h.activeDays == 1) "day" else "days"} in $monthName · Best streak: ${h.bestStreak} ${if (h.bestStreak == 1) "day" else "days"}", size = 13)
    Space(4)
    Muted("A streak counts days in a row with at least one conversation. Each dot is one conversation (up to ${h.goal.maxPerDay} a day).", size = 12)
}

@Composable private fun Stat(value: String, label: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp).semantics(mergeDescendants = true) {}) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Muted(label, size = 12)
        }
    }
}

@Composable private fun MonthCalendar(h: SharedHistory, mondayFirst: Boolean) {
    val counts = h.days.associate { it.day to it.count }
    val first = LocalDate.ofEpochDay(h.monthStart)
    val weekStart = if (mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
    val offset = (first.dayOfWeek.value - weekStart.value + 7) % 7
    val days = (h.monthEnd - h.monthStart + 1).toInt()
    Row {
        repeat(7) { i ->
            Text(weekStart.plus(i.toLong()).getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Space(4)
    val cells = offset + days
    for (week in 0 until (cells + 6) / 7) {
        Row {
            for (col in 0 until 7) {
                val index = week * 7 + col - offset
                Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.Center) {
                    if (index in 0 until days) DayCell(h.monthStart + index, counts[h.monthStart + index] ?: 0, h.goal.maxPerDay, h.today)
                }
            }
        }
    }
}

@Composable private fun DayCell(day: Long, count: Int, max: Int, today: Long) {
    val future = day > today
    val label = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault()))
    Column(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
            .then(if (day == today) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .clearAndSetSemantics { contentDescription = if (future) label else "$label: $count ${if (count == 1) "conversation" else "conversations"}" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text("${LocalDate.ofEpochDay(day).dayOfMonth}", style = MaterialTheme.typography.bodyMedium,
            color = if (future) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (day == today) FontWeight.SemiBold else FontWeight.Normal)
        Space(3)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(max.coerceAtMost(5)) { i ->
                Box(Modifier.size(5.dp).clip(CircleShape).background(when {
                    i < count -> MaterialTheme.colorScheme.primary
                    future -> MaterialTheme.colorScheme.surfaceContainerLow
                    else -> MaterialTheme.colorScheme.outlineVariant
                }))
            }
        }
    }
}
