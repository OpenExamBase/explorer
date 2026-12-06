package tipz.openquestionsbase.explorer.data

import tipz.openquestionsbase.explorer.model.QuestionDocument

data class QuestionDatabase(
    val name: String,
    val rootName: String,
    val config: QuestionConfig,
    val configYaml: String,
    val documents: List<QuestionDocument>,
    val warnings: List<String>,
)

data class DatabaseLoadResult(
    val database: QuestionDatabase?,
    val errors: List<String>,
)

/**
 * Loads a database by reading the `config.yaml` at its root, then discovering
 * and parsing every YAML document underneath it.
 */
class QuestionDatabaseLoader {

    suspend fun load(source: DatabaseSource): DatabaseLoadResult {
        val errors = mutableListOf<String>()

        val configYaml = runCatching { source.readText("config.yaml") }.getOrElse { failure ->
            return DatabaseLoadResult(
                database = null,
                errors = listOf(
                    "Could not read config.yaml from ${source.displayName}: " +
                        (failure.message ?: "unknown error"),
                ),
            )
        }

        val config = runCatching { QuestionConfigParser.parse(configYaml) }.getOrElse { failure ->
            errors += "config.yaml: ${failure.message ?: "could not be parsed"}"
            QuestionConfig(databaseName = null, sources = emptyMap())
        }

        val allFiles = runCatching { source.listYamlFiles() }.getOrElse { failure ->
            return DatabaseLoadResult(
                database = null,
                errors = errors + "Could not list YAML files: ${failure.message ?: "unknown error"}",
            )
        }

        // Only include files under the configured source paths
        val sourcePaths = config.sourcePaths()
        val files = allFiles.filter { file ->
            sourcePaths.any { file.startsWith("$it/") }
        }

        val documents = mutableListOf<QuestionDocument>()
        for (path in files) {
            if (path == "config.yaml" || path.substringAfterLast('/') == "config.yaml") {
                continue
            }

            try {
                val yaml = source.readText(path)
                val parsed = QuestionDocumentParser.parse(yaml, path)
                documents += parsed.copy(
                    configTopics = config.topicsFor(path),
                    // Document-level setting takes precedence, fallback to config-level
                    randomizeOrder = if (parsed.randomizeOrder) true else config.settings.randomizeOrder,
                )
            } catch (failure: Throwable) {
                errors += "$path: ${failure.message ?: "could not be parsed"}"
            }
        }
        documents.sortWith(compareBy({ it.sourceName }, { it.metadata.date.orEmpty() }))

        if (documents.isEmpty()) {
            errors += "No question papers were found in ${source.displayName}."
        }

        return DatabaseLoadResult(
            database = QuestionDatabase(
                name = config.databaseName ?: source.displayName,
                rootName = source.displayName,
                config = config,
                configYaml = configYaml,
                documents = documents,
                warnings = errors.toList(),
            ),
            errors = errors,
        )
    }
}
