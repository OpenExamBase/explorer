package tipz.openquestionsbase.explorer.data

/**
 * A readable database root. Implementations can be backed by a folder on
 * disk, an Android document tree, an iOS security-scoped URL, or bundled
 * Compose resources.
 */
interface DatabaseSource {
    val displayName: String

    /** Read a file by its path relative to the database root. */
    suspend fun readText(relativePath: String): String

    /** List every YAML file under the root, relative to the root. */
    suspend fun listYamlFiles(): List<String>
}

sealed interface DatabasePickResult {
    data class Success(val source: DatabaseSource) : DatabasePickResult
    data class Failure(val message: String) : DatabasePickResult
    data object Cancelled : DatabasePickResult
}

class DatabasePickerLauncher(
    val isSupported: Boolean,
    val launch: () -> Unit,
)
