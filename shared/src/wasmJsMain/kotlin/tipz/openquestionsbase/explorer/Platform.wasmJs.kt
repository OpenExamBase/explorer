package tipz.openquestionsbase.explorer

import tipz.openquestionsbase.explorer.model.QuestionDocument

class WasmPlatform: Platform {
    override val name: String = "Web with Kotlin/Wasm"
    override fun exportToPdf(document: QuestionDocument, fileName: String): Boolean {
        // Not implemented on WASM yet
        return false
    }
    
    override fun choosePdfSaveLocation(suggestedName: String): String? {
        // Not implemented on WASM yet
        return null
    }
}

actual fun getPlatform(): Platform = WasmPlatform()