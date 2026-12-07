package tipz.openquestionsbase.explorer

import android.os.Build
import tipz.openquestionsbase.explorer.model.QuestionDocument

class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
    override fun exportToPdf(document: QuestionDocument, fileName: String): Boolean {
        // Not implemented on Android yet
        return false
    }
    override fun choosePdfSaveLocation(suggestedName: String): String? {
        // Not implemented on Android yet
        return null
    }
}

actual fun getPlatform(): Platform = AndroidPlatform()