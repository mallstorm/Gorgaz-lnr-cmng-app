package app.gaslk.feature.receipts

import android.content.Context
import app.gaslk.core.model.Receipt
import app.gaslk.core.security.EncryptedFileStore
import java.io.File
import java.security.MessageDigest

class ReceiptArchive(private val context: Context, private val encryptedFiles: EncryptedFileStore) {
    fun encryptedFile(receipt: Receipt): File = File(File(context.filesDir, "receipt_archive"), "${fingerprint(receipt.url)}.glk")
    fun transientPdf(receipt: Receipt): File = File(File(context.cacheDir, "receipt_view"), "${fingerprint(receipt.url)}.pdf")
    fun downloadTemp(receipt: Receipt): File = File(File(context.cacheDir, "receipt_download"), "${fingerprint(receipt.url)}.pdf")
    fun contains(receipt: Receipt): Boolean = encryptedFile(receipt).let { it.exists() && it.length() > 16 }
    fun archive(receipt: Receipt, clearPdf: File) {
        val target = encryptedFile(receipt)
        try {
            encryptedFiles.encrypt(clearPdf, target)
        } catch (t: Throwable) {
            target.delete()
            throw t
        } finally {
            clearPdf.delete()
        }
    }
    fun materialize(receipt: Receipt): File {
        val target = transientPdf(receipt)
        if (target.exists()) target.delete()
        return try {
            encryptedFiles.decrypt(encryptedFile(receipt), target)
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
    }
    fun clearTransient() { File(context.cacheDir,"receipt_view").deleteRecursively(); File(context.cacheDir,"receipt_download").deleteRecursively() }
    private fun fingerprint(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(12).joinToString(""){"%02x".format(it.toInt() and 0xff)}
}
