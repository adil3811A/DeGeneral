package com.adll.de_general.core.ui.components

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val NO_PICKER = "This phone has no app that can choose a file."

/** What a new export file is created as. */
private const val MARKDOWN = "text/markdown"

/**
 * What the open dialog offers. Wide on purpose: many file managers label `.md` as plain text or as
 * an unknown binary, and a picker that greys out the person's own export is worse than one that
 * lets them choose a wrong file — `parseExport` refuses that with a clear message.
 */
private val OPENABLE = arrayOf("*/*")

/**
 * Far larger than any journal, small enough that picking a video by mistake does not read
 * gigabytes into memory before being told it is not an export.
 */
private const val MAX_READ_BYTES = 32L * 1024 * 1024

/**
 * The Storage Access Framework: `CreateDocument` to save, `OpenDocument` to read. No storage
 * permission is involved — the person picks the file, and the app gets access to that one file.
 *
 * Reads and writes go through [ContentResolver] on [Dispatchers.IO], never the main thread.
 */
@Composable
actual fun rememberTextFilePicker(
    textToSave: suspend () -> String,
    onSaved: (FileOutcome<Unit>) -> Unit,
    onOpened: (FileOutcome<String>) -> Unit,
): TextFilePicker {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val scope = rememberCoroutineScope()
    val currentText by rememberUpdatedState(textToSave)
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnOpened by rememberUpdatedState(onOpened)

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(MARKDOWN),
    ) { uri ->
        if (uri == null) {
            currentOnSaved(FileOutcome.Cancelled)
        } else {
            scope.launch { currentOnSaved(write(resolver, uri) { currentText() }) }
        }
    }

    val opener = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            currentOnOpened(FileOutcome.Cancelled)
        } else {
            scope.launch { currentOnOpened(read(resolver, uri)) }
        }
    }

    return remember(saver, opener) {
        // A phone with the system document UI disabled has nothing to answer the intent, and
        // launch() throws rather than returning. Reported like any other failure.
        TextFilePicker(
            save = { name ->
                try {
                    saver.launch(name)
                } catch (missing: ActivityNotFoundException) {
                    currentOnSaved(FileOutcome.Failed(NO_PICKER))
                }
            },
            open = {
                try {
                    opener.launch(OPENABLE)
                } catch (missing: ActivityNotFoundException) {
                    currentOnOpened(FileOutcome.Failed(NO_PICKER))
                }
            },
        )
    }
}

private suspend fun write(
    resolver: ContentResolver,
    uri: Uri,
    text: suspend () -> String,
): FileOutcome<Unit> = try {
    val bytes = text().encodeToByteArray()
    withContext(Dispatchers.IO) {
        // Plain "w". CreateDocument always hands back a new, empty document, so there is no older
        // tail to truncate — and "wt" is refused outright by some providers.
        val stream = checkNotNull(resolver.openOutputStream(uri, "w")) {
            "The file could not be opened for writing."
        }
        stream.use { it.write(bytes) }
    }
    FileOutcome.Done(Unit)
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (failure: Exception) {
    FileOutcome.Failed(failure.message ?: "The file could not be saved.")
}

private suspend fun read(resolver: ContentResolver, uri: Uri): FileOutcome<String> = try {
    val text = withContext(Dispatchers.IO) {
        val stream = checkNotNull(resolver.openInputStream(uri)) { "The file could not be opened." }
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                check(total <= MAX_READ_BYTES) {
                    "That file is too large to be a DeGeneral export."
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray().decodeToString()
        }
    }
    FileOutcome.Done(text)
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (failure: Exception) {
    FileOutcome.Failed(failure.message ?: "The file could not be read.")
}
