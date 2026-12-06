package tipz.openquestionsbase.explorer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuestionConfigParserTest {

    @Test
    fun parsesDatabaseNameAndSources() {
        val yaml = """
            database:
              name: Test DB

            sources:
              topic1:
                topic: Topic One
                subtopics:
                  sub1:
                    topic: Subtopic One
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertEquals("Test DB", config.databaseName)
        assertEquals("Topic One", config.sources["topic1"]?.topic)
        assertEquals("Subtopic One", config.sources["topic1"]?.subtopics["sub1"]?.topic)
    }

    @Test
    fun defaultsToEmptySettingsWhenMissing() {
        val yaml = """
            database:
              name: Test DB

            sources: {}
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertFalse(config.settings.randomizeOrder)
    }

    @Test
    fun parsesRandomizeOrderSetting() {
        val yaml = """
            database:
              name: Test DB

            settings:
              randomize_order: true

            sources: {}
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertTrue(config.settings.randomizeOrder)
    }

    @Test
    fun parsesRandomizeOrderSettingFalse() {
        val yaml = """
            database:
              name: Test DB

            settings:
              randomize_order: false

            sources: {}
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertFalse(config.settings.randomizeOrder)
    }

    @Test
    fun collectsSourcePathsFromConfigTree() {
        val yaml = """
            database:
              name: Test DB

            sources:
              health-psychology:
                topic: Health Psychology
                subtopics:
                  hku:
                    topic: HKU Courses
              life-sciences:
                topic: Life Sciences
                subtopics:
                  hku:
                    topic: HKU Courses
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertEquals(
            listOf("health-psychology", "health-psychology/hku", "life-sciences", "life-sciences/hku"),
            config.sourcePaths(),
        )
    }

    @Test
    fun returnsEmptySourcePathsWhenSourcesEmpty() {
        val yaml = """
            database:
              name: Test DB

            sources: {}
        """.trimIndent()

        val config = QuestionConfigParser.parse(yaml)

        assertEquals(emptyList(), config.sourcePaths())
    }
}
