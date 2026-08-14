package app.gaslk.core.security

import android.content.Context
import java.io.File

/** Clears private document materialization/archive directories on logout/session expiry. */
class PrivateFilesCleaner(context: Context) {
    private val archiveDir = File(context.filesDir, "receipt_archive")
    private val viewDir = File(context.cacheDir, "receipt_view")
    private val downloadDir = File(context.cacheDir, "receipt_download")

    fun clear() {
        listOf(archiveDir, viewDir, downloadDir).forEach { directory ->
            runCatching { if (directory.exists()) directory.deleteRecursively() }
        }
    }
}
