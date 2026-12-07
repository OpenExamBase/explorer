package tipz.openquestionsbase.explorer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
        assertEquals("CMED2006 Health Psychology", document.displayTopic)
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
    fun parsesMultipleChoiceOptions() {
        val yaml = """
            identifier: 61470e76-744c-41d8-87f7-b5fda81c65c9
            type: quiz

            metadata:
              title: Online Quiz 3
              topic: NURS2603 Life Sciences I
              time_limit: 30m

            questions:
              - id: q1
                prompt: Which transporter moves fructose in the intestine?
                options:
                  a: GLUT4.
                  b: GLUT3.
                  c: GLUT1.
                  d: GLUT5.
                answer: b
                marks: 1
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/quiz3.yaml")
        val question = document.questions.single()

        assertEquals("quiz", document.type)
        assertEquals("quiz_response", document.responseType)
        assertTrue(question.isMultipleChoice)
        assertEquals(listOf("a", "b", "c", "d"), question.options.keys.toList())
        assertEquals("GLUT5.", question.options["d"])
        assertEquals(listOf("b"), question.answer)
        assertTrue(question.matches("GLUT5"))
    }

    @Test
    fun parsesMultipleChoiceMultipleAnswers() {
        val yaml = """
            questions:
              - id: q1
                prompt: Select all correct statements.
                options:
                  a: Statement A
                  b: Statement B
                  c: Statement C
                  d: Statement D
                answer:
                  - a
                  - c
                marks: 2
        """.trimIndent()

        val question = QuestionDocumentParser.parse(yaml, "quizzes/multi.yaml").questions.single()

        assertTrue(question.isMultipleChoice)
        assertEquals(listOf("a", "c"), question.answer)
    }

    @Test
    fun parsesShortAnswerAnswers() {
        val yaml = """
            questions:
              - id: q1
                prompt: Define classical conditioning.
                answer: |
                  A learning process where a neutral stimulus
                  becomes associated with a response.
                marks: 2
        """.trimIndent()

        val question = QuestionDocumentParser.parse(yaml, "papers/saq.yaml").questions.single()

        assertEquals(
            listOf("A learning process where a neutral stimulus becomes associated with a response."),
            question.answer,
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

    @Test
    fun parsesDocumentLevelRandomizeOrderSetting() {
        val yaml = """
            identifier: test-id
            type: quiz

            metadata:
              title: Test Quiz

            settings:
              randomize_order: true

            questions:
              - id: q1
                prompt: First question
              - id: q2
                prompt: Second question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertTrue(document.randomizeOrder)
    }

    @Test
    fun defaultsToFalseWhenRandomizeOrderNotSet() {
        val yaml = """
            metadata:
              title: Test Quiz

            questions:
              - id: q1
                prompt: First question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertFalse(document.randomizeOrder)
    }

    @Test
    fun parsesExplicitFalseRandomizeOrder() {
        val yaml = """
            settings:
              randomize_order: false

            questions:
              - id: q1
                prompt: First question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertFalse(document.randomizeOrder)
    }

    @Test
    fun autoGeneratesQuestionIdsWhenMissing() {
        val yaml = """
            questions:
              - prompt: First question
              - prompt: Second question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(listOf("q1", "q2"), document.questions.map { it.id })
    }

    @Test
    fun autoGeneratesIdsWhenSomeQuestionsHaveExplicitIds() {
        val yaml = """
            questions:
              - id: custom-id
                prompt: First question
              - prompt: Second question
              - id: another-custom
                prompt: Third question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(listOf("custom-id", "q2", "another-custom"), document.questions.map { it.id })
    }

    @Test
    fun autoGeneratedIdsDoNotCollideWithExplicitIds() {
        val yaml = """
            questions:
              - prompt: First question
              - id: q1
                prompt: Second question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(listOf("q1-2", "q1"), document.questions.map { it.id })
    }

    @Test
    fun autoGeneratedIdsSkipSuffixesAlreadyTaken() {
        val yaml = """
            questions:
              - prompt: First question
              - id: q1
                prompt: Second question
              - id: q1-2
                prompt: Third question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(listOf("q1-3", "q1", "q1-2"), document.questions.map { it.id })
    }

    @Test
    fun parsesQuestionWithVignette() {
        val yaml = """
            questions:
              - vignette: "A 65-year-old patient with hypertension is started on spironolactone."
                prompt: He should avoid which of the following foods?
                options:
                  a: Bananas
                  b: Apples
                  c: Bread
                  d: Rice
                marks: 1
                answer: a
              - prompt: He should have more of which foods?
                options:
                  a: Bananas
                  b: Apples
                  c: Bread
                  d: Rice
                marks: 1
                answer: a
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/vignette.yaml")

        assertEquals(2, document.questions.size)
        assertEquals("He should avoid which of the following foods?", document.questions[0].prompt)
        assertEquals("He should have more of which foods?", document.questions[1].prompt)
    }

    @Test
    fun parsesQuestionWithoutVignette() {
        val yaml = """
            questions:
              - prompt: Regular question without vignette
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(1, document.questions.size)
        assertEquals("Regular question without vignette", document.questions.single().prompt)
    }

    @Test
    fun parsesGroupedVignette() {
        val yaml = """
            questions:
              - id: hyperkalemia
                vignette: "A 65-year-old patient with hypertension is started on spironolactone. Labs show K+ 5.2 mmol/L."
                questions:
                  - prompt: What is the most likely cause?
                    options:
                      a: Spironolactone-induced hyperkalemia
                      b: Renal failure
                      c: High dietary potassium
                    answer: a
                  - prompt: Which dietary advice should be given?
                    options:
                      a: Avoid potassium-rich foods
                      b: Increase potassium intake
                      c: No dietary changes needed
                    answer: a
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(1, document.vignettes.size)
        val vignette = document.vignettes[0]
        assertEquals("hyperkalemia", vignette.id)
        assertEquals("A 65-year-old patient with hypertension is started on spironolactone. Labs show K+ 5.2 mmol/L.", vignette.text)
        assertEquals(2, vignette.questionCount)
        assertEquals("What is the most likely cause?", vignette.questions[0].prompt)
        assertEquals("Which dietary advice should be given?", vignette.questions[1].prompt)
    }

    @Test
    fun parsesAutoGeneratedVignetteId() {
        val yaml = """
            questions:
              - vignette: "Clinical scenario without explicit ID"
                questions:
                  - prompt: Question 1
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals("v1", document.vignettes[0].id)
    }

    @Test
    fun parsesMultipleVignettes() {
        val yaml = """
            questions:
              - id: case1
                vignette: "First clinical scenario"
                questions:
                  - prompt: Question A
              - id: case2
                vignette: "Second clinical scenario"
                questions:
                  - prompt: Question B
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(2, document.vignettes.size)
        assertEquals("case1", document.vignettes[0].id)
        assertEquals("case2", document.vignettes[1].id)
    }

    @Test
    fun parsesMixedTopLevelQuestionsAndVignettes() {
        val yaml = """
            questions:
              - prompt: Top-level question 1
              - id: case1
                vignette: "Clinical scenario"
                questions:
                  - prompt: Vignette question 1
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(1, document.questions.size)
        assertEquals(1, document.vignettes.size)
        assertEquals(2, document.questionCount) // total questions including vignette
    }

    @Test
    fun parsesVignetteQuestionAutoIds() {
        val yaml = """
            questions:
              - id: case1
                vignette: "Clinical scenario"
                questions:
                  - prompt: First question
                  - id: explicit-q
                    prompt: Second question
                  - prompt: Third question
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        val vignette = document.vignettes[0]
        assertEquals(3, vignette.questions.size)
        assertEquals("q1", vignette.questions[0].id)  // auto-generated (global pos 0)
        assertEquals("explicit-q", vignette.questions[1].id)
        assertEquals("q3", vignette.questions[2].id)  // auto-generated (global pos 2, q2 would be for pos 1)
    }

    @Test
    fun parsesVignetteWithParts() {
        val yaml = """
            questions:
              - id: case1
                vignette: "Clinical scenario"
                questions:
                  - prompt: Question with parts
                    parts:
                      - prompt: Part A
                        marks: 2
                      - prompt: Part B
                        marks: 3
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        val question = document.vignettes[0].questions[0]
        assertEquals(2, question.parts.size)
        assertEquals("Part A", question.parts[0].prompt)
        assertEquals(2, question.parts[0].marks)
        assertEquals("Part B", question.parts[1].prompt)
        assertEquals(3, question.parts[1].marks)
        assertEquals(5, question.totalMarks)
    }

    @Test
    fun parsesInlineVignetteGroup() {
        val yaml = """
            questions:
              - vignette: "A 65-year-old patient with hypertension is started on spironolactone."
                questions:
                  - prompt: What is the most likely cause?
                    options:
                      a: Spironolactone-induced hyperkalemia
                      b: Renal failure
                      c: High dietary potassium
                    answer: a
                  - prompt: Which dietary advice should be given?
                    options:
                      a: Avoid potassium-rich foods
                      b: Increase potassium intake
                      c: No dietary changes needed
                    answer: a
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(0, document.questions.size)
        assertEquals(1, document.vignettes.size)
        val vignette = document.vignettes[0]
        assertEquals("v1", vignette.id) // auto-generated
        assertEquals("A 65-year-old patient with hypertension is started on spironolactone.", vignette.text)
        assertEquals(2, vignette.questionCount)
        assertEquals("What is the most likely cause?", vignette.questions[0].prompt)
        assertEquals("Which dietary advice should be given?", vignette.questions[1].prompt)
        // Auto-IDs should be q1, q2
        assertEquals("q1", vignette.questions[0].id)
        assertEquals("q2", vignette.questions[1].id)
    }

    @Test
    fun parsesInlineVignetteGroupWithExplicitId() {
        val yaml = """
            questions:
              - id: hyperkalemia-case
                vignette: "A 65-year-old patient with hypertension is started on spironolactone."
                questions:
                  - prompt: What is the most likely cause?
                    answer: a
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(1, document.vignettes.size)
        assertEquals("hyperkalemia-case", document.vignettes[0].id)
    }

    @Test
    fun parsesMixedRegularQuestionsAndInlineVignetteGroups() {
        val yaml = """
            questions:
              - prompt: Top-level question 1
              - vignette: "Clinical scenario"
                questions:
                  - prompt: Vignette question 1
                  - prompt: Vignette question 2
              - prompt: Top-level question 2
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(2, document.questions.size)
        assertEquals(1, document.vignettes.size)
        assertEquals(2, document.vignettes[0].questionCount)
        assertEquals(4, document.questionCount) // 2 top-level + 2 vignette
        // Auto-IDs: regular questions parsed first (q1, q2), then inline vignettes (q3, q4)
        assertEquals("q1", document.questions[0].id)
        assertEquals("q2", document.questions[1].id)
        assertEquals("q3", document.vignettes[0].questions[0].id)
        assertEquals("q4", document.vignettes[0].questions[1].id)
    }

    @Test
    fun parsesMultipleInlineVignetteGroups() {
        val yaml = """
            questions:
              - vignette: "First scenario"
                questions:
                  - prompt: Q1
              - vignette: "Second scenario"
                questions:
                  - prompt: Q2
        """.trimIndent()

        val document = QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")

        assertEquals(2, document.vignettes.size)
        assertEquals("v1", document.vignettes[0].id)
        assertEquals("v2", document.vignettes[1].id)
        assertEquals("First scenario", document.vignettes[0].text)
        assertEquals("Second scenario", document.vignettes[1].text)
    }

    @Test
    fun rejectsInlineVignetteGroupWithoutText() {
        val yaml = """
            questions:
              - questions:
                  - prompt: Q1
        """.trimIndent()

        assertFailsWith<Exception> {
            QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")
        }
    }

    @Test
    fun rejectsInlineVignetteGroupWithoutQuestions() {
        val yaml = """
            questions:
              - vignette: "Clinical scenario"
                questions: []
        """.trimIndent()

        assertFailsWith<Exception> {
            QuestionDocumentParser.parse(yaml, "quizzes/test.yaml")
        }
    }
}
