package app.tidytasks.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tidytasks.core.store.SaveResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Runs one save at a time, so a double tap saves once, and keeps the reason when it fails. */
@Stable
class Saving(private val scope: CoroutineScope) {
    var running by mutableStateOf(false)
        private set
    var problem: String? by mutableStateOf(null)
        private set

    /** Stays [running] after success: the form or dialog that owns this is closing and must not be pressed again. */
    fun run(save: suspend () -> SaveResult, onSaved: () -> Unit) {
        if (running) return
        running = true
        problem = null
        scope.launch {
            when (val result = save()) {
                SaveResult.Saved -> onSaved()
                is SaveResult.NotSaved -> {
                    problem = result.problem.message
                    running = false
                }
            }
        }
    }
}

@Composable
fun rememberSaving(): Saving {
    val scope = rememberCoroutineScope()
    return remember(scope) { Saving(scope) }
}
