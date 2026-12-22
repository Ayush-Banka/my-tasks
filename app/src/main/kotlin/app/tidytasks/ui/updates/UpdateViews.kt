package app.tidytasks.ui.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import app.tidytasks.core.updates.UpdateState
import app.tidytasks.core.updates.Updates
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.NavRow
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.RowDivider
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import java.util.Locale

/** A newer version, offered on the main pages until it is taken or put off. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val updates = LocalPhone.current.updates ?: return
    val shown by updates.banner.collectAsState()
    val state by updates.state.collectAsState()
    if (!shown || state is UpdateState.None || state == UpdateState.Checking) return
    val shape = MaterialTheme.shapes.large
    Column(modifier.fillMaxWidth().padding(vertical = Space.xs).pane(skin, shape).padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.m)) {
        Offer(state, updates, mayPutOff = true)
    }
}

/** The same in Settings, where it can also be asked for. */
@Composable
fun UpdateSettings(updates: Updates, version: String) {
    val state by updates.state.collectAsState()
    Panel(Modifier.padding(bottom = Space.s)) {
        val said = when (val s = state) {
            is UpdateState.None -> if (s.checked) "You have the newest version" else null
            UpdateState.Checking -> "Checking"
            is UpdateState.Failed -> s.problem.message.takeIf { s.release == null }
            else -> null
        }
        NavRow(TidyIcons.Download, "Check for updates", "Version $version", words = said) { updates.check() }
        if (state.hasRelease) {
            RowDivider()
            Column(Modifier.padding(Space.l)) { Offer(state, updates, mayPutOff = false) }
        }
    }
}

private val UpdateState.hasRelease: Boolean
    get() = when (this) {
        is UpdateState.None, UpdateState.Checking -> false
        is UpdateState.Failed -> release != null
        else -> true
    }

@Composable
private fun Offer(state: UpdateState, updates: Updates, mayPutOff: Boolean) {
    when (state) {
        is UpdateState.Available -> Words("Version ${state.release.name} is ready", state.release.notes.ifEmpty { "Your tasks stay as they are." })
        is UpdateState.Downloading -> {
            Words("Downloading version ${state.release.name}", "${megabytes(state.done)} of ${megabytes(state.release.size)} MB", announced = false)
            val share = (state.done.toFloat() / state.release.size).coerceIn(0f, 1f)
            Box(
                Modifier.padding(top = Space.m).fillMaxWidth().height(Size.progressBar).background(skin.well, Pill)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f) },
            ) { if (share > 0f) Box(Modifier.fillMaxWidth(share).fillMaxHeight().lit(skin)) }
        }
        is UpdateState.NeedsPermission -> Words("One thing first", "Android asks you once to let My Tasks install its own updates. Turn it on, then come back here.")
        is UpdateState.Installing -> Words("Almost done", "Android asks you to confirm. The app then closes and is up to date when you open it again.")
        is UpdateState.Failed -> Words("The update is not installed", state.problem.message)
        is UpdateState.None, UpdateState.Checking -> return
    }
    Row(Modifier.fillMaxWidth().padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        val share = Modifier.weight(1f)
        if (state is UpdateState.Downloading) {
            SecondaryButton(updates::cancel, share) { Text("Cancel") }
            return@Row
        }
        if (mayPutOff) SecondaryButton(updates::later, share) { Text("Later") }
        when (state) {
            is UpdateState.NeedsPermission -> MainButton(updates::openPermission, share) { Text("Turn on") }
            is UpdateState.Available -> MainButton(updates::update, share) { Text("Update") }
            else -> MainButton(updates::update, share) { Text("Try again") }
        }
    }
}

/** [announced] is off for a number that changes many times a second, which nobody wants read out each time. */
@Composable
private fun Words(title: String, body: String, announced: Boolean = true) {
    Column(Modifier.semantics(mergeDescendants = true) { if (announced) liveRegion = LiveRegionMode.Polite }) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
    }
}

private fun megabytes(bytes: Long): String = String.format(Locale.getDefault(), "%.1f", bytes / 1_048_576.0)
