package tipz.openquestionsbase.explorer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QuestionDocumentParserTest {

    @Test
    fun parsesTimeLimitAndQuestionParts() {
        val yaml = """
            identifier: dcc241f6-1f4c-4109-9e7f-fd94f7531ce7
            type: exam_paper

            metadata:
              title: Final Examination
              topic: CMED2006 Health Psychology
              publisher: Example University
              date: 2025-2026
              time_limit: 90m

            questions:
              - id: q1
                prompt: |
                  Why did the **student** leave?
                marks: 5
                parts:
                  - prompt: First part
                    marks: 2
                  - prompt: Second part
                    marks: 3
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "papers/final.yaml")

        assertEquals("90m", document.metadata.timeLimit)
        assertEquals("dcc241f6-1f4c-4109-9e7f-fd94f7531ce7", document.identifier)
        assertEquals("exam_paper", document.type)
        assertEquals("exam_paper_response", document.responseType)
        assertEquals("Final Examination", document.title)
        assertEquals(1, document.questionCount)
        assertEquals(5, document.totalMarks)
        assertEquals(listOf("First part", "Second part"), document.questions.single().parts.map { it.prompt })
        assertTrue(document.matches("90m"))
    }

    @Test
    fun foldsSourceWrappingButKeepsParagraphBreaks() {
        val yaml = """
            metadata:
              title: Wrapped Paper

            questions:
              - id: q1
                prompt: |
                  This source line is wrapped
                  across two lines for readability.

                  **Bold text** also spans
                  a source line break.
                marks: 2
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "papers/wrapped.yaml")

        assertEquals(
            "This source line is wrapped across two lines for readability.\n\n" +
                "**Bold text** also spans a source line break.",
            document.questions.single().prompt,
        )
    }

    @Test
    fun preservesIntentionalIndentationInsidePrompt() {
        val yaml = """
            metadata:
              title: Indented Paper

            questions:
              - id: q1
                prompt: |
                  Intro line wrapped
                  across two lines.

                    Indented paragraph wrapped
                    across two lines too.

                    Second indented paragraph.

                  Closing line wrapped
                  across two lines.
                marks: 2
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "papers/indented.yaml")

        assertEquals(
            "Intro line wrapped across two lines.\n\n" +
                "  Indented paragraph wrapped across two lines too.\n\n" +
                "  Second indented paragraph.\n\n" +
                "Closing line wrapped across two lines.",
            document.questions.single().prompt,
        )
    }

    @Test
    fun rejectsDuplicateQuestionIds() {
        val yaml = """
            metadata:
              title: Broken Paper

            questions:
              - id: q1
                prompt: First
              - id: q1
                prompt: Second
        """.trimIndent()

        assertFailsWith<Exception> {
            QuestionDocumentParser.parse(yaml, "papers/broken.yaml")
        }
    }
}
