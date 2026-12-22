package app.tidytasks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.rules.newTask
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.Notice
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.bulk.BulkPasteScreen
import app.tidytasks.ui.components.Bead
import app.tidytasks.ui.components.LocalBusyDays
import app.tidytasks.ui.components.LocalTapGate
import app.tidytasks.ui.components.MessageScreen
import app.tidytasks.ui.components.OverlayHost
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.TapGate
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.duplicates.CompareScreen
import app.tidytasks.ui.duplicates.DuplicatesScreen
import app.tidytasks.ui.editor.EditorSheet
import app.tidytasks.ui.overview.OverviewScreen
import app.tidytasks.ui.projects.OneProjectScreen
import app.tidytasks.ui.projects.ProjectsScreen
import app.tidytasks.ui.search.SearchScreen
import app.tidytasks.ui.settings.NotificationsScreen
import app.tidytasks.ui.settings.RecentlyDeletedScreen
import app.tidytasks.ui.settings.SettingsScreen
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Layers
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TidyTheme
import app.tidytasks.ui.theme.floating
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.theme.sky
import app.tidytasks.ui.today.TodayScreen
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** The whole app below the operating system: theme, current screen, tabs, notices and the editor. */
@Composable
fun AppRoot(store: TaskStore, systemDark: Boolean, nav: Navigator = rememberNavigator(), onDarkChange: (Boolean) -> Unit = {}) {
    val state by store.state.collectAsState()
    val notice by store.notices.collectAsState()
    val settings = (state as? AppState.Ready)?.settings
    val dark = (settings?.theme ?: ThemeChoice.SYSTEM).isDark(systemDark)
    LaunchedEffect(dark) { onDarkChange(dark) }
    LocalBackHandler.current(nav.canGoBack || nav.day != null) { if (nav.canGoBack) nav.back() else nav.day = null }

    TidyTheme(dark, glass = (settings?.look ?: Look.GLASS) == Look.GLASS) {
        CompositionLocalProvider(LocalTapGate provides remember { TapGate() }, LocalBusyDays provides rememberBusyDays(state)) {
            OverlayHost {
                when (val s = state) {
                    AppState.Loading -> Plain { LoadingScreen() }
                    is AppState.Failed -> Plain { MessageScreen("Your tasks could not be opened", s.problem.message, "Try again") { store.start() } }
                    is AppState.Ready -> Ready(s, store, nav, notice)
                }
            }
        }
    }
}

@Composable
private fun rememberBusyDays(state: AppState): Set<LocalDate> {
    val tasks = (state as? AppState.Ready)?.tasks ?: return emptySet()
    return remember(tasks) { tasks.values.filter { it.isActive }.mapNotNullTo(mutableSetOf()) { it.dueDate } }
}

internal fun ThemeChoice.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeChoice.SYSTEM -> systemDark
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

@Composable
private fun Plain(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().sky(skin).windowInsetsPadding(WindowInsets.safeDrawing)) { content() }

@Composable
private fun Ready(state: AppState.Ready, store: TaskStore, nav: Navigator, notice: Notice?) {
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // The tabs give their space to the list while the keyboard is up.
    val dock = !typing && (nav.current in MainScreens || nav.current is Screen.OneProject)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    val room = if (dock) Size.dockRoom + bottom.asPaddingValues().calculateBottomPadding() else Size.noticeRoom
    // Keeps each screen's scroll position and filters while another screen is showing.
    val screens = rememberSaveableStateHolder()
    Layers(
        Modifier.fillMaxSize(),
        over = {
            Column(Modifier.align(Alignment.BottomCenter).widthIn(max = Size.readableWidth).windowInsetsPadding(bottom)) {
                if (notice != null) NoticeBar(notice, store)
                if (dock) Dock(state, nav)
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().sky(skin).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .then(if (dock) Modifier else Modifier.windowInsetsPadding(bottom)),
        ) {
            val screen = nav.current
            CompositionLocalProvider(LocalBottomRoom provides room) {
                screens.SaveableStateProvider(screen.toString()) {
                    when (screen) {
                        Screen.Today -> TodayScreen(state, store, nav)
                        Screen.Overview -> OverviewScreen(state, store, nav)
                        Screen.Projects -> ProjectsScreen(state, store, nav)
                        is Screen.OneProject -> OneProjectScreen(screen.id, state, store, nav)
                        Screen.Search -> SearchScreen(state, store, nav)
                        Screen.Duplicates -> DuplicatesScreen(state, store, nav)
                        is Screen.Compare -> CompareScreen(screen.taskIds, state, store, nav)
                        Screen.BulkPaste -> BulkPasteScreen(state, store, nav)
                        Screen.Settings -> SettingsScreen(state, store, nav)
                        Screen.Notifications -> NotificationsScreen(state, store, nav)
                        Screen.RecentlyDeleted -> RecentlyDeletedScreen(state, store, nav)
                    }
                }
            }
        }
    }
    nav.editor?.let { EditorSheet(it, state, store, onClose = nav::closeEditor, onPasteList = { nav.closeEditor(); nav.open(Screen.BulkPaste) }) }
}

/** Says what is happening, but only if opening takes long enough to notice. */
@Composable
private fun LoadingScreen() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); slow = true }
    if (slow) MessageScreen("Opening your tasks", "This takes a moment the first time.")
}

