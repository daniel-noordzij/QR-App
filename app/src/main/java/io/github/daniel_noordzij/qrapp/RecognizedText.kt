package io.github.daniel_noordzij.qrapp

import android.graphics.PointF
import com.google.mlkit.vision.text.Text

/** Text read from an image (OCR). Kept in memory only. */
class RecognizedText(
    /** All the text, line by line, as used by Copy all. */
    val fullText: String,
    /** The lines that can be selected on the image. */
    val lines: List<TextLine>,
)

/**
 * One line of text and where it is, in the coordinates of the image it was read from.
 * [corners] go clockwise from the top-left corner of the text, so they follow its slant.
 */
class TextLine(val text: String, val corners: List<PointF>)

/** Turns OCR output into a result, or null when no text was found. */
fun Text.toRecognizedText(): RecognizedText? {
    val fullText = text.trim()
    if (fullText.isEmpty()) return null
    val lines = textBlocks.flatMap { it.lines }.mapNotNull { line ->
        val lineText = line.text.trim()
        val corners = line.cornerPoints?.takeIf { it.size == 4 }?.toPointFs()
            ?: line.boundingBox?.toCorners()
        if (lineText.isEmpty() || corners == null) null else TextLine(lineText, corners)
    }
    return RecognizedText(fullText, lines)
}
