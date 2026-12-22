package app.tidytasks.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Spacing steps. Every gap in the app is one of these. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Radius {
    val small = 12.dp
    val chosen = 18.dp
    val field = 20.dp
    val panel = 26.dp
    val tile = 28.dp
    val sheet = 34.dp
}

/** Smallest comfortable tap target. */
val TouchTarget = 48.dp

/** Every other fixed size in the app. Screens use these instead of writing their own numbers. */
object Size {
    val divider = 1.dp
    val iconSmall = 16.dp
    val icon = 20.dp
    val iconLarge = 24.dp
    val bead = 26.dp
    /** The time column of the day line, and where the line itself runs. */
    val timeColumn = 68.dp
    val dayLine = 89.dp
    val lineWidth = 2.dp
    val nowDot = 10.dp
    val nowRow = 34.dp
    val busyDot = 5.dp
    val button = 56.dp
    val roundButton = 44.dp
    val bigRoundButton = 62.dp
    val chip = 44.dp
    val segment = 46.dp
    val fieldRow = 52.dp
    /** Rows that lead somewhere, and the tabs at the bottom. */
    val tallRow = 56.dp
    val dayCell = 42.dp
    val tile = 158.dp
    val tileFill = 74.dp
    val progressBar = 12.dp
    val switchWidth = 54.dp
    val switchHeight = 32.dp
    val switchBead = 24.dp
    val grabWidth = 40.dp
    val grabHeight = 5.dp
    val wheelRow = 48.dp
    val wheelWidth = 64.dp
    val ringBell = 84.dp
    val ringSpread = 260.dp
    /** Room the tabs and a notice need at the bottom, so they never cover the last thing on a page. */
    val dockRoom = 112.dp
    val noticeRoom = 88.dp
    /** Below this height there is no room to keep buttons pinned under scrolling content. */
    val shortScreen = 440.dp
    /** Lines of text longer than this are hard to read, so content stops growing here on tablets. */
    val readableWidth = 600.dp
    /** Room for several lines in a notes or paste field. */
    val textArea = 112.dp
    val textAreaLarge = 220.dp
}

// One accent, a deep blue, on white or night blue. Red is only for overdue and for deleting.
val LightColors = lightColorScheme(
    primary = Color(0xFF2B3FD0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E6FB),
    onPrimaryContainer = Color(0xFF131A33),
    secondary = Color(0xFF2B3FD0),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E6FB),
    onSecondaryContainer = Color(0xFF131A33),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF131A33),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF131A33),
    surfaceVariant = Color(0xFFEBEDFA),
    onSurfaceVariant = Color(0xFF4A5473),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F3FC),
    surfaceContainerHighest = Color(0xFFEBEDFA),
    outline = Color(0xFF6F799B),
    outlineVariant = Color(0xFFD3D9EE),
    error = Color(0xFFB92B17),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE6E2),
    onErrorContainer = Color(0xFF74180B),
    inverseSurface = Color(0xFF131A33),
    inverseOnSurface = Color(0xFFF2F4FC),
    inversePrimary = Color(0xFFA3B3FF),
    surfaceTint = Color.Transparent,
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFA3B3FF),
    onPrimary = Color(0xFF0D1230),
    primaryContainer = Color(0xFF2A335C),
    onPrimaryContainer = Color(0xFFF2F4FC),
    secondary = Color(0xFFA3B3FF),
    onSecondary = Color(0xFF0D1230),
    secondaryContainer = Color(0xFF2A335C),
    onSecondaryContainer = Color(0xFFF2F4FC),
    background = Color(0xFF10131F),
    onBackground = Color(0xFFF2F4FC),
    surface = Color(0xFF10131F),
    onSurface = Color(0xFFF2F4FC),
    surfaceVariant = Color(0xFF262D49),
    onSurfaceVariant = Color(0xFFB4BCDA),
    surfaceContainerLowest = Color(0xFF0B0E18),
    surfaceContainerLow = Color(0xFF1C2134),
    surfaceContainer = Color(0xFF1C2134),
    surfaceContainerHigh = Color(0xFF222840),
    surfaceContainerHighest = Color(0xFF262D49),
    outline = Color(0xFF7F89B0),
    outlineVariant = Color(0xFF39415F),
    error = Color(0xFFFFA596),
    onError = Color(0xFF430C03),
    errorContainer = Color(0xFF4A211C),
    onErrorContainer = Color(0xFFFFDBD4),
    inverseSurface = Color(0xFFF2F4FC),
    inverseOnSurface = Color(0xFF131A33),
    inversePrimary = Color(0xFF2B3FD0),
    surfaceTint = Color.Transparent,
)

/** The app's own lettering. The phone and the screen tests load the same files, each in its own way. */
val LocalLetters = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

private fun type(letters: FontFamily): Typography {
    fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) =
        TextStyle(fontFamily = letters, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.em)
    return Typography(
        displayMedium = style(58, 64, FontWeight.SemiBold, -0.02f),
        displayLarge = style(58, 62, FontWeight.SemiBold, -0.026f),
        displaySmall = style(28, 34, FontWeight.SemiBold),
        headlineMedium = style(28, 34, FontWeight.SemiBold, -0.014f),
        headlineSmall = style(21, 27, FontWeight.SemiBold),
        titleLarge = style(22, 28, FontWeight.SemiBold, -0.012f),
        titleMedium = style(17, 22, FontWeight.Medium),
        titleSmall = style(15, 20, FontWeight.SemiBold),
        bodyLarge = style(16, 22),
        bodyMedium = style(14, 20),
        bodySmall = style(13, 18),
        labelLarge = style(16, 20, FontWeight.SemiBold),
        labelMedium = style(14, 18, FontWeight.Medium),
        labelSmall = style(12, 16, FontWeight.Medium),
    )
}

@Composable
fun TidyTheme(dark: Boolean, glass: Boolean = false, content: @Composable () -> Unit) {
    val letters = LocalLetters.current
    val canBlur = LocalCanBlur.current
    val skin = remember(dark, glass, canBlur) { Skin(dark, glass, canBlur) }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = remember(letters) { type(letters) },
        shapes = Shapes(
            extraSmall = RoundedCornerShape(Radius.small),
            small = RoundedCornerShape(Radius.small),
            medium = RoundedCornerShape(Radius.field),
            large = RoundedCornerShape(Radius.panel),
            extraLarge = RoundedCornerShape(Radius.sheet),
        ),
    ) {
        CompositionLocalProvider(
            LocalSkin provides skin,
            LocalIndication provides remember(skin) { PressShade(skin.ink) },
            LocalContentColor provides skin.ink,
            content = content,
        )
    }
}

/** From this text size on, words need the full width, so things side by side stack and symbols beside words go. */
@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.4f

/** Where text in bars stops growing, as in Android's own bars. */
private const val MAX_BAR_TEXT = 1.3f

/** For short labels side by side in a bar that is always in view: their text stops growing before the names are cut off. */
@Composable
fun BarText(most: Float = MAX_BAR_TEXT, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(most)), content)
}