/** The three main pages, and adding a task beside them, in thumb reach. It floats: the list goes on behind it. */
@Composable
private fun Dock(state: AppState.Ready, nav: Navigator) = BarText(1.2f) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        val current = nav.current
        Row(Modifier.weight(1f).floating(skin, MaterialTheme.shapes.extraLarge).selectableGroup().padding(Space.xs)) {
            DockTab("Today", TidyIcons.Today, current == Screen.Today) { nav.showMain(Screen.Today) }
            DockTab("Overview", TidyIcons.Overview, current == Screen.Overview) { nav.showMain(Screen.Overview) }
            DockTab("Projects", TidyIcons.Folder, current == Screen.Projects || current is Screen.OneProject) { nav.showMain(Screen.Projects) }
        }
        Box(
            Modifier.size(Size.bigRoundButton).lit(skin).clip(Pill).clickable(role = Role.Button) {
                nav.newTask(dueDate = if (current == Screen.Today) nav.day ?: state.now.date else null, projectId = (current as? Screen.OneProject)?.id)
            }.semantics { contentDescription = "Add task" },
            contentAlignment = Alignment.Center,
        ) { Icon(TidyIcons.Add, contentDescription = null, Modifier.size(Size.iconLarge + Space.xs), tint = skin.onBlue) }
    }
}

@Composable
private fun RowScope.DockTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) skin.blue else skin.soft
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier.weight(1f).then(if (selected) Modifier.pane(skin, shape) else Modifier).clip(shape)
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = Size.tallRow).padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(Size.icon), tint = color)
        Text(label, Modifier.padding(top = Space.xs / 2), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, softWrap = false)
    }
}

/** Confirms what happened and offers Undo. Stays longer for people using a screen reader. */
@Composable
private fun NoticeBar(notice: Notice, store: TaskStore, modifier: Modifier = Modifier) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(notice.id) {
        delay(accessibility?.calculateRecommendedTimeoutMillis(8_000, containsText = true, containsControls = true) ?: 8_000)
        store.dismissNotice(notice.id)
    }
    val shape = MaterialTheme.shapes.extraLarge
    val whole = modifier.fillMaxWidth().padding(horizontal = Space.l).padding(top = Space.s, bottom = Space.xs).floating(skin, shape).clip(shape)
        .semantics { liveRegion = LiveRegionMode.Polite }
    val words = @Composable { textModifier: Modifier ->
        Text(
            notice.text, textModifier.padding(vertical = Space.m), style = MaterialTheme.typography.bodyLarge,
            color = if (notice.isProblem) skin.red else skin.ink, maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
    }
    val answers = @Composable {
        if (notice.undo != null) TextAction({ store.undo(notice) }) { Text("Undo") }
        RoundButton(TidyIcons.Close, "Dismiss", { store.dismissNotice(notice.id) }, bare = true)
    }
    if (largeText()) {
        Column(whole.padding(start = Space.l, end = Space.xs, bottom = Space.xs)) {
            words(Modifier)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { answers() }
        }
    } else {
        Row(whole.padding(start = Space.l, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            if (!notice.isProblem) Bead(on = true, Modifier.padding(end = Space.m), size = Size.icon)
            words(Modifier.weight(1f))
            answers()
        }
    }
}
