package app.tidytasks

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.tidytasks.core.store.AppState
import app.tidytasks.reminders.taskAddress
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Phone
import app.tidytasks.ui.Screen
import app.tidytasks.ui.rememberNavigator
import app.tidytasks.ui.theme.LocalCanBlur
import app.tidytasks.ui.theme.LocalLetters
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val app get() = application as TidyTasksApp

    /** What a reminder or a widget asked for, until the pages have gone there. */
    private var asked by mutableStateOf<Intent?>(null)

    val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { app.phone.lookAgain() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After the phone is turned, or when the app is opened again from the list of recent ones, the intent has been dealt with.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) asked = intent
        setContent {
            PhoneParts(app.phone) {
                NoAutofill()
                val nav = rememberNavigator()
                LaunchedEffect(asked) {
                    val intent = asked ?: return@LaunchedEffect
                    app.store.state.first { it is AppState.Ready }
                    go(nav, intent)
                    asked = null
                }
                AppRoot(app.store, systemDark = isSystemInDarkTheme(), nav, onDarkChange = ::matchSystemBars)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        asked = intent
    }

    private fun go(nav: Navigator, intent: Intent) {
        val state = app.store.state.value as? AppState.Ready ?: return
        when (intent.action) {
            OPEN_TASK -> {
                val id = intent.data?.schemeSpecificPart
                if (state.tasks[id]?.isDeleted == false) nav.edit(id.orEmpty())
            }
            ADD_TASK -> nav.newTask(state.now.date)
            TODAY -> nav.showMain(Screen.Today)
        }
    }

    override fun onStart() {
        super.onStart()
        app.phone.activity = this
        // Midnight may have passed, or the phone may have changed timezone, while the app was away.
        app.store.refreshNow()
        app.phone.lookAgain()
        app.updates.resume()
        app.updates.checkQuietly()
    }

    override fun onStop() {
        super.onStop()
        app.phone.stopPlaying()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (app.phone.activity === this) app.phone.activity = null
    }

    companion object {
        private const val OPEN_TASK = "app.tidytasks.OPEN_TASK"
        private const val ADD_TASK = "app.tidytasks.ADD_TASK"
        private const val TODAY = "app.tidytasks.TODAY"

        fun openTask(context: Context, id: String): Intent = Intent(context, MainActivity::class.java).setAction(OPEN_TASK).setData(taskAddress(id))
        fun addTask(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ADD_TASK)
        fun openToday(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(TODAY)
    }
}

/** Keeps the clock and battery readable when the app's own light or dark setting differs from the phone's. */
fun ComponentActivity.matchSystemBars(dark: Boolean) {
    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}

private val LETTERS = FontFamily(
    Font(R.font.overused_grotesk_regular, FontWeight.Normal), Font(R.font.overused_grotesk_medium, FontWeight.Medium),
    Font(R.font.overused_grotesk_semibold, FontWeight.SemiBold),
)

/** Gives the pages what only Android has. */
@Composable
fun PhoneParts(phone: Phone, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalBackHandler provides { enabled, onBack -> BackHandler(enabled, onBack) },
        LocalLetters provides LETTERS,
        LocalCanBlur provides (Build.VERSION.SDK_INT >= 31),
        LocalPhone provides phone,
        content = content,
    )
}

/** Tells the phone that nothing in this window is for its autofill service. */
@Composable
private fun NoAutofill() {
    val view = LocalView.current
    SideEffect { view.rootView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS }
}
