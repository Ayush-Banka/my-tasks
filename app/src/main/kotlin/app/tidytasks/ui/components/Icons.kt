package app.tidytasks.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.tidytasks.core.model.Settings
import java.time.Clock

/** The app's own line icons, drawn on a 24 grid with one stroke weight. */
object TidyIcons {
    val Today = icon(
        "M12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8M12 3v1.5M12 19.5v1.5M3 12h1.5M19.5 12h1.5M5.6 5.6l1.1 1.1M17.3 17.3l1.1 1.1M18.4 5.6l-1.1 1.1M6.7 17.3l-1.1 1.1",
    )
    val Overview = icon("M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01")
    val Add = icon("M12 5v14M5 12h14", 2.2f)
    val Check = icon("M6 12.5l4 4 8-9", 2.4f)
    val Close = icon("M6 6l12 12M18 6L6 18")
    val Back = icon("M14.5 5.5L8 12l6.5 6.5", 2.2f)
    val Next = icon("M9.5 5.5L16 12l-6.5 6.5", 2f)
    val Down = icon("M6 9l6 6 6-6")
    val Search = icon("M10.5 4.5a6 6 0 1 0 0 12 6 6 0 1 0 0-12M15 15l5 5")
    val Filter = icon(
        "M4 8h9M17 8h3M4 16h3M11 16h9M15 5.8a2.2 2.2 0 1 0 0 4.4 2.2 2.2 0 1 0 0-4.4M9 13.8a2.2 2.2 0 1 0 0 4.4 2.2 2.2 0 1 0 0-4.4",
    )
    val Bell = icon("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5h4")
    val Alarm = icon("M12 6a7 7 0 1 0 0 14 7 7 0 1 0 0-14M12 9.5V13l2.5 1.5M4 6.5L7 4M20 6.5L17 4")
    val Snooze = icon("M9 9h6l-6 7h6M4 4.5h3.5L4 8.5h3.5M17 15.5h3.5L17 19.5h3.5")
    val Moon = icon("M19.5 14.2A7.8 7.8 0 0 1 9.8 4.5a7.8 7.8 0 1 0 9.7 9.7z")
    val Tune = icon("M9 17.5V6l10-2v11.5M9 17.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0M19 15.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0")
    val Buzz = icon("M8.5 5h7v14h-7zM5 9v6M2.5 10.5v3M19 9v6M21.5 10.5v3")
    val Play = icon("M8.5 6.5v11l9-5.5z")
    val Pause = icon("M9 7v10M15 7v10")
    val More = icon("M5 12h.01M12 12h.01M19 12h.01", 2.8f)
    val Download = icon("M12 4v11M7 10.5l5 5 5-5M5 19.5h14")
    val Edit = icon("M5 19l1-4L16 5l3 3L9 18z")
    val Settings = icon(
        "M10.1 6.0L10.5 3.5L13.5 3.5L13.9 6.0L14.9 6.4L17.0 5.0L19.0 7.0L17.6 9.1L18.0 10.1L20.5 10.5L20.5 13.5L18.0 13.9L17.6 14.9L19.0 17.0L17.0 19.0L14.9 17.6" +
            "L13.9 18.0L13.5 20.5L10.5 20.5L10.1 18.0L9.1 17.6L7.0 19.0L5.0 17.0L6.4 14.9L6.0 13.9L3.5 13.5L3.5 10.5L6.0 10.1L6.4 9.1L5.0 7.0L7.0 5.0L9.1 6.4z" +
            "M12 9.2a2.8 2.8 0 1 0 0 5.6 2.8 2.8 0 1 0 0-5.6",
    )
    val Duplicates = icon("M8.5 8.5h11v11h-11zM15.5 8.5v-4h-11v11h4")
    val Calendar = icon("M4 6.5h16v13H4zM4 10.5h16M8 4v4M16 4v4")
    val Clock = icon("M12 4a8 8 0 1 0 0 16 8 8 0 1 0 0-16M12 8v4.5l3 2")
    val Flag = icon("M6 20V5h11l-2.5 4L17 13H6")
    val Folder = icon("M4 6.5h6l2 2.5h8v9.5H4z")
    val Delete = icon("M5 7h14M9.5 7V4.5h5V7M7 7l1 12.5h8L17 7M10.5 11v5M13.5 11v5")
    val Paste = icon("M8 6H5.5v14h13V6H16M9 4.5h6v3.5H9zM9 12.5h6M9 16h4")
    val Notes = icon("M5 6h14M5 11h14M5 16h8")

    private fun icon(path: String, weight: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = weight,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
