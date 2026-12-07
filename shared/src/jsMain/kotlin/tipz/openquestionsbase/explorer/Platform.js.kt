package tipz.openquestionsbase.explorer

import web.navigator.navigator
import tipz.openquestionsbase.explorer.model.QuestionDocument

class JsPlatform: Platform {
    private val userAgent = navigator.userAgent
    private val browserList = listOf("Chrome", "Firefox", "Safari", "Edge")

    override val name: String = userAgent.findAnyOf(browserList, ignoreCase = true)
            ?.let { (startIndex) -> userAgent.substring(startIndex).substringBefore(" ") }
            ?: "Unknown"
    
    override fun exportToPdf(document: QuestionDocument, fileName: String): Boolean {
        // Not implemented on JS/WASM yet
        return false
    }
    
    override fun choosePdfSaveLocation(suggestedName: String): String? {
        // Not implemented on JS/WASM yet
        return null
    }
}

actual fun getPlatform(): Platform = JsPlatform()