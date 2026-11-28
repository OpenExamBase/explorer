package tipz.openquestionsbase.explorer.data

import tipz.openquestionsbase.explorer.model.QuestionDocument

class QuestionRepository(
    private val loader: QuestionDatabaseLoader = QuestionDatabaseLoader(),
) {

    suspend fun load(source: DatabaseSource): DatabaseLoadResult =
        loader.load(source)

    fun parse(yaml: String, sourceName: String): QuestionDocument =
        QuestionDocumentParser.parse(yaml, sourceName)
}
