package app.tidytasks.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import app.tidytasks.TidyTasksApp
import app.tidytasks.core.store.AppState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Android asks for a widget to be drawn when it is placed, when it changes size and after a restart. */
sealed class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context)

    private fun draw(context: Context) {
        val app = context.applicationContext as TidyTasksApp
        val finished = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(LONGEST_MILLIS) {
                    app.store.state.first { it is AppState.Ready }
                    app.drawWidgets()
                }
            } finally {
                finished.finish()
            }
        }
    }

    private companion object { const val LONGEST_MILLIS = 9_000L }
}

class NextWidget : Widget()
class LeftWidget : Widget()
class WideWidget : Widget()
class DayWidget : Widget()
