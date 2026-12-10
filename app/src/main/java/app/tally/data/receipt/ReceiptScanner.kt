package app.tally.data.receipt

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device OCR via Google's text recognizer. Nothing about the image leaves the phone
 * here; only the recognised text may later go to the AI provider, and only if one is set.
 */
class ReceiptScanner(private val context: Context) {

    /** A fresh private cache file for the camera app to write into. */
    fun newCaptureUri(): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "capture-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** Runs OCR and returns the text in reading order (top to bottom, left to right). */
    suspend fun recognise(uri: Uri): String = withContext(Dispatchers.IO) {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        val lines = result.textBlocks
                            .flatMap { it.lines }
                            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
                            .map { it.text.trim() }
                            .filter { it.isNotEmpty() }
                        cont.resume(lines.joinToString("\n"))
                    }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }

    /** Receipt photos are not kept by default; delete every capture once it has been read. */
    fun discardCaptures() {
        File(context.cacheDir, "receipts").listFiles()?.forEach { it.delete() }
    }
}
