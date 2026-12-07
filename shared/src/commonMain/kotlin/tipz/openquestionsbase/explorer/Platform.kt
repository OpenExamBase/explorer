package tipz.openquestionsbase.explorer

import tipz.openquestionsbase.explorer.model.QuestionDocument

interface Platform {
    val name: String
    fun exportToPdf(document: QuestionDocument, fileName: String): Boolean
    fun choosePdfSaveLocation(suggestedName: String): String?
}

expect fun getPlatform(): Platform