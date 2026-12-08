package io.github.daniel_noordzij.qrapp.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import io.github.daniel_noordzij.qrapp.copyToClipboard

/**
 * Sends text copied from a selection (the Copy item of the selection toolbar) through
 * [copyToClipboard], so it is marked sensitive just like text copied with the Copy buttons.
 */
@Composable
fun SensitiveCopies(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val platform = LocalClipboard.current
    val clipboard = remember(context, platform) { SensitiveClipboard(context, platform) }
    CompositionLocalProvider(LocalClipboard provides clipboard, content = content)
}

private class SensitiveClipboard(
    private val context: Context,
    private val platform: Clipboard,
) : Clipboard {
    override suspend fun getClipEntry(): ClipEntry? = platform.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val clip = clipEntry?.clipData
        if (clip == null || clip.itemCount == 0) {
            platform.setClipEntry(clipEntry)
            return
        }
        val text = buildString {
            for (i in 0 until clip.itemCount) append(clip.getItemAt(i).coerceToText(context))
        }
        copyToClipboard(context, text)
    }

    override val nativeClipboard: ClipboardManager
        get() = platform.nativeClipboard
}
