package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberResponseSaver(
    onResult: (ResponseSaveResult) -> Unit,
): ResponseSaverLauncher {
    val currentOnResult by rememberUpdatedState(onResult)

    return remember {
        ResponseSaverLauncher(isSupported = true) { suggestedFileName, yaml ->
            // Keep the modal AWT dialog off Compose's dispatcher.
            EventQueue.invokeLater {
                val dialog = FileDialog(null as Frame?, "Save responses", FileDialog.SAVE)
                dialog.file = suggestedFileName
                dialog.isVisible = true

                val directory = dialog.directory
                val fileName = dialog.file
                if (directory == null || fileName.isNullOrBlank()) {
                    currentOnResult(ResponseSaveResult.Cancelled)
                    return@invokeLater
                }

                val name = if (fileName.contains('.')) fileName else "$fileName.yaml"
                val target = File(directory, name)
                try {
                    target.writeText(yaml)
                    currentOnResult(ResponseSaveResult.Saved(target.absolutePath))
                } catch (failure: Throwable) {
                    currentOnResult(
                        ResponseSaveResult.Failure(
                            failure.message ?: "Could not save the response file.",
                        ),
                    )
                }
            }
        }
    }
}
