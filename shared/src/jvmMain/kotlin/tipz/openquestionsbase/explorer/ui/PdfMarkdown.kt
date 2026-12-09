package tipz.openquestionsbase.explorer.ui

import com.itextpdf.io.font.constants.StandardFonts
import com.itextpdf.kernel.font.PdfFont
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.element.Text

/**
 * Parses simple Markdown (bold, italic, inline code) and adds it to an iText Paragraph.
 * Supports: **bold**, __bold__, *italic*, _italic_, `code`
 */
fun Paragraph.addMarkdown(
    text: String,
    font: PdfFont,
    boldFont: PdfFont,
    italicFont: PdfFont,
    boldItalicFont: PdfFont,
    codeFont: PdfFont
): Paragraph {
    var index = 0
    var last = 0
    var bold = false
    var italic = false
    var code = false

    fun currentFont(): PdfFont {
        return when {
            code -> codeFont
            bold && italic -> boldItalicFont
            bold -> boldFont
            italic -> italicFont
            else -> font
        }
    }

    fun flush(end: Int) {
        if (end > last) {
            val segment = text.substring(last, end)
            val t = Text(segment).setFont(currentFont())
            this.add(t)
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
    return this
}

/**
 * Creates a Paragraph from Markdown text with the given fonts.
 */
fun markdownParagraph(
    text: String,
    font: PdfFont,
    boldFont: PdfFont,
    italicFont: PdfFont,
    boldItalicFont: PdfFont,
    codeFont: PdfFont
): Paragraph {
    return Paragraph().addMarkdown(text, font, boldFont, italicFont, boldItalicFont, codeFont)
}

/**
 * Creates a Paragraph from Markdown text using standard Helvetica fonts.
 * This is a convenience function that creates the italic and bold-italic fonts automatically.
 */
fun markdownParagraph(text: String, font: PdfFont, boldFont: PdfFont, codeFont: PdfFont): Paragraph {
    val italicFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_OBLIQUE)
    val boldItalicFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLDOBLIQUE)
    return markdownParagraph(text, font, boldFont, italicFont, boldItalicFont, codeFont)
}
