package app.tidytasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.tidytasks.core.rules.Moment
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Skin
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** Where the line runs, from the left edge of a row. Large text puts the time above the title, so the line moves to the edge. */
@Composable
fun lineAt(): Dp = if (largeText()) TouchTarget / 2 else Size.dayLine

/** The one line that runs through every task of a list. Rows follow each other without gaps, so it never breaks. */
fun Modifier.dayLine(skin: Skin, at: Dp): Modifier = drawBehind {
    drawLine(skin.line, Offset(at.toPx(), 0f), Offset(at.toPx(), size.height), Size.lineWidth.toPx())
}

/** Where the day has got to. Everything above it was due already. It moves with the clock while the page is open. */
@Composable
fun NowRow(now: Moment, modifier: Modifier = Modifier) {
    val time by produceState(now.instant.atZone(now.zone).toLocalTime(), now) {
        val opened = TimeSource.Monotonic.markNow()
        while (true) {
            val at = now.instant.plusNanos(opened.elapsedNow().inWholeNanoseconds)
            value = at.atZone(now.zone).toLocalTime()
            delay(60_000 - at.toEpochMilli() % 60_000)
        }
    }
    val skin = skin
    val at = lineAt()
    Box(modifier.fillMaxWidth().dayLine(skin, at).padding(vertical = Space.s).clearAndSetSemantics { contentDescription = "Now, ${formatTime(time)}" }) {
        Row(Modifier.fillMaxWidth().pane(skin, Pill).heightIn(min = Size.nowRow), verticalAlignment = Alignment.CenterVertically) {
            val words = MaterialTheme.typography.titleSmall
            if (!largeText()) {
                Text(formatTime(time), Modifier.width(at - Size.nowDot / 2).padding(start = Space.m), style = words, color = skin.blue, maxLines = 1, softWrap = false)
            } else Spacer(Modifier.width(at - Size.nowDot / 2))
            Box(Modifier.size(Size.nowDot).background(skin.blue, Pill))
            Box(Modifier.weight(1f).height(Size.lineWidth).background(skin.blue))
            Text(if (largeText()) "Now, ${formatTime(time)}" else "Now", Modifier.padding(horizontal = Space.m), style = words, color = skin.blue, maxLines = 1)
        }
    }
}

/** What a day on the line says when nothing is planned for it, and what to do next. */
@Composable
fun FreeDay(title: String, body: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) {
    val at = lineAt()
    Row(modifier.fillMaxWidth().dayLine(skin, at).padding(top = Space.xl, bottom = Space.xxl)) {
        Spacer(Modifier.width(at - Size.bead / 2))
        Bead(on = false)
        Column(Modifier.weight(1f).padding(start = (TouchTarget - Size.bead) / 2 + Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyLarge, color = skin.soft)
            MainButton(onAction, Modifier.padding(top = Space.m)) { Text(actionLabel, Modifier.padding(horizontal = Space.s)) }
            more()
        }
    }
}

/** Weeks this far each way can be swiped to. */
private const val WEEKS = 520

/** The week around [chosen], one day lit. A dot means something is due that day. Swiping moves by a week. */
@Composable
fun WeekStrip(today: LocalDate, chosen: LocalDate, busy: Set<LocalDate>, onChoose: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val first = monday(today)
    fun pageOf(date: LocalDate) = (WEEKS + ChronoUnit.WEEKS.between(first, monday(date)).toInt()).coerceIn(0, WEEKS * 2)
    val pager = rememberPagerState(pageOf(chosen)) { WEEKS * 2 + 1 }
    LaunchedEffect(chosen, first) { if (pager.currentPage != pageOf(chosen)) pager.animateScrollToPage(pageOf(chosen)) }
    BarText(1.15f) {
        Box(modifier.fillMaxWidth().pane(skin, RoundedCornerShape(Radius.tile)).clip(RoundedCornerShape(Radius.tile))) {
            HorizontalPager(pager, Modifier.fillMaxWidth(), key = { it }) { page ->
                Row(Modifier.fillMaxWidth().selectableGroup().padding(Space.xs)) {
                    for (n in 0L..6L) {
                        val date = first.plusWeeks((page - WEEKS).toLong()).plusDays(n)
                        Day(date, today, date == chosen, date in busy, Modifier.weight(1f)) { onChoose(date) }
                    }
                }
            }
        }
    }
}

private fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

@Composable
private fun Day(date: LocalDate, today: LocalDate, chosen: Boolean, busy: Boolean, modifier: Modifier, onChoose: () -> Unit) {
    val skin = skin
    val shape = RoundedCornerShape(Radius.panel - Space.xs)
    val strong = if (chosen) skin.onBlue else if (date == today) skin.blue else skin.ink
    Column(
        modifier.then(if (chosen) Modifier.lit(skin, shape) else Modifier).clip(shape).selectable(chosen, role = Role.Tab, onClick = onChoose)
            .clearAndSetLabel("${if (date == today) "Today, " else ""}${formatLongDate(date)}${if (busy) ", has tasks" else ""}").padding(vertical = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            formatWeekday(date.dayOfWeek), style = MaterialTheme.typography.labelSmall,
            color = if (chosen) skin.onBlue else skin.soft, maxLines = 1, softWrap = false,
        )
        Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium.merge(MaterialTheme.typography.labelLarge), color = strong, maxLines = 1)
        Box(Modifier.padding(top = Space.xs).size(Size.busyDot).background(if (!busy) Color.Transparent else if (chosen) skin.onBlue else skin.blue, Pill))
    }
}
