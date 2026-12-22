package daily

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput

private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

private val hasNumber = SemanticsMatcher("shows a number") { node -> node.config[SemanticsProperties.Text].any { it.text.toIntOrNull() != null } }

/** One of the four counts. The tabs in the dock have no number. */
fun SemanticsNodeInteractionsProvider.countTab(group: String): SemanticsNodeInteraction = onNode(hasRole(Role.Tab) and hasText(group) and hasNumber)

fun SemanticsNodeInteractionsProvider.countIn(group: String): Int =
    countTab(group).fetchSemanticsNode().config[SemanticsProperties.Text].firstNotNullOf { it.text.toIntOrNull() }

private val isSheet = SemanticsMatcher("is a sheet") { node -> SemanticsProperties.PaneTitle in node.config }

/** A button in the open sheet rather than one of the same name behind it. */
fun isPrimary(label: String) = hasText(label) and hasAnyAncestor(isSheet)

fun SemanticsNodeInteractionsProvider.titleField(): SemanticsNodeInteraction = onNode(hasSetTextAction() and hasText("Title"))

fun SemanticsNodeInteractionsProvider.searchField(): SemanticsNodeInteraction = onNode(hasSetTextAction() and hasContentDescription("Search tasks"))

/** A whole row or button, found by any text in it. */
fun row(title: String) = hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) and !hasSetTextAction()

fun checkbox(title: String) = hasContentDescription("Completed: $title")

/** The list of a page. The week above it scrolls sideways. */
fun mainList() = hasScrollToKeyAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

/** The round button that makes a new task. */
fun addButton() = hasContentDescription("Add task")

/** A detail of a task, such as its time, whatever it is set to. */
fun detail(name: String) = hasContentDescription("$name: ", substring = true)

fun SemanticsNodeInteractionsProvider.scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
    onNode(mainList()).performScrollToNode(matcher)
    return onNode(matcher)
}

fun SemanticsNodeInteractionsProvider.tapOutsideSheet() =
    onAllNodes(hasContentDescription("Close sheet")).onFirst().performTouchInput { click(Offset(centerX, 4f)) }
