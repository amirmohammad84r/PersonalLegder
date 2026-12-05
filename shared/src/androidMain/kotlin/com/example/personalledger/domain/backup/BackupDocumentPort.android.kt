package com.example.personalledger.domain.backup

import android.app.Activity
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume

actual object BackupDocumentPort {
    private val activityRef = AtomicReference<Activity?>(null)
    private var createLauncher: ActivityResultLauncher<String>? = null
    private var openLauncher: ActivityResultLauncher<Array<String>>? = null
    private var pendingCreate: Continuation<Uri?>? = null
    private var pendingOpen: Continuation<Uri?>? = null

    fun bind(
        activity: Activity?,
        createDocumentLauncher: ActivityResultLauncher<String>?,
        openDocumentLauncher: ActivityResultLauncher<Array<String>>?,
    ) {
        activityRef.set(activity)
        createLauncher = createDocumentLauncher
        openLauncher = openDocumentLauncher
    }

    fun onCreateDocumentResult(uri: Uri?) {
        val cont = pendingCreate
        pendingCreate = null
        cont?.resume(uri)
    }

    fun onOpenDocumentResult(uri: Uri?) {
        val cont = pendingOpen
        pendingOpen = null
        cont?.resume(uri)
    }

    actual suspend fun exportBytes(suggestedFileName: String, bytes: ByteArray) {
        val activity = activityRef.get()
            ?: throw BackupException.IoFailure("فعالیت برنامه برای ذخیره فایل آماده نیست")
        val launcher = createLauncher
            ?: throw BackupException.IoFailure("انتخابگر ذخیره فایل آماده نیست")
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            pendingCreate = cont
            cont.invokeOnCancellation { pendingCreate = null }
            launcher.launch(suggestedFileName)
        } ?: throw BackupException.Cancelled()
        try {
            activity.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(bytes)
                stream.flush()
            } ?: throw BackupException.IoFailure("نتوانست فایل پشتیبان را بنویسد")
        } catch (e: BackupException) {
            throw e
        } catch (_: Exception) {
            throw BackupException.IoFailure("ذخیرهٔ فایل پشتیبان ناموفق بود (فضا یا دسترسی)")
        }
    }

    actual suspend fun importBytes(): ByteArray {
        val activity = activityRef.get()
            ?: throw BackupException.IoFailure("فعالیت برنامه برای انتخاب فایل آماده نیست")
        val launcher = openLauncher
            ?: throw BackupException.IoFailure("انتخابگر فایل آماده نیست")
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            pendingOpen = cont
            cont.invokeOnCancellation { pendingOpen = null }
            launcher.launch(arrayOf(BackupFormat.SUGGESTED_MIME, "*/*"))
        } ?: throw BackupException.Cancelled()
        return readUri(activity, uri)
    }

    private fun readUri(activity: Activity, uri: Uri): ByteArray {
        val resolver = activity.contentResolver
        val length = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            pfd.statSize
        } ?: -1L
        if (length > BackupFormat.MAX_FILE_BYTES) {
            throw BackupException.FileTooLarge("حجم فایل پشتیبان بیش از حد مجاز است")
        }
        return try {
            resolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > BackupFormat.MAX_FILE_BYTES) {
                    throw BackupException.FileTooLarge("حجم فایل پشتیبان بیش از حد مجاز است")
                }
                bytes
            } ?: throw BackupException.IoFailure("خواندن فایل پشتیبان ناموفق بود")
        } catch (e: BackupException) {
            throw e
        } catch (_: Exception) {
            throw BackupException.IoFailure("خواندن فایل پشتیبان ناموفق بود")
        }
    }
}
