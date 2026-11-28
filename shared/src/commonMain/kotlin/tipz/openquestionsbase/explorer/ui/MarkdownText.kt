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
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Renders the tiny amount of Markdown used by the question bank:
 * `**bold**`, `__bold__`, `*italic*`, `_italic_` and inline `code`.
 *
 * Paragraphs that start with spaces are given a hanging indent so every
 * visual line of an intentionally indented YAML block stays indented. Blank
 * lines in the source are rendered as a compact single line break.
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    selectable: Boolean = true,
) {
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val annotated = remember(text, codeBackground, style.fontSize) {
        markdownToAnnotatedString(text, codeBackground, style.fontSize)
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

private fun markdownToAnnotatedString(
    text: String,
    codeBackground: Color,
    fontSize: TextUnit,
): AnnotatedString = buildAnnotatedString {
    text.split("\n\n").forEachIndexed { paragraphIndex, paragraph ->
        if (paragraphIndex > 0) {
            append("\n")
        }

        val indentSpaces = paragraph.takeWhile { it == ' ' }.length
        val body = paragraph.drop(indentSpaces)

        if (indentSpaces == 0) {
            appendMarkdown(body, codeBackground)
        } else {
            val indent = indentFor(fontSize, indentSpaces)
            withStyle(
                ParagraphStyle(
                    textIndent = TextIndent(firstLine = indent, restLine = indent),
                ),
            ) {
                appendMarkdown(body, codeBackground)
            }
        }
    }
}

private fun indentFor(fontSize: TextUnit, spaces: Int): TextUnit =
    if (fontSize == TextUnit.Unspecified) {
        (spaces * 8).sp
    } else {
        fontSize * (spaces * 0.5f)
    }

private fun AnnotatedString.Builder.appendMarkdown(text: String, codeBackground: Color) {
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
