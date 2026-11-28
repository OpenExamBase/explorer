package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.DatabasePickerLauncher
import tipz.openquestionsbase.explorer.data.JvmDatabaseSource
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberDatabasePicker(
    onResult: (DatabasePickResult) -> Unit,
): DatabasePickerLauncher {
    val currentOnResult by rememberUpdatedState(onResult)

    return remember {
        DatabasePickerLauncher(isSupported = true) {
            // AWT dialogs must run on the event dispatch thread, and a modal
            // dialog must never block a Compose coroutine/dispatcher.
            EventQueue.invokeLater {
                val configFile = chooseConfigFile()
                if (configFile == null) {
                    currentOnResult(DatabasePickResult.Cancelled)
                    return@invokeLater
                }

                val root = configFile.parentFile
                if (root == null || !root.isDirectory) {
                    currentOnResult(
                        DatabasePickResult.Failure("Could not determine the database folder."),
                    )
                } else {
                    currentOnResult(DatabasePickResult.Success(JvmDatabaseSource(root)))
                }
            }
        }
    }
}

private fun chooseConfigFile(): File? {
    val dialog = FileDialog(null as Frame?, "Open database config.yaml", FileDialog.LOAD)
    dialog.file = "config.yaml"
    dialog.isVisible = true

    val selectedName = dialog.file ?: return null
    val directory = dialog.directory ?: return null
    return File(directory, selectedName)
}
