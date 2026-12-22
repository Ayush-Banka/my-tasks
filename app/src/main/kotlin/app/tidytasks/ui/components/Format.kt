package app.tidytasks.ui.components

import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Moment
import java.time.Instant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

fun formatTime(time: LocalTime): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time)

fun formatDate(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    today.minusDays(1) -> "Yesterday"
    else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "d MMM yyyy", Locale.getDefault()).format(date)
}

fun formatLongDate(date: LocalDate): String = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()).format(date)

fun formatFullDate(date: LocalDate): String = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()).format(date)
fun formatMonth(month: YearMonth): String = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()).format(month)
fun formatWeekday(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** Short enough for the narrow column beside the day line: "Tomorrow", "Thu 12", "7 Mar". */
fun formatShortDate(date: LocalDate, today: LocalDate): String {
    val pattern = when {
        date == today || date == today.plusDays(1) || date == today.minusDays(1) -> return formatDate(date, today)
        date > today && date < today.plusDays(7) -> "EEE d"
        date.year == today.year -> "d MMM"
        else -> "MMM yyyy"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)
}

fun formatDue(date: LocalDate?, time: LocalTime?, today: LocalDate): String = when {
    date == null -> "No date"
    time == null -> formatDate(date, today)
    else -> "${formatDate(date, today)}, ${formatTime(time)}"
}

fun Task.dueText(now: Moment): String = formatDue(dueDate, dueTime, now.date)

fun formatInstant(instant: Instant, now: Moment): String {
    val local = instant.atZone(now.zone)
    return "${formatDate(local.toLocalDate(), now.date)}, ${formatTime(local.toLocalTime())}"
}

fun count(n: Int, one: String, many: String = "${one}s"): String = "$n ${if (n == 1) one else many}"
