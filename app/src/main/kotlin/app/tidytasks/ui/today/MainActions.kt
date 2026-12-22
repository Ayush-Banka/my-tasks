package app.tidytasks.ui.today

import androidx.compose.runtime.Composable
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.TidyIcons

/** The header actions that the main pages share. Overview has a search field of its own. */
@Composable
internal fun MainActions(nav: Navigator, search: Boolean = true) {
    if (search) RoundButton(TidyIcons.Search, "Search everything", { nav.open(Screen.Search) })
    RoundButton(TidyIcons.Settings, "Settings", { nav.open(Screen.Settings) })
}
