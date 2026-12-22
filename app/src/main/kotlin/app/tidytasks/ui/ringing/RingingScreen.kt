package app.tidytasks.ui.ringing

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Settings
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.formatDate
import app.tidytasks.ui.components.formatLongDate
import app.tidytasks.ui.components.formatTime
import app.tidytasks.ui.components.inSentence
import app.tidytasks.ui.isDark
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TidyTheme
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.theme.sky
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What the ringing page is about. [project] is the name of its project. */
data class Ringing(val title: String, val project: String?)

/** The ringing page on its own, in the style chosen in [settings]. */
@Composable
fun RingingRoot(
    ringing: Ringing, at: LocalDateTime, settings: Settings, systemDark: Boolean,
    onDone: () -> Unit, onAgain: () -> Unit, onStop: () -> Unit, onDarkChange: (Boolean) -> Unit = {},
) {
    val dark = settings.theme.isDark(systemDark)
    LaunchedEffect(dark) { onDarkChange(dark) }
    TidyTheme(dark, glass = settings.look == Look.GLASS) {
        Box(Modifier.fillMaxSize().sky(skin)) { RingingScreen(ringing, at, settings.reminders.againAfterMinutes, onDone, onAgain, onStop) }
    }
}

/**
 * Fills the screen while a reminder rings, over the lock screen too. The answers stay at the bottom, where a thumb reaches
 * them, and are in view at any text size.
 */
@Composable
private fun RingingScreen(ringing: Ringing, at: LocalDateTime, againMinutes: Int, onDone: () -> Unit, onAgain: () -> Unit, onStop: () -> Unit) {
    // Going back would leave it ringing with nothing on the screen to stop it.
    LocalBackHandler.current(true) { }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = Space.l)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = Space.xxl, bottom = Space.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BarText { Text(formatTime(at.toLocalTime()), style = MaterialTheme.typography.displayLarge, maxLines = 1) }
            Text(formatLongDate(at.toLocalDate()), style = MaterialTheme.typography.titleMedium, color = skin.soft, textAlign = TextAlign.Center)
            // With very large text the name of the task needs the room.
            if (largeText()) Spacer(Modifier.height(Space.xl)) else Bell(Modifier.padding(vertical = Space.l))
            Text(
                ringing.title, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive }, style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center, maxLines = RINGING_LINES, overflow = TextOverflow.Ellipsis,
            )
            if (ringing.project != null) {
                Text(ringing.project, Modifier.padding(top = Space.s), style = MaterialTheme.typography.titleMedium, color = skin.soft, textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.padding(bottom = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            MainButton(onDone, Modifier.fillMaxWidth()) { Text("Mark as done") }
            val again = @Composable { modifier: Modifier -> SecondaryButton(onAgain, modifier) { Text("In $againMinutes minutes") } }
            val stop = @Composable { modifier: Modifier -> SecondaryButton(onStop, modifier) { Text("Stop") } }
            if (largeText()) {
                again(Modifier.fillMaxWidth())
                stop(Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) { again(Modifier.weight(1.3f)); stop(Modifier.weight(1f)) }
            }
        }
    }
}

private const val RINGING_LINES = 4

/** Rings go out from the bell, slowly. Phones with animations turned off show them standing still. */
@Composable
private fun Bell(modifier: Modifier) {
    val skin = skin
    val moving = rememberInfiniteTransition()
    val along by moving.animateFloat(0f, 1f, infiniteRepeatable(tween(RING_MILLIS, easing = LinearEasing)))
    Box(
        modifier.size(Size.ringSpread).drawBehind {
            val inner = Size.ringBell.toPx() / 2
            val outer = size.minDimension / 2
            for (ring in 0 until RINGS) {
                val out = (ring + along) / RINGS
                drawCircle(skin.blue.copy(alpha = 0.5f * (1 - out)), inner + (outer - inner) * out, style = Stroke(Size.lineWidth.toPx()))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(Size.ringBell).lit(skin), contentAlignment = Alignment.Center) {
            Icon(TidyIcons.Bell, contentDescription = null, Modifier.size(Size.ringBell * 0.45f), tint = skin.onBlue)
        }
    }
}

private const val RINGS = 3
private const val RING_MILLIS = 2_400

/** What a notification says under the title of the task: how its time and this moment relate. */
fun reminderWords(date: LocalDate, time: LocalTime, now: LocalDateTime): String {
    val due = date.atTime(time)
    val at = formatTime(time)
    val day = when (date) {
        now.toLocalDate() -> ""
        else -> inSentence(formatDate(date, now.toLocalDate())) + " at "
    }
    return when {
        now >= due && now < due.plusMinutes(2) -> "It's $at"
        now < due -> if (day.isEmpty()) "Due at $at" else "Due $day$at"
        else -> if (day.isEmpty()) "Was due at $at" else "Was due $day$at"
    }
}
