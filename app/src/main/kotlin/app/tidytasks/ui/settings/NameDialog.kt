package app.tidytasks.ui.settings

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tidytasks.core.store.SaveResult
import app.tidytasks.ui.components.LONGEST_LINE
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TextBox
import app.tidytasks.ui.components.TwoButtons
import app.tidytasks.ui.components.rememberSaving

/** Asks for a project's name. It stays open, with the text and the reason, until the name is really saved. */
@Composable
fun NameDialog(title: String, initial: String, confirmLabel: String, save: suspend (String) -> SaveResult, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val saving = rememberSaving()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val submit = { saving.run({ save(name) }, onClose) }
    Sheet(
        title, onClose, question = true, mayClose = { !saving.running },
        footer = {
            TwoButtons(
                quiet = { SecondaryButton(onClose, it, enabled = !saving.running) { Text("Cancel") } },
                main = { MainButton(submit, it, enabled = !saving.running) { Text(confirmLabel) } },
            )
        },
    ) {
        TextBox(
            name, { if (it.length <= LONGEST_LINE) name = it }, "Project name", Modifier.focusRequester(focus), problem = saving.problem,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
    }
}
