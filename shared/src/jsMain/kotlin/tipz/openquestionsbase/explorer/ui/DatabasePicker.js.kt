package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.DatabasePickerLauncher

@Composable
actual fun rememberDatabasePicker(
    onResult: (DatabasePickResult) -> Unit,
): DatabasePickerLauncher {
    val currentOnResult by rememberUpdatedState(onResult)
    return remember {
        DatabasePickerLauncher(isSupported = false) {
            currentOnResult(
                DatabasePickResult.Failure(
                    "Opening a database folder is not supported in the browser yet. " +
                        "Use Paste YAML or the bundled papers.",
                ),
            )
        }
    }
}
