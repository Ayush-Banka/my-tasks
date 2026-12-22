package app.tidytasks.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import app.tidytasks.R
import app.tidytasks.Taps
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Glance
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.rules.glance
import app.tidytasks.core.rules.isOverdue
import app.tidytasks.core.rules.nextChange
import app.tidytasks.core.store.AppState
import app.tidytasks.reminders.ReminderReceiver
import app.tidytasks.ui.components.formatLongDate
import app.tidytasks.ui.components.formatShortDate
import app.tidytasks.ui.components.formatTime
import kotlin.math.max

/**
 * Draws the four widgets. The home screen shows them, not this app, so they are made from Android's own simple parts and
 * change only when they are drawn again: after every change to the tasks, and when the time makes a task late or a day end.
 */
class Widgets(private val context: Context) {
    // Null on the few devices that have no widgets.
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val taps = Taps(context)

    private val kinds: Map<Class<out Widget>, (Look, Size) -> RemoteViews> = mapOf(
        NextWidget::class.java to ::next, LeftWidget::class.java to ::left, WideWidget::class.java to ::wide, DayWidget::class.java to ::day,
    )

    /** What there is to show and what it is drawn with. */
    private class Look(val glance: Glance, val now: Moment, val dress: Dress)
    private class Size(val height: Int)

    fun show(state: AppState.Ready) {
        val manager = manager ?: return
        val placed = kinds.mapValues { (kind, _) -> manager.getAppWidgetIds(ComponentName(context, kind)) }
        val wake = taps.act(ReminderReceiver.LOOK)
        if (placed.values.all { it.isEmpty() }) return alarms.cancel(wake)
        val look = Look(state.groups.glance(state.now), state.now, Dress(context, state.settings))
        for ((kind, ids) in placed) for (id in ids) manager.updateAppWidget(id, draw(kinds.getValue(kind), look, manager.getAppWidgetOptions(id)))
        // Does not wake a sleeping phone: nobody is looking then, and it comes as soon as the screen is on.
        alarms.set(AlarmManager.RTC, nextChange(state.tasks.values, state.now).toEpochMilli(), wake)
    }

    /** The home screen says how high a widget is when the phone is upright and when it lies on its side. */
    private fun draw(kind: (Look, Size) -> RemoteViews, look: Look, options: Bundle): RemoteViews {
        val upright = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val onItsSide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        if (upright == 0 || onItsSide == 0) return kind(look, Size(USUAL_HEIGHT))
        return RemoteViews(kind(look, Size(onItsSide)), kind(look, Size(upright)))
    }

    private fun page(layout: Int, look: Look) = RemoteViews(context.packageName, layout).also {
        it.setInt(android.R.id.background, "setBackgroundResource", look.dress.surface)
        it.setOnClickPendingIntent(android.R.id.background, taps.today())
    }

    private fun next(look: Look, size: Size): RemoteViews {
        val views = page(R.layout.widget_next, look)
        val dress = look.dress
        val task = look.glance.next.firstOrNull()
        val late = task != null && isOverdue(task, look.now)
        dress.start(views, R.id.time, if (task == null) Picture.DONE else if (late) Picture.LATE else Picture.OPEN)
        views.setTextViewText(R.id.time, task?.let { whenText(it, look) } ?: "Today")
        dress.text(views, R.id.time, if (late) R.color.widget_red else R.color.widget_blue)
        views.setTextViewText(R.id.title, task?.title ?: freeText(look.glance))
        dress.text(views, R.id.title, R.color.widget_ink)
        views.setInt(R.id.title, "setMaxLines", max(1, ((size.height - 32 - 33 - 17 * scale) / (21 * scale)).toInt()))
        val left = look.glance.left
        views.setTextViewText(R.id.count, if (left == 0) "" else if (left == 1) "Your only task left" else "Next of $left tasks")
        dress.text(views, R.id.count, R.color.widget_soft)
        if (task != null) views.setOnClickPendingIntent(android.R.id.background, taps.task(task.id))
        return views
    }

    private fun left(look: Look, size: Size): RemoteViews {
        val views = page(R.layout.widget_left, look)
        val glance = look.glance
        views.setTextViewText(R.id.number, "${glance.left}")
        look.dress.text(views, R.id.number, R.color.widget_ink)
        views.setTextViewText(R.id.count, "to do today")
        look.dress.text(views, R.id.count, R.color.widget_ink)
        views.setTextViewText(R.id.late, lateText(glance))
        views.setViewVisibility(R.id.late, if (glance.late.isEmpty() || size.height < LOW) View.GONE else View.VISIBLE)
        look.dress.text(views, R.id.late, R.color.widget_red)
        addButton(views, look)
        views.removeAllViews(R.id.pieces)
        val all = glance.left + glance.done.size
        val pieces = all.coerceAtMost(MOST_PIECES)
        // A day too full for a piece each still never looks finished before it is.
        val full = if (all == 0) 0 else glance.done.size * pieces / all
        repeat(pieces) {
            val piece = RemoteViews(context.packageName, R.layout.widget_piece)
            look.dress.background(piece, R.id.piece, if (it < full) Picture.PIECE_DONE else Picture.PIECE_LEFT)
            views.addView(R.id.pieces, piece)
        }
        return views
    }

