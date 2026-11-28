package tipz.openquestionsbase.explorer.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Renders the tiny amount of Markdown used by the question bank:
 * `**bold**`, `__bold__`, `*italic*`, `_italic_` and inline `code`.
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    selectable: Boolean = true,
) {
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val annotated = remember(text, codeBackground) {
        markdownToAnnotatedString(text, codeBackground)
    }

    val content: @Composable () -> Unit = {
        Text(
            text = annotated,
            modifier = modifier,
            style = style,
        )
    }

    if (selectable) {
        SelectionContainer { content() }
    } else {
        content()
    }
}

private fun markdownToAnnotatedString(text: String, codeBackground: Color): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        var last = 0
        var bold = false
        var italic = false
        var code = false

        fun currentStyle(): SpanStyle = SpanStyle(
            fontWeight = if (bold) FontWeight.Bold else null,
            fontStyle = if (italic) FontStyle.Italic else null,
            fontFamily = if (code) FontFamily.Monospace else null,
            background = if (code) codeBackground else Color.Unspecified,
        )

        fun flush(end: Int) {
            if (end > last) {
                withStyle(currentStyle()) {
                    append(text.substring(last, end))
                }
            }
        }

        while (index < text.length) {
            when {
                text[index] == '`' -> {
                    flush(index)
                    code = !code
                    index++
                    last = index
                }

                !code && text.startsWith("**", index) -> {
                    flush(index)
                    bold = !bold
                    index += 2
                    last = index
                }

                !code && text.startsWith("__", index) -> {
                    flush(index)
                    bold = !bold
                    index += 2
                    last = index
                }

                !code && text[index] == '*' -> {
                    flush(index)
                    italic = !italic
                    index++
                    last = index
                }

                !code && text[index] == '_' -> {
                    flush(index)
                    italic = !italic
                    index++
                    last = index
                }

                else -> index++
            }
        }

        flush(text.length)
    }
