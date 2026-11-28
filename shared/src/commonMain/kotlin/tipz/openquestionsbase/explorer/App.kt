package tipz.openquestionsbase.explorer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import tipz.openquestionsbase.explorer.ui.ExplorerScreen
import tipz.openquestionsbase.explorer.ui.ExplorerTheme

@Composable
@Preview
fun App() {
    val systemDarkTheme = isSystemInDarkTheme()
    var darkTheme by remember { mutableStateOf(systemDarkTheme) }

    ExplorerTheme(darkTheme = darkTheme) {
        ExplorerScreen(
            darkTheme = darkTheme,
            onToggleTheme = { darkTheme = !darkTheme },
        )
    }
}
