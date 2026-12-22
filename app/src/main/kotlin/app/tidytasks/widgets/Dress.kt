package app.tidytasks.widgets

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import app.tidytasks.R
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.ThemeChoice

/** A picture as the phone's own mode has it, and in the two modes that can be chosen in the app. */
enum class Picture(val asPhone: Int, val light: Int, val dark: Int) {
    GLASS(R.drawable.widget_glass, R.drawable.widget_glass_light, R.drawable.widget_glass_dark),
    PLAIN(R.drawable.widget_plain, R.drawable.widget_plain_light, R.drawable.widget_plain_dark),
    LINE(R.drawable.widget_line, R.drawable.widget_line_light, R.drawable.widget_line_dark),
    OPEN(R.drawable.widget_bead, R.drawable.widget_bead_light, R.drawable.widget_bead_dark),
    LATE(R.drawable.widget_bead_late, R.drawable.widget_bead_late_light, R.drawable.widget_bead_late_dark),
    DONE(R.drawable.widget_bead_done, R.drawable.widget_bead_done_light, R.drawable.widget_bead_done_dark),
    ADD(R.drawable.widget_add, R.drawable.widget_add_light, R.drawable.widget_add_dark),
    PIECE_DONE(R.drawable.widget_piece_done, R.drawable.widget_piece_done_light, R.drawable.widget_piece_done_dark),
    PIECE_LEFT(R.drawable.widget_piece_left, R.drawable.widget_piece_left_light, R.drawable.widget_piece_left_dark),
}

/** Gives a widget the style and the light or dark that is chosen in the app. By default it changes together with the phone. */
class Dress(private val context: Context, settings: Settings) {
    private val dark: Boolean? = when (settings.theme) {
        ThemeChoice.SYSTEM -> null
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    private val colors: Context = if (dark == null) context else context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        },
    )

    val surface: Int = resource(if (settings.look == Look.GLASS) Picture.GLASS else Picture.PLAIN)

    private fun resource(picture: Picture): Int = when (dark) {
        null -> picture.asPhone
        false -> picture.light
        true -> picture.dark
    }

    fun picture(views: RemoteViews, id: Int, picture: Picture) = views.setImageViewResource(id, resource(picture))
    fun start(views: RemoteViews, text: Int, picture: Picture) = views.setTextViewCompoundDrawablesRelative(text, resource(picture), 0, 0, 0)
    fun background(views: RemoteViews, id: Int, picture: Picture) = views.setInt(id, "setBackgroundResource", resource(picture))

    fun text(views: RemoteViews, id: Int, color: Int) {
        // Older phones cannot be told a colour for both modes. There it changes the next time the widget is drawn.
        if (dark == null && Build.VERSION.SDK_INT >= 31) views.setColor(id, "setTextColor", color) else views.setTextColor(id, colors.getColor(color))
    }
}
