package tipz.openquestionsbase.explorer.yaml

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YamlParserTest {

    @Test
    fun parsesNestedMappingsSequencesBlockScalarsAndComments() {
        val yaml = """
            # a comment
            metadata:
              title: "Final: Examination"
              tags: [health, "hku courses"]
              note: >
                Folded first line
                folded second line

            questions:
              - id: q1
                prompt: |
                  What is **classical conditioning**?
                marks: 2
              - id: q2 # trailing comment
                prompt: 'It''s short'
        """.trimIndent()

        val root = YamlParser(yaml).parse().asMapping()
        val metadata = root.map("metadata")

        assertEquals("Final: Examination", metadata.string("title"))
        assertEquals(listOf("health", "hku courses"), metadata.sequence("tags").mapNotNull { it.asString() })
        assertTrue(metadata.string("note")!!.startsWith("Folded first line folded second line"))

        val questions = root.sequence("questions")
        assertEquals(2, questions.size)

        val first = questions[0].asMapping()
        assertEquals("q1", first.string("id"))
        assertEquals(2, first.int("marks"))
        assertTrue(first.string("prompt")!!.contains("What is **classical conditioning**?"))

        val second = questions[1].asMapping()
        assertEquals("It's short", second.string("prompt"))
    }

    @Test
    fun parsesInlineMappings() {
        val root = YamlParser("limits: {written: 90m, oral: 10m}").parse().asMapping()
        val limits = root.map("limits")

        assertEquals("90m", limits.string("written"))
        assertEquals("10m", limits.string("oral"))
    }
}
