package com.noorzzz.nhspectrum.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler

private const val FLASHER = "https://n00rzday1-ship-it.github.io/NHSpectrum/"

private fun copyLink(context: Context) {
    val message = try {
        checkNotNull(context.getSystemService(ClipboardManager::class.java))
            .setPrimaryClip(ClipData.newPlainText("NHSpectrum web flasher", FLASHER))
        "Link copied. Open in desktop Chrome or Edge."
    } catch (_: RuntimeException) { FLASHER }
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

// Fixed URL only. No board data, serial port operations or reset when opening the page.
@Composable
internal fun webFlasherAction(): () -> Unit {
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    return {
        try { handler.openUri(FLASHER) }
        catch (_: RuntimeException) { copyLink(context) }
    }
}

@Composable
internal fun WebFlasherButton(label: String = "Firmware") {
    TextButton(onClick = webFlasherAction()) { Text(label) }
}

@Composable
internal fun CopyFlasherLink() {
    val context = LocalContext.current
    TextButton(onClick = { copyLink(context) }) { Text("Copy link") }
}
