package tipz.openquestionsbase.explorer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PracticeResponsesTest {

    @Test
    fun parsesOptionalTimeLimits() {
        assertEquals(5400L, PracticeTime.parseSeconds("90m"))
        assertEquals(5400L, PracticeTime.parseSeconds("1h 30m"))
        assertEquals(5400L, PracticeTime.parseSeconds("90"))
        assertEquals(5400L, PracticeTime.parseSeconds("01:30:00"))
        assertEquals(90L, PracticeTime.parseSeconds("90 seconds"))
        assertNull(PracticeTime.parseSeconds(null))
        assertNull(PracticeTime.parseSeconds("  "))
    }

    @Test
    fun formatsCountdown() {
        assertEquals("1h 30m", PracticeTime.format(5400L))
        assertEquals("1m 30s", PracticeTime.format(90L))
        assertEquals("0s", PracticeTime.format(0L))
        assertEquals("0s", PracticeTime.format(-5L))
    }

    @Test
    fun writesResponseYamlInOpenExamBaseFormat() {
        val document = QuestionDocumentParser.parse(
            """
                identifier: dcc241f6-1f4c-4109-9e7f-fd94f7531ce7
                type: exam_paper

                metadata:
                  title: Practice Paper

                questions:
                  - id: q1
                    prompt: First question
                  - id: q2
                    prompt: Second question
            """.trimIndent(),
            "papers/practice.yaml",
        )

        val yaml = ResponseYamlWriter.write(
            document = document,
            responses = mapOf(
                "q1" to "Cool!\nThis is a user response\n",
                "q2" to "First line\n  indented line\n\nLast line",
            ),
            identifier = "11111111-2222-4333-8444-555555555555",
        )

        assertEquals(
            """
                identifier: 11111111-2222-4333-8444-555555555555
                type: exam_paper_response

                questions:
                  - id: q1
                    response: |
                      Cool!
                      This is a user response
                  - id: q2
                    response: |
                      First line
                        indented line

                      Last line
            """.trimIndent() + "\n",
            yaml.replace("\r\n", "\n"),
        )
    }

    @Test
    fun writesMultipleChoiceResponseYaml() {
        val document = QuestionDocumentParser.parse(
            """
                identifier: 61470e76-744c-41d8-87f7-b5fda81c65c9
                type: quiz

                metadata:
                  title: Online Quiz 3

                questions:
                  - id: q1
                    prompt: Which transporter moves fructose in the intestine?
                    options:
                      a: GLUT4.
                      b: GLUT3.
                      c: GLUT1.
                      d: GLUT5.
                    answer: d
                    marks: 1
            """.trimIndent(),
            "quizzes/quiz3.yaml",
        )

        val yaml = ResponseYamlWriter.write(
            document = document,
            responses = mapOf("q1" to "d"),
            identifier = "11111111-2222-4333-8444-555555555555",
        )

        assertEquals(
            """
                identifier: 11111111-2222-4333-8444-555555555555
                type: quiz_response

                questions:
                  - id: q1
                    choice: d
            """.trimIndent() + "\n",
            yaml.replace("\r\n", "\n"),
        )
    }

    @Test
    fun generatesVersionFourUuids() {
        val uuid = ResponseYamlWriter.randomUuid()

        assertTrue(
            Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
                .matches(uuid),
        )
    }
}
