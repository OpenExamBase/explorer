package tipz.openquestionsbase.explorer

import com.itextpdf.io.font.constants.StandardFonts
import com.itextpdf.kernel.colors.Color
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.List
import com.itextpdf.layout.element.ListItem
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.properties.TextAlignment
import tipz.openquestionsbase.explorer.model.Question
import tipz.openquestionsbase.explorer.model.QuestionDocument
import tipz.openquestionsbase.explorer.model.QuestionPart
import tipz.openquestionsbase.explorer.model.Vignette
import tipz.openquestionsbase.explorer.ui.markdownParagraph
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CompletableFuture
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import javax.swing.SwingUtilities

class JVMPlatform: Platform {
    override val name: String = "Java ${System.getProperty("java.version")}"

    override fun choosePdfSaveLocation(suggestedName: String): String? {
        val future = CompletableFuture<String?>()
        SwingUtilities.invokeLater {
            val chooser = JFileChooser()
            chooser.dialogTitle = "Save PDF"
            chooser.selectedFile = File(suggestedName)
            chooser.setFileFilter(FileNameExtensionFilter("PDF Files", "pdf"))
            chooser.setAcceptAllFileFilterUsed(false)
            val result = if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                val file = chooser.selectedFile
                val path = file.absolutePath
                if (!path.lowercase().endsWith(".pdf")) "$path.pdf" else path
            } else null
            future.complete(result)
        }
        return future.join()
    }

    override fun exportToPdf(document: QuestionDocument, fileName: String): Boolean {
        return try {
            val file = java.io.File(fileName)
            println("Exporting PDF to: ${file.absolutePath}")
            val writer = PdfWriter(FileOutputStream(file))
            val pdf = PdfDocument(writer)
            val pdfDoc = Document(pdf)
            
            // Register fonts
            val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)
            val boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)
            val codeFont = PdfFontFactory.createFont(StandardFonts.COURIER)
            
            // Title
            val title = Paragraph(document.title)
                .setFont(boldFont)
                .setFontSize(24f)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(8f)
            pdfDoc.add(title)
            
            // Subtitle / topic
            document.displayTopic?.let { topic ->
                val topicPara = Paragraph(topic)
                    .setFont(font)
                    .setFontSize(14f)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(8f)
                    .setFontColor(DeviceRgb(128, 128, 128))
                pdfDoc.add(topicPara)
            }
            
            // Metadata
            val metaItems = mutableListOf<String>()
            document.metadata.publisher?.let { metaItems.add("Publisher: $it") }
            document.metadata.date?.let { metaItems.add("Date: $it") }
            document.metadata.timeLimit?.let { metaItems.add("Time limit: $it") }
            
            if (metaItems.isNotEmpty()) {
                val metaPara = Paragraph(metaItems.joinToString("  |  "))
                    .setFont(font)
                    .setFontSize(10f)
                    .setTextAlignment(TextAlignment.CENTER)
                    .setMarginBottom(16f)
                    .setFontColor(DeviceRgb(64, 64, 64))
                pdfDoc.add(metaPara)
            }
            
            val statsPara = Paragraph("${document.questionCount} questions  |  ${document.totalMarks} marks")
                .setFont(font)
                .setFontSize(10f)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(24f)
            pdfDoc.add(statsPara)
            
            // Horizontal rule
            pdfDoc.add(Paragraph("").setMarginBottom(4f))
            pdfDoc.add(Paragraph("________________________________________________________________________________").setFont(font).setFontSize(8f).setFontColor(DeviceRgb(200, 200, 200)).setMarginBottom(16f))
            
            // Questions section
            val questionsHeader = Paragraph("Questions")
                .setFont(boldFont)
                .setFontSize(18f)
                .setMarginBottom(16f)
            pdfDoc.add(questionsHeader)
            
            var questionNumber = 1
            
            // Top-level questions
            document.questions.forEach { question ->
                addQuestion(pdfDoc, question, questionNumber, font, boldFont, codeFont)
                questionNumber++
            }
            
            // Vignette groups
            document.vignettes.forEach { vignette ->
                // Vignette header with markdown support
                val vignetteHeader = markdownParagraph("Scenario / Directions: ${vignette.text}", boldFont, boldFont, codeFont)
                vignetteHeader.setFontSize(12f)
                vignetteHeader.setMarginTop(16f)
                vignetteHeader.setMarginBottom(8f)
                vignetteHeader.setFontColor(DeviceRgb(0, 0, 255))
                pdfDoc.add(vignetteHeader)
                
                vignette.questions.forEach { question ->
                    addQuestion(pdfDoc, question, questionNumber, font, boldFont, codeFont)
                    questionNumber++
                }
            }
            
            // Answers section at the end
            pdfDoc.add(Paragraph("________________________________________________________________________________").setFont(font).setFontSize(8f).setFontColor(DeviceRgb(200, 200, 200)).setMarginTop(24f).setMarginBottom(16f))
            val answersHeader = Paragraph("Answers")
                .setFont(boldFont)
                .setFontSize(18f)
                .setMarginBottom(16f)
            pdfDoc.add(answersHeader)
            
            // Collect all questions with their answers
            var answerNumber = 1
            val allQuestions = document.questions + document.vignettes.flatMap { it.questions }
            
            allQuestions.forEach { question ->
                if (question.answer.isNotEmpty()) {
                    val answerText = if (question.isMultipleChoice && question.answer.isNotEmpty()) {
                        question.answer.map { ans ->
                            question.options.entries
                                .firstOrNull { (key, _) -> key.equals(ans, ignoreCase = true) }
                                ?.let { (key, text) -> "$key. $text" }
                                ?: ans
                        }.joinToString(", ")
                    } else {
                        question.answer.joinToString(", ")
                    }
                    
                    // Use markdownParagraph for answer text to support formatting
                    val answerPara = markdownParagraph("${answerNumber}. ${question.displayId}: $answerText", font, boldFont, codeFont)
                    answerPara.setFontSize(11f)
                    answerPara.setMarginBottom(8f)
                    pdfDoc.add(answerPara)
                    answerNumber++
                }
            }
            
            pdfDoc.close()
            true
        } catch (e: Exception) {
            System.err.println("PDF export failed: ${e.message}")
            e.printStackTrace()
            false
        }
    }
    
    private fun addQuestion(
        pdfDoc: Document,
        question: Question,
        number: Int,
        font: com.itextpdf.kernel.font.PdfFont,
        boldFont: com.itextpdf.kernel.font.PdfFont,
        codeFont: com.itextpdf.kernel.font.PdfFont
    ) {
        // Question header with number and marks - use regular font so markdown bold works
        val header = markdownParagraph("$number. ${question.prompt}", font, boldFont, codeFont)
        header.setFontSize(12f)
        header.setMarginTop(12f)
        header.setMarginBottom(6f)
        pdfDoc.add(header)
        
        // Marks info
        if (question.totalMarks > 0 || question.parts.isNotEmpty()) {
            val marksInfo = mutableListOf<String>()
            if (question.totalMarks > 0) marksInfo.add("${question.totalMarks} mark${if (question.totalMarks != 1) "s" else ""}")
            if (question.parts.isNotEmpty()) marksInfo.add("${question.parts.size} part${if (question.parts.size != 1) "s" else ""}")
            
            val marksPara = Paragraph(marksInfo.joinToString("  |  "))
                .setFont(font)
                .setFontSize(9f)
                .setFontColor(DeviceRgb(128, 128, 128))
                .setMarginBottom(6f)
            pdfDoc.add(marksPara)
        }
        
        // Options for MCQ
        if (question.isMultipleChoice) {
            val list = List().setSymbolIndent(12f).setListSymbol("\u2022").setMarginBottom(8f)
            question.options.forEach { (key, text) ->
                // Use markdownParagraph for option text to support formatting
                val optionPara = markdownParagraph("$key) $text", font, boldFont, codeFont)
                optionPara.setFontSize(11f)
                optionPara.setMarginLeft(24f)
                optionPara.setMarginBottom(2f)
                val item = ListItem()
                item.add(optionPara)
                list.add(item)
            }
            pdfDoc.add(list)
        }
        
        // Parts
        question.parts.forEachIndexed { index, part ->
            val partHeader = markdownParagraph("  ${('a' + index).toString()}) ${part.prompt}", font, boldFont, codeFont)
            partHeader.setFontSize(11f)
            partHeader.setMarginTop(6f)
            partHeader.setMarginBottom(4f)
            partHeader.setMarginLeft(24f)
            pdfDoc.add(partHeader)
            
            part.marks?.let { marks ->
                val marksPara = Paragraph("  [$marks mark${if (marks != 1) "s" else ""}]")
                    .setFont(font)
                    .setFontSize(9f)
                    .setFontColor(DeviceRgb(128, 128, 128))
                    .setMarginBottom(4f)
                    .setMarginLeft(24f)
                pdfDoc.add(marksPara)
            }
        }
    }
}

actual fun getPlatform(): Platform = JVMPlatform()
