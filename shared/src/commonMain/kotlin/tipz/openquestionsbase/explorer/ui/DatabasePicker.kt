package tipz.openquestionsbase.explorer.ui

import androidx.compose.runtime.Composable
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.DatabasePickerLauncher

/**
 * Opens the platform's folder/file picker and returns a [DatabaseSource]
 * rooted at the selected database folder.
 *
 * Implemented for desktop (JVM) and Android. Other targets return an
 * unsupported launcher so the rest of the UI can degrade gracefully.
 */
@Composable
expect fun rememberDatabasePicker(
    onResult: (DatabasePickResult) -> Unit,
): DatabasePickerLauncher
