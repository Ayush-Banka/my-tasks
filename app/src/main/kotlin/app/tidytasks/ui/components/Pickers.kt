package app.tidytasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Days with something due, so that calendars can mark them. */
val LocalBusyDays = staticCompositionLocalOf<Set<LocalDate>> { emptySet() }

/** A month at a time, with the usual answers one tap away above it. */
@Composable
fun DateSheet(initial: LocalDate?, today: LocalDate, onPick: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf((initial ?: today).toString()) }
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(initial ?: today).toString()) }
    val date = LocalDate.parse(picked)
    val month = YearMonth.parse(shown)
    fun choose(day: LocalDate) { picked = day.toString(); shown = YearMonth.from(day).toString() }
    Sheet(
        "Which day?", onDismiss, action = { TextAction({ onPick(null) }) { Text("No date") } },
        footer = { MainButton({ onPick(date) }, Modifier.fillMaxWidth()) { Text("Set ${formatLongDate(date)}") } },
    ) {
        Chips {
            for ((text, day) in listOf("Today" to today, "Tomorrow" to today.plusDays(1), "Next week" to today.plusWeeks(1))) {
                ChoiceChip(text, date == day) { choose(day) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatMonth(month), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
            )
            RoundButton(TidyIcons.Back, "Earlier month", { shown = month.minusMonths(1).toString() }, bare = true)
            RoundButton(TidyIcons.Next, "Later month", { shown = month.plusMonths(1).toString() }, bare = true)
        }
        Month(month, date, today, ::choose)
    }
}

@Composable
private fun Month(month: YearMonth, chosen: LocalDate, today: LocalDate, onChoose: (LocalDate) -> Unit) = BarText(1.2f) {
    val busy = LocalBusyDays.current
    val skin = skin
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            for (day in DayOfWeek.entries) {
                Text(
                    formatWeekday(day), Modifier.weight(1f).padding(vertical = Space.xs),
                    style = MaterialTheme.typography.labelSmall, color = skin.soft, textAlign = TextAlign.Center, maxLines = 1,
                )
            }
        }
        val before = month.atDay(1).dayOfWeek.value - 1
        // Always six weeks, so that the sheet keeps its height from one month to the next.
        for (week in 0 until 6) Row(Modifier.fillMaxWidth()) {
            for (cell in week * 7 until week * 7 + 7) {
                val day = cell - before + 1
                if (day < 1 || day > month.lengthOfMonth()) { Box(Modifier.weight(1f).height(Size.dayCell)); continue }
                val date = month.atDay(day)
                val on = date == chosen
                Box(
                    Modifier.weight(1f).height(Size.dayCell).selectable(on, role = Role.RadioButton) { onChoose(date) }
                        .clearAndSetLabel(formatFullDate(date) + if (date in busy) ", has tasks" else ""),
                    contentAlignment = Alignment.Center,
                ) {
                    val color = if (on) skin.onBlue else if (date == today) skin.blue else skin.ink
                    Column(
                        Modifier.size(Size.dayCell).then(if (on) Modifier.lit(skin) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("$day", style = MaterialTheme.typography.titleSmall, color = color)
                        if (date in busy) Box(Modifier.size(Space.xs).background(color, Pill))
                    }
                }
            }
        }
    }
}

/** Replaces the words inside with [label], and leaves what tapping does as it is. */
fun Modifier.clearAndSetLabel(label: String): Modifier = semantics(mergeDescendants = true) { contentDescription = label }

/** Whether times are written with am and pm where the person lives. */
fun usesAmPm(): Boolean = 'a' in DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, Locale.getDefault())

