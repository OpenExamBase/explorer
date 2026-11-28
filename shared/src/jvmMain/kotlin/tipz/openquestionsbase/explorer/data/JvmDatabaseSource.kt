package tipz.openquestionsbase.explorer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class JvmDatabaseSource(private val root: File) : DatabaseSource {

    override val displayName: String
        get() = root.name.ifBlank { root.path }

    override suspend fun readText(relativePath: String): String = withContext(Dispatchers.IO) {
        File(root, relativePath).readText()
    }

    override suspend fun listYamlFiles(): List<String> = withContext(Dispatchers.IO) {
        root.walkTopDown()
            .onEnter { it.name !in ignoredDirectories }
            .filter { file ->
                file.isFile && file.extension.lowercase() in yamlExtensions
            }
            .map { file -> file.relativeTo(root).invariantSeparatorsPath }
            .sorted()
            .toList()
    }

    private companion object {
        val yamlExtensions = setOf("yaml", "yml")
        val ignoredDirectories = setOf(".git", ".gradle", ".idea", "build", "node_modules")
    }
}
