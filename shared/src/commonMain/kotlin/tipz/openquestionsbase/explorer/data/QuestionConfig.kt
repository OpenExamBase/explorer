package tipz.openquestionsbase.explorer.data

import tipz.openquestionsbase.explorer.yaml.YamlParser
import tipz.openquestionsbase.explorer.yaml.YamlValue
import tipz.openquestionsbase.explorer.yaml.asMapping
import tipz.openquestionsbase.explorer.yaml.asSequence
import tipz.openquestionsbase.explorer.yaml.asString
import tipz.openquestionsbase.explorer.yaml.boolean
import tipz.openquestionsbase.explorer.yaml.map
import tipz.openquestionsbase.explorer.yaml.sequence
import tipz.openquestionsbase.explorer.yaml.string

data class QuestionConfig(
    val databaseName: String?,
    val sources: Map<String, ConfigNode>,
    val settings: Settings = Settings(),
) {
    /**
     * Walks the `sources` tree using the folders in [relativePath] and returns
     * the topic labels configured for those folders.
     *
     * Example: `health-psychology/hku/paper.yaml` yields
     * `["Health Psychology", "HKU Courses"]`.
     */
    fun topicsFor(relativePath: String): List<String> {
        val folders = relativePath.split('/').dropLast(1)
        if (folders.isEmpty()) return emptyList()

        val topics = mutableListOf<String>()
        var nodes = sources

        for (folder in folders) {
            val node = nodes[folder] ?: break
            node.topic?.takeIf { it.isNotBlank() }?.let(topics::add)
            nodes = node.subtopics
        }

        return topics
    }

    /**
     * Returns all folder paths that should be scanned for question papers,
     * based on the `sources` tree in the config.
     *
     * For a config like:
     * ```yaml
     * sources:
     *   health-psychology:
     *     subtopics:
     *       hku: {}
     * ```
     * This returns `["health-psychology", "health-psychology/hku"]`.
     */
    fun sourcePaths(): List<String> {
        val paths = mutableListOf<String>()

        fun collect(currentPath: String, nodes: Map<String, ConfigNode>) {
            for ((key, node) in nodes) {
                val path = if (currentPath.isEmpty()) key else "$currentPath/$key"
                paths.add(path)
                if (node.subtopics.isNotEmpty()) {
                    collect(path, node.subtopics)
                }
            }
        }

        collect("", sources)
        return paths
    }
}

data class ConfigNode(
    val topic: String? = null,
    val tags: List<String> = emptyList(),
    val subtopics: Map<String, ConfigNode> = emptyMap(),
)

data class Settings(
    val randomizeOrder: Boolean = false,
)

object QuestionConfigParser {

    fun parse(yaml: String): QuestionConfig {
        val root = YamlParser(yaml).parse().asMapping()
        val databaseName = root.map("database").string("name")?.trim()?.takeIf { it.isNotEmpty() }
        val settings = parseSettings(root.map("settings"))
        return QuestionConfig(
            databaseName = databaseName,
            sources = parseNodes(root.map("sources")),
            settings = settings,
        )
    }

    private fun parseSettings(settingsMap: Map<String, YamlValue>): Settings {
        if (settingsMap.isEmpty()) return Settings()
        val randomizeOrder = settingsMap.boolean("randomize_order") ?: false
        return Settings(randomizeOrder = randomizeOrder)
    }

    private fun parseNodes(nodes: Map<String, YamlValue>): Map<String, ConfigNode> =
        nodes.mapValues { (_, value) ->
            val node = value.asMapping()
            ConfigNode(
                topic = node.string("topic")?.trim()?.takeIf { it.isNotEmpty() },
                tags = node.sequence("tags").mapNotNull { tag ->
                    tag.asString()?.trim()?.takeIf { it.isNotEmpty() }
                },
                subtopics = parseNodes(node.map("subtopics")),
            )
        }
}
