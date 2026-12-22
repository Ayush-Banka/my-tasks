package theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.tidytasks.ui.theme.DarkColors
import app.tidytasks.ui.theme.LightColors
import kotlin.test.Test
import kotlin.test.assertTrue

/** Text needs 4.5:1 and outlines of controls 3:1 against what they sit on (WCAG 2.2 AA). */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun check(name: String, scheme: ColorScheme) {
        val surfaces = mapOf(
            "background" to scheme.background, "container" to scheme.surfaceContainer,
            "high" to scheme.surfaceContainerHigh, "variant" to scheme.surfaceVariant,
        )
        val text = mapOf("ink" to scheme.onSurface, "muted" to scheme.onSurfaceVariant, "accent" to scheme.primary, "error" to scheme.error)
        for ((s, surface) in surfaces) {
            for ((t, colour) in text) assertTrue(ratio(colour, surface) >= 4.5f, "$name: $t on $s is ${ratio(colour, surface)}")
            assertTrue(ratio(scheme.outline, surface) >= 3f, "$name: outline on $s is ${ratio(scheme.outline, surface)}")
        }
        val pairs = mapOf(
            "button" to (scheme.onPrimary to scheme.primary), "chip" to (scheme.onPrimaryContainer to scheme.primaryContainer),
            "delete button" to (scheme.onError to scheme.error), "error box" to (scheme.onErrorContainer to scheme.errorContainer),
            "notice" to (scheme.inverseOnSurface to scheme.inverseSurface), "undo" to (scheme.inversePrimary to scheme.inverseSurface),
        )
        for ((p, c) in pairs) assertTrue(ratio(c.first, c.second) >= 4.5f, "$name: $p is ${ratio(c.first, c.second)}")
    }

    @Test fun `light colours are readable`() = check("light", LightColors)
    @Test fun `dark colours are readable`() = check("dark", DarkColors)
}
