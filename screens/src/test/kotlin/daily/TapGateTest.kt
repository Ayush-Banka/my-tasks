package daily

import app.tidytasks.ui.components.TapGate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class TapGateTest {
    /** Whether each tap counts, given the time since the one before it. */
    private fun taps(vararg gaps: Int): List<Boolean> {
        val time = TestTimeSource()
        val gate = TapGate(time)
        return gaps.map { time += it.milliseconds; gate.allow() }
    }

    @Test fun `only the first of several quick taps counts`() = assertEquals(listOf(true, false, false, false), taps(0, 200, 200, 200))

    @Test fun `taps with a pause between them all count`() = assertEquals(listOf(true, true, true), taps(0, 350, 400))
}
