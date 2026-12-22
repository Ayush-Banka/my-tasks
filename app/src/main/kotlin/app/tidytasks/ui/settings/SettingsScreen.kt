package app.tidytasks.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.NavRow
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.RowDivider
import app.tidytasks.ui.components.SectionTitle
import app.tidytasks.ui.components.Segments
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.updates.UpdateSettings

private const val BUILDER_PAGE = "https://www.linkedin.com/in/ayush-banka/"

@Composable
fun SettingsScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    val phone = LocalPhone.current
    val settings = state.settings
    Page("Settings", nav::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(Space.s))
            Panel {
                NavRow(TidyIcons.Bell, "Notifications", if (settings.reminders.on) "On" else "Off") { nav.open(Screen.Notifications) }
                RowDivider()
                NavRow(TidyIcons.Paste, "Paste a list", null) { nav.open(Screen.BulkPaste) }
                RowDivider()
                NavRow(TidyIcons.Delete, "Recently deleted", state.deleted.size.toString()) { nav.open(Screen.RecentlyDeleted) }
            }

            SectionTitle("Style")
            Segments(Look.entries.map { it to it.label }, settings.look, store::setLook, Modifier.padding(horizontal = Space.l))
            SectionTitle("Light or dark")
            Segments(ThemeChoice.entries.map { it to it.label }, settings.theme, store::setTheme, Modifier.padding(horizontal = Space.l)) { it.icon }
            SectionTitle("List spacing")
            Segments(Density.entries.map { it to it.label }, settings.density, store::setDensity, Modifier.padding(horizontal = Space.l))

            SectionTitle("Your data")
            Panel {
                Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    YOUR_DATA.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }

            SectionTitle("About")
            phone.updates?.let { UpdateSettings(it, phone.version) }
            MadeBy { phone.open(BUILDER_PAGE) }
            Spacer(Modifier.height(Size.noticeRoom))
        }
    }
}

/** The last line of the page. Opens the page of the person who made the app. */
@Composable
private fun ColumnScope.MadeBy(onOpen: () -> Unit) {
    TextAction(onOpen, Modifier.align(Alignment.CenterHorizontally).padding(top = Space.l)) { Text("Made by Ayush Banka") }
}

private val Look.label: String
    get() = when (this) {
        Look.GLASS -> "Glass"
        Look.NORMAL -> "Normal"
    }

private val ThemeChoice.label: String
    get() = when (this) {
        ThemeChoice.SYSTEM -> "System"
        ThemeChoice.LIGHT -> "Light"
        ThemeChoice.DARK -> "Dark"
    }

private val ThemeChoice.icon: ImageVector
    get() = when (this) {
        ThemeChoice.SYSTEM -> TidyIcons.Filter
        ThemeChoice.LIGHT -> TidyIcons.Today
        ThemeChoice.DARK -> TidyIcons.Moon
    }

private val Density.label: String
    get() = when (this) {
        Density.COMFORTABLE -> "Comfortable"
        Density.COMPACT -> "Compact"
    }

/** Facts only. Each one is decided by the manifest, the updater and the backup rules, so change them together. */
private val YOUR_DATA = listOf(
    "Your tasks are stored only on this phone, in the app's private storage.",
    "The app uses the internet for one thing: to look for its own updates and download them. It never sends your tasks anywhere.",
    "Android may include them in its own encrypted backup, or when you move to a new phone.",
    "Uninstalling the app deletes them from this phone.",
)
