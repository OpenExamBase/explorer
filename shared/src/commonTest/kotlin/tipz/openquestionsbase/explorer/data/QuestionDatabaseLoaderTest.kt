package tipz.openquestionsbase.explorer.data

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuestionDatabaseLoaderTest {

    @Test
    fun discoversAllPapersAndDerivesTopicsFromConfig() = runBlocking {
        val source = FakeDatabaseSource(
            files = mapOf(
                "config.yaml" to """
                    database:
                      name: Nursing Questions

                    sources:
                      health-psychology:
                        topic: Health Psychology
                        tags: [psychology]
                        subtopics:
                          hku:
                            topic: HKU Courses
                            tags: [hku, past-papers]
                """.trimIndent(),
                "health-psychology/hku/old.yaml" to paper("2024-2025", "45m"),
                "health-psychology/hku/new.yaml" to paper("2025-2026", "90m"),
            ),
        )

        val result = QuestionDatabaseLoader().load(source)
        val database = result.database!!

        assertEquals("Nursing Questions", database.name)
        assertEquals(2, database.documents.size)
        assertTrue(result.errors.isEmpty())
        assertEquals(emptyList(), result.errors)

        val bySource = database.documents.associateBy { it.sourceName }
        assertEquals("45m", bySource["health-psychology/hku/old.yaml"]!!.metadata.timeLimit)
        assertEquals("90m", bySource["health-psychology/hku/new.yaml"]!!.metadata.timeLimit)
        assertEquals(
            listOf("Health Psychology", "HKU Courses"),
            bySource["health-psychology/hku/new.yaml"]!!.configTopics,
        )
        assertEquals(
            "Health Psychology · HKU Courses",
            bySource["health-psychology/hku/new.yaml"]!!.displayTopic,
        )
    }

    @Test
    fun yamlTopicTakesPrecedenceOverConfiguredTopics() = runBlocking {
        val source = FakeDatabaseSource(
            files = mapOf(
                "config.yaml" to """
                    sources:
                      nursing:
                        topic: Nursing
                """.trimIndent(),
                "nursing/quiz.yaml" to """
                    metadata:
                      title: Online Quiz 3
                      topic: NURS2603 Life Sciences I

                    questions:
                      - id: q1
                        prompt: What is fructose's transporter?
                        marks: 1
                """.trimIndent(),
            ),
        )

        val document = QuestionDatabaseLoader().load(source).database!!.documents.single()

        assertEquals("NURS2603 Life Sciences I", document.displayTopic)
    }

    @Test
    fun reportsMissingConfig() = runBlocking {
        val result = QuestionDatabaseLoader().load(FakeDatabaseSource(emptyMap()))

        assertEquals(null, result.database)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.single().contains("config.yaml"))
    }

    private fun paper(date: String, timeLimit: String) = """
        metadata:
          title: Final Examination
          date: $date
          time_limit: $timeLimit

        questions:
          - id: q1
            prompt: What is the answer?
            marks: 1
    """.trimIndent()

    private class FakeDatabaseSource(
        private val files: Map<String, String>,
    ) : DatabaseSource {
        override val displayName: String = "Test Database"

        override suspend fun readText(relativePath: String): String =
            files[relativePath] ?: error("File '$relativePath' was not found")

        override suspend fun listYamlFiles(): List<String> = files.keys
            .filter { it.endsWith(".yaml", ignoreCase = true) || it.endsWith(".yml", ignoreCase = true) }
            .sorted()
    }
}
