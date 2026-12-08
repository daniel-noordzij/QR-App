package io.github.daniel_noordzij.qrapp

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface ScanState {
    data object Scanning : ScanState
    data object Processing : ScanState
    /** Reading the text in a frozen camera frame or a picked image (OCR). */
    class Recognizing(val image: Bitmap) : ScanState
    class Found(val code: ScannedCode, val image: Bitmap?) : ScanState
    class TextFound(val text: RecognizedText, val image: Bitmap) : ScanState
    class Failed(
        @param:StringRes val message: Int,
        val image: Bitmap?,
        val offerImagePick: Boolean = true,
    ) : ScanState
}

/**
 * Holds the current scan in memory only. Nothing here is written to disk or to saved
 * instance state, so a scan disappears when the process ends.
 */
class ScanViewModel(application: Application) : AndroidViewModel(application) {
    val scanner: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build(),
    )
    private val textRecognizer: TextRecognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    var state: ScanState by mutableStateOf(ScanState.Scanning)
        private set

    var torchOn by mutableStateOf(false)

    var cameraPermissionRequested = false
    var cameraPermissionDeniedPermanently by mutableStateOf(false)

    private var job: Job? = null

    /** Whether the current image came from the photo picker or a share, not the camera. */
    private var imageFromPicker = false

    fun onCodeDetected(code: ScannedCode, frame: Bitmap?) {
        if (state == ScanState.Scanning) {
            imageFromPicker = false
            state = ScanState.Found(code, frame)
        }
    }

    /** Reads the text in a frozen camera frame, or in the image a code was just found in. */
    fun recognizeText(image: Bitmap) {
        when (state) {
            ScanState.Scanning -> imageFromPicker = false
            is ScanState.Found -> Unit
            else -> return
        }
        job?.cancel()
        state = ScanState.Recognizing(image)
        job = viewModelScope.launch {
            val text = readText(image)
            state = when {
                text != null -> ScanState.TextFound(text, image)
                imageFromPicker -> ScanState.Failed(R.string.no_text_in_image, image)
                else -> ScanState.Failed(R.string.no_text_found, image, offerImagePick = false)
            }
        }
    }

    /** Looks for a code in the image first, then for text. */
    fun scanImage(uri: Uri) {
        job?.cancel()
        imageFromPicker = true
        state = ScanState.Processing
        job = viewModelScope.launch {
            val bitmap = try {
                withContext(Dispatchers.IO) { decodeBitmap(getApplication<Application>(), uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (bitmap == null) {
                state = ScanState.Failed(R.string.image_unreadable, null)
                return@launch
            }
            val code = try {
                scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
                    .closestTo(bitmap.width / 2f, bitmap.height / 2f)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (code != null) {
                state = ScanState.Found(code, bitmap)
                return@launch
            }
            state = ScanState.Recognizing(bitmap)
            val text = readText(bitmap)
            state = if (text != null) {
                ScanState.TextFound(text, bitmap)
            } else {
                ScanState.Failed(R.string.nothing_in_image, bitmap)
            }
        }
    }

    private suspend fun readText(image: Bitmap): RecognizedText? = try {
        textRecognizer.process(InputImage.fromBitmap(image, 0)).await().toRecognizedText()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    fun scanAgain() {
        job?.cancel()
        job = null
        state = ScanState.Scanning
    }

    override fun onCleared() {
        scanner.close()
        textRecognizer.close()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
