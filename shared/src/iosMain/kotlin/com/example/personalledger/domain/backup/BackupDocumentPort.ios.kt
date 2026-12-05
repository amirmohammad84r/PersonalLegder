package com.example.personalledger.domain.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToFile
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.memcpy
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalForeignApi::class)
actual object BackupDocumentPort {
    actual suspend fun exportBytes(suggestedFileName: String, bytes: ByteArray) {
        val tempUrl = writeTempFile(suggestedFileName, bytes)
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val presenter = topViewController()
                    ?: run {
                        cont.resumeWithException(
                            BackupException.IoFailure("صفحهٔ فعلی برای ذخیره فایل در دسترس نیست"),
                        )
                        return@suspendCancellableCoroutine
                    }
                val picker = UIDocumentPickerViewController(
                    forExportingURLs = listOf(tempUrl),
                    asCopy = true,
                )
                val delegate = ExportDelegate(cont)
                picker.delegate = delegate
                RetainBox.retain(delegate)
                cont.invokeOnCancellation {
                    RetainBox.release(delegate)
                }
                presenter.presentViewController(picker, animated = true, completion = null)
            }
        }
    }

    actual suspend fun importBytes(): ByteArray {
        val url = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val presenter = topViewController()
                    ?: run {
                        cont.resumeWithException(
                            BackupException.IoFailure("صفحهٔ فعلی برای انتخاب فایل در دسترس نیست"),
                        )
                        return@suspendCancellableCoroutine
                    }
                val types = listOf(
                    UTType.typeWithFilenameExtension(BackupFormat.FILE_EXTENSION) ?: UTTypeData,
                    UTTypeData,
                )
                val picker = UIDocumentPickerViewController(
                    forOpeningContentTypes = types,
                    asCopy = true,
                )
                val delegate = ImportDelegate(cont)
                picker.delegate = delegate
                RetainBox.retain(delegate)
                cont.invokeOnCancellation {
                    RetainBox.release(delegate)
                }
                presenter.presentViewController(picker, animated = true, completion = null)
            }
        }
        return readUrl(url)
    }

    private fun writeTempFile(name: String, bytes: ByteArray): NSURL {
        val path = NSTemporaryDirectory() + name
        val file = fopen(path, "wb")
            ?: throw BackupException.IoFailure("آماده‌سازی فایل موقت پشتیبان ناموفق بود")
        try {
            if (bytes.isNotEmpty()) {
                bytes.usePinned { pinned ->
                    val written = fwrite(pinned.addressOf(0), 1.convertSize(), bytes.size.convertSize(), file)
                    if (written.toInt() != bytes.size) {
                        throw BackupException.IoFailure("نوشتن فایل موقت پشتیبان ناموفق بود")
                    }
                }
            }
        } finally {
            fclose(file)
        }
        return NSURL.fileURLWithPath(path)
    }

    private fun readUrl(url: NSURL): ByteArray {
        url.startAccessingSecurityScopedResource()
        try {
            val data = NSData.dataWithContentsOfURL(url)
                ?: throw BackupException.IoFailure("خواندن فایل پشتیبان ناموفق بود")
            val size = data.length.toInt()
            if (size > BackupFormat.MAX_FILE_BYTES) {
                throw BackupException.FileTooLarge("حجم فایل پشتیبان بیش از حد مجاز است")
            }
            return data.toByteArray()
        } finally {
            url.stopAccessingSecurityScopedResource()
        }
    }

    private fun topViewController(): UIViewController? {
        val window = UIApplication.sharedApplication.keyWindow
            ?: UIApplication.sharedApplication.windows.firstOrNull() as? UIWindow
        var controller = window?.rootViewController
        while (controller?.presentedViewController != null) {
            controller = controller.presentedViewController
        }
        return controller
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size == 0) return out
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return out
}

private fun Int.convertSize(): platform.posix.size_t = this.toULong()

private object RetainBox {
    private val refs = mutableSetOf<Any>()
    fun retain(obj: Any) { refs.add(obj) }
    fun release(obj: Any) { refs.remove(obj) }
}

@OptIn(ExperimentalForeignApi::class)
private class ExportDelegate(
    private val cont: Continuation<Unit>,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        RetainBox.release(this)
        cont.resume(Unit)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        RetainBox.release(this)
        cont.resumeWithException(BackupException.Cancelled())
    }
}

@OptIn(ExperimentalForeignApi::class)
private class ImportDelegate(
    private val cont: Continuation<NSURL>,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        RetainBox.release(this)
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) {
            cont.resumeWithException(BackupException.Cancelled())
        } else {
            cont.resume(url)
        }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        RetainBox.release(this)
        cont.resumeWithException(BackupException.Cancelled())
    }
}
