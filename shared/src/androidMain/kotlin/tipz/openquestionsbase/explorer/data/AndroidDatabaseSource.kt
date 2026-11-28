package tipz.openquestionsbase.explorer.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A database backed by an Android Storage Access Framework tree URI.
 */
class AndroidDatabaseSource(
    private val resolver: ContentResolver,
    private val treeUri: Uri,
) : DatabaseSource {

    override val displayName: String
        get() = queryDocumentName(DocumentsContract.getTreeDocumentId(treeUri))
            ?: treeUri.lastPathSegment
            ?: "Selected folder"

    override suspend fun readText(relativePath: String): String = withContext(Dispatchers.IO) {
        val documentId = findDocumentId(relativePath)
            ?: error("File '$relativePath' was not found in the selected folder.")
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        resolver.openInputStream(uri)?.bufferedReader()?.use { reader -> reader.readText() }
            ?: error("Could not open '$relativePath'.")
    }

    override suspend fun listYamlFiles(): List<String> = withContext(Dispatchers.IO) {
        val result = mutableListOf<String>()
        walk(
            parentId = DocumentsContract.getTreeDocumentId(treeUri),
            prefix = "",
            result = result,
        )
        result.sorted()
    }

    private fun walk(parentId: String, prefix: String, result: MutableList<String>) {
        for (child in queryChildren(parentId)) {
            val path = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
            if (child.isDirectory) {
                walk(child.id, path, result)
            } else if (child.name.endsWith(".yaml", ignoreCase = true) ||
                child.name.endsWith(".yml", ignoreCase = true)
            ) {
                result += path
            }
        }
    }

    private fun findDocumentId(relativePath: String): String? {
        val segments = relativePath.split('/').filter { it.isNotEmpty() }
        var parentId = DocumentsContract.getTreeDocumentId(treeUri)

        for ((index, segment) in segments.withIndex()) {
            val child = queryChildren(parentId).firstOrNull { it.name == segment } ?: return null
            if (index == segments.lastIndex) return child.id
            if (!child.isDirectory) return null
            parentId = child.id
        }

        return null
    }

    private fun queryDocumentName(documentId: String): String? {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return resolver
            .query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    private data class Child(
        val id: String,
        val name: String,
        val isDirectory: Boolean,
    )

    private fun queryChildren(parentId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

        return resolver.query(uri, projection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Child(
                            id = cursor.getString(idIndex),
                            name = cursor.getString(nameIndex),
                            isDirectory = cursor.getString(mimeIndex) ==
                                DocumentsContract.Document.MIME_TYPE_DIR,
                        ),
                    )
                }
            }
        } ?: emptyList()
    }
}
