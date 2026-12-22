package app.tidytasks.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.skin

const val KEEP_ONLY = "Keep only this one"

/** Says exactly which details would go, and offers the way that keeps them first. */
@Composable
fun LossDialog(lost: List<String>, onMerge: () -> Unit, onKeepOnly: () -> Unit, onDismiss: () -> Unit) {
    Sheet(
        "Keep only this one?", onDismiss, question = true,
        footer = {
            MainButton(onMerge, Modifier.fillMaxWidth()) { Text("Merge instead") }
            SecondaryButton(onKeepOnly, Modifier.fillMaxWidth()) { Text(KEEP_ONLY) }
            TextAction(onDismiss, Modifier.fillMaxWidth()) { Text("Cancel") }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Some details would be left behind:", style = MaterialTheme.typography.bodyMedium, color = skin.soft)
            lost.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}
