package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

@Composable
actual fun rememberResponseSaver(
    onResult: (ResponseSaveResult) -> Unit,
): ResponseSaverLauncher {
    val currentOnResult by rememberUpdatedState(onResult)
    return remember {
        ResponseSaverLauncher(isSupported = false) { _, _ ->
            currentOnResult(
                ResponseSaveResult.Failure("Saving response files is not supported in the browser yet. Use Preview YAML to copy it."),
            )
        }
    }
}
