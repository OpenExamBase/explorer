package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable

/** Result of asking the platform to save a generated response YAML file. */
sealed interface ResponseSaveResult {
    data class Saved(val path: String) : ResponseSaveResult
    data object Cancelled : ResponseSaveResult
    data class Failure(val message: String) : ResponseSaveResult
}

class ResponseSaverLauncher(
    val isSupported: Boolean,
    val save: (suggestedFileName: String, yaml: String) -> Unit,
)

/** Platform file saver for practice responses. */
@Composable
expect fun rememberResponseSaver(
    onResult: (ResponseSaveResult) -> Unit,
): ResponseSaverLauncher
