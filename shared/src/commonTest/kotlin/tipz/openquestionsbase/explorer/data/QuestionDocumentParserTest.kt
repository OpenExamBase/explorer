package tipz.openquestionsbase.explorer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QuestionDocumentParserTest {

    @Test
    fun parsesTimeLimitAndQuestionParts() {
        val yaml = """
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
        assertEquals("Final Examination", document.title)
        assertEquals(1, document.questionCount)
        assertEquals(5, document.totalMarks)
        assertEquals(listOf("First part", "Second part"), document.questions.single().parts.map { it.prompt })
        assertTrue(document.matches("90m"))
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
