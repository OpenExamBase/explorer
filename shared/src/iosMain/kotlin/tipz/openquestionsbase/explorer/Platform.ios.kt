package tipz.openquestionsbase.explorer

import platform.UIKit.UIDevice
import tipz.openquestionsbase.explorer.model.QuestionDocument

class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override fun exportToPdf(document: QuestionDocument, fileName: String): Boolean {
        // Not implemented on iOS yet
        return false
    }
    override fun choosePdfSaveLocation(suggestedName: String): String? {
        // Not implemented on iOS yet
        return null
    }
}

actual fun getPlatform(): Platform = IOSPlatform()