    private fun wide(look: Look, size: Size) = list(R.layout.widget_wide, look, look.glance.next, size)
    private fun day(look: Look, size: Size) = list(R.layout.widget_day, look, look.glance.whole, size)

    /** As many tasks as there is room for. When some are left out, the last line says how many. */
    private fun list(layout: Int, look: Look, tasks: List<Task>, size: Size): RemoteViews {
        val views = page(layout, look)
        val glance = look.glance
        views.setTextViewText(R.id.date, formatLongDate(glance.date))
        look.dress.text(views, R.id.date, R.color.widget_ink)
        val count = if (glance.left == 0) "Nothing left to do" else "${glance.left} to do"
        views.setTextViewText(R.id.count, if (glance.late.isEmpty()) count else "$count, ${lateText(glance)}")
        look.dress.text(views, R.id.count, R.color.widget_soft)
        addButton(views, look)
        views.removeAllViews(R.id.rows)
        val room = max(1, ((size.height - 20 - max(48f, 38 * scale)) / ROW_HEIGHT).toInt())
        // The wide widget is about what comes next, so there it is enough that the line above counts the rest.
        val shown = if (tasks.size > room && layout == R.layout.widget_day && room > 1) room - 1 else room
        tasks.take(shown).forEach { views.addView(R.id.rows, row(it, look)) }
        if (shown < room && tasks.size > shown) {
            views.addView(R.id.rows, line(R.layout.widget_more, R.id.more, "${tasks.size - shown} more", R.color.widget_soft, look))
        }
        if (tasks.isEmpty()) views.addView(R.id.rows, line(R.layout.widget_free, R.id.free, freeText(glance), R.color.widget_ink, look))
        return views
    }

    private fun line(layout: Int, id: Int, text: String, color: Int, look: Look) = RemoteViews(context.packageName, layout).also {
        it.setTextViewText(id, text)
        look.dress.text(it, id, color)
    }

    private fun row(task: Task, look: Look): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_row)
        val late = isOverdue(task, look.now)
        views.setTextViewText(R.id.time, whenText(task, look))
        look.dress.text(views, R.id.time, if (late) R.color.widget_red else R.color.widget_soft)
        look.dress.background(views, R.id.line, Picture.LINE)
        look.dress.picture(views, R.id.bead, if (task.isCompleted) Picture.DONE else if (late) Picture.LATE else Picture.OPEN)
        views.setTextViewText(R.id.title, task.title)
        look.dress.text(views, R.id.title, if (task.isCompleted) R.color.widget_soft else R.color.widget_ink)
        views.setOnClickPendingIntent(R.id.row, taps.task(task.id))
        views.setOnClickPendingIntent(R.id.tick, taps.act(if (task.isCompleted) ReminderReceiver.NOT_DONE else ReminderReceiver.DONE, task.id))
        views.setContentDescription(R.id.tick, (if (task.isCompleted) "Mark as not done: " else "Mark as done: ") + task.title)
        return views
    }

    private fun addButton(views: RemoteViews, look: Look) {
        look.dress.picture(views, R.id.add, Picture.ADD)
        views.setOnClickPendingIntent(R.id.add, taps.add())
    }

    private fun whenText(task: Task, look: Look): String {
        val date = task.dueDate
        val time = task.dueTime
        return when {
            task.isCompleted -> "Done"
            date != null && date != look.now.date -> formatShortDate(date, look.now.date)
            time != null -> formatTime(time)
            else -> "Any time"
        }
    }

    private fun lateText(glance: Glance) = when (glance.late.size) { 0 -> ""; 1 -> "1 is late"; else -> "${glance.late.size} are late" }
    private fun freeText(glance: Glance) = if (glance.done.isEmpty()) "Nothing due today" else "Everything for today is done"

    private val scale: Float get() = context.resources.configuration.fontScale

    private companion object {
        const val USUAL_HEIGHT = 160
        const val ROW_HEIGHT = 40

        /** Below this only the number and the + button have room. */
        const val LOW = 130
        const val MOST_PIECES = 10
    }
}