/** Wheels for the hour and the minute, with the usual times one tap away above them. */
@Composable
fun TimeSheet(initial: LocalTime?, onPick: (LocalTime?) -> Unit, onDismiss: () -> Unit, note: String? = null) {
    val start = initial ?: LocalTime.of(9, 0)
    var hour by rememberSaveable { mutableIntStateOf(start.hour) }
    var minute by rememberSaveable { mutableIntStateOf(start.minute) }
    val time = LocalTime.of(hour, minute)
    val amPm = usesAmPm()
    Sheet(
        "What time?", onDismiss, action = { TextAction({ onPick(null) }) { Text("No time") } },
        footer = { MainButton({ onPick(time) }, Modifier.fillMaxWidth()) { Text("Set ${formatTime(time)}") } },
    ) {
        Chips {
            for (usual in listOf(9, 12, 15, 18)) {
                val at = LocalTime.of(usual, 0)
                ChoiceChip(if (usual == 12) "Noon" else if (amPm) "${(usual + 11) % 12 + 1} ${if (usual < 12) "am" else "pm"}" else formatTime(at), time == at) {
                    hour = usual; minute = 0
                }
            }
        }
        BarText(1.2f) {
            Row(Modifier.fillMaxWidth().padding(vertical = Space.m), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (amPm) Wheel("Hour", 12, (hour + 11) % 12, { "${it + 1}" }) { hour = (it + 1) % 12 + if (hour >= 12) 12 else 0 }
                else Wheel("Hour", 24, hour, { "$it".padStart(2, '0') }) { hour = it }
                Text(":", Modifier.padding(horizontal = Space.s), style = MaterialTheme.typography.displaySmall, color = skin.soft)
                Wheel("Minute", 60, minute, { "$it".padStart(2, '0') }) { minute = it }
                if (amPm) {
                    Column(Modifier.padding(start = Space.l).selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        ChoiceChip("am", hour < 12) { if (hour >= 12) hour -= 12 }
                        ChoiceChip("pm", hour >= 12) { if (hour < 12) hour += 12 }
                    }
                }
            }
        }
        if (note != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Icon(TidyIcons.Bell, contentDescription = null, Modifier.size(Size.icon), tint = skin.blue)
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val ROWS = 5

/** Rounds of the same numbers, so that a wheel can be turned either way without reaching an end. */
private const val ROUNDS = 200

/** Numbers on a wheel that turns round and round. A screen reader changes it like a slider. */
@Composable
private fun Wheel(name: String, count: Int, value: Int, text: (Int) -> String, onChange: (Int) -> Unit) {
    val skin = skin
    val scope = rememberCoroutineScope()
    val change by rememberUpdatedState(onChange)
    val latest by rememberUpdatedState(value)
    // The list starts two rows above the chosen number, which is the one in the middle.
    val list = rememberLazyListState(ROUNDS / 2 * count + value - ROWS / 2)
    val middle by remember {
        derivedStateOf {
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
            list.firstVisibleItemIndex + (list.firstVisibleItemScrollOffset.toFloat() / row).roundToInt() + ROWS / 2
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { moving -> if (!moving && middle % count != latest) change(middle % count) }
    }
    // A chip above the wheels sets a time too, and the wheels turn to it the short way round.
    LaunchedEffect(value) {
        if (list.isScrollInProgress || middle % count == value) return@LaunchedEffect
        val ahead = (value - middle % count + count) % count
        list.animateScrollToItem(middle - ROWS / 2 + if (ahead > count / 2) ahead - count else ahead)
    }
    Box(
        Modifier.width(Size.wheelWidth).height(Size.wheelRow * ROWS).clearAndSetSemantics {
            contentDescription = name
            stateDescription = text(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..(count - 1).toFloat(), count - 2)
            setProgress { target -> change(target.roundToInt().coerceIn(0, count - 1)); true }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(Size.wheelRow).pane(skin, RoundedCornerShape(Radius.chosen)))
        LazyColumn(state = list, flingBehavior = rememberSnapFlingBehavior(list)) {
            items(count * ROUNDS) { index ->
                val away = abs(index - middle)
                Box(
                    Modifier.fillMaxWidth().height(Size.wheelRow).clip(RoundedCornerShape(Radius.chosen))
                        .clickable { scope.launch { list.animateScrollToItem(index - ROWS / 2) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text(index % count), Modifier.alpha(when (away) { 0 -> 1f; 1 -> 0.75f; else -> 0.42f }),
                        style = if (away == 0) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge,
                        color = if (away == 0) skin.ink else skin.soft,
                    )
                }
            }
        }
    }
}

/** The due date as chips. The usual answers take one tap, and any other date is one more away. */
@Composable
fun DueDateField(date: LocalDate?, today: LocalDate, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier, label: Boolean = true) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val tomorrow = today.plusDays(1)
    val other = date != null && date != today && date != tomorrow
    val chips = @Composable {
        ChoiceChip("Today", date == today) { onChange(if (date == today) null else today) }
        ChoiceChip("Tomorrow", date == tomorrow) { onChange(if (date == tomorrow) null else tomorrow) }
        ChoiceChip(if (other) formatDate(date, today) else "Pick a date", other) { picking = true }
    }
    if (label) ChipField("Due date", modifier) { chips() } else Chips(modifier) { chips() }
    if (picking) DateSheet(date, today, onPick = { picking = false; onChange(it) }, onDismiss = { picking = false })
}

/** The due date as one row, where every other detail is one too. */
@Composable
fun DateRow(date: LocalDate?, today: LocalDate, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier) {
    var picking by rememberSaveable { mutableStateOf(false) }
    FieldRow(TidyIcons.Calendar, "Date", formatDue(date, null, today), { picking = true }, modifier, set = date != null)
    if (picking) DateSheet(date, today, onPick = { picking = false; onChange(it) }, onDismiss = { picking = false })
}

@Composable
fun TimeField(time: LocalTime?, onChange: (LocalTime?) -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    var picking by rememberSaveable { mutableStateOf(false) }
    FieldRow(TidyIcons.Clock, "Time", time?.let(::formatTime) ?: "Any time", { picking = true }, modifier, set = time != null)
    if (picking) TimeSheet(time, onPick = { picking = false; onChange(it) }, onDismiss = { picking = false }, note)
}
