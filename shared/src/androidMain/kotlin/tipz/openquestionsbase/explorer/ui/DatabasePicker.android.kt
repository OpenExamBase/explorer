package tipz.openquestionsbase.explorer.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import tipz.openquestionsbase.explorer.data.AndroidDatabaseSource
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.DatabasePickerLauncher

@Composable
actual fun rememberDatabasePicker(
    onResult: (DatabasePickResult) -> Unit,
): DatabasePickerLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnResult by rememberUpdatedState(onResult)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) {
            currentOnResult(DatabasePickResult.Cancelled)
        } else {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val source = AndroidDatabaseSource(context.contentResolver, uri)
            scope.launch {
                val result = runCatching { source.readText("config.yaml") }
                currentOnResult(
                    result.fold(
                        onSuccess = { DatabasePickResult.Success(source) },
                        onFailure = { failure ->
                            DatabasePickResult.Failure(
                                "The selected folder does not contain a readable config.yaml. " +
                                    (failure.message ?: ""),
                            )
                        },
                    ),
                )
            }
        }
    }

    return remember(launcher) {
        DatabasePickerLauncher(isSupported = true) {
            launcher.launch(null)
        }
    }
}
