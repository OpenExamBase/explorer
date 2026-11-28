package tipz.openquestionsbase.explorer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberResponseSaver(
    onResult: (ResponseSaveResult) -> Unit,
): ResponseSaverLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnResult by rememberUpdatedState(onResult)
    var pendingYaml by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/yaml"),
    ) { uri ->
        val yaml = pendingYaml
        pendingYaml = null

        if (uri == null || yaml == null) {
            currentOnResult(ResponseSaveResult.Cancelled)
        } else {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open the selected file.")
                        stream.use { it.write(yaml.toByteArray()) }
                    }
                }
                currentOnResult(
                    result.fold(
                        onSuccess = { ResponseSaveResult.Saved(uri.toString()) },
                        onFailure = { failure ->
                            ResponseSaveResult.Failure(
                                failure.message ?: "Could not save the response file.",
                            )
                        },
                    ),
                )
            }
        }
    }

    return remember(launcher) {
        ResponseSaverLauncher(isSupported = true) { suggestedFileName, yaml ->
            pendingYaml = yaml
            launcher.launch(suggestedFileName)
        }
    }
}
