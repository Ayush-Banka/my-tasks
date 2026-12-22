package app.tidytasks.ui.settings

import androidx.compose.runtime.Composable
import app.tidytasks.core.store.SaveResult
import app.tidytasks.ui.components.ConfirmDialog
import app.tidytasks.ui.components.rememberSaving

/** Asks first, then acts once. If that fails the question stays, with the reason, so it can be tried again. */
@Composable
fun ConfirmAndSave(title: String, body: String, confirmLabel: String, save: suspend () -> SaveResult, dismissLabel: String = "Cancel", onClose: () -> Unit) {
    val saving = rememberSaving()
    ConfirmDialog(
        title = title,
        body = listOfNotNull(saving.problem, body).joinToString("\n\n"),
        confirmLabel = confirmLabel,
        onConfirm = { saving.run(save, onClose) },
        onDismiss = { if (!saving.running) onClose() },
        dismissLabel = dismissLabel,
    )
}
