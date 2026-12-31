package com.enfold.studio

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal const val ACTION_PHOTO_CAPTURE = "com.enfold.studio.action.PHOTO_CAPTURE"

class CameraOutputProvider : FileProvider()

class CaptureShareProvider : FileProvider() {
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("Capture shares are read-only")
        return super.openFile(uri, mode)
    }

    override fun getType(uri: Uri): String = uri.getQueryParameter("mime")
        ?.takeIf(MIME_TYPE::matches) ?: super.getType(uri) ?: "application/octet-stream"

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw SecurityException("Capture shares are read-only")
}

internal class EnfoldTakePhoto : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        clipData = ClipData.newRawUri("Camera output", input)
    }
}

private val CAMERA_NAME = Regex("Photo-[0-9]+[.]jpg")
private val MIME_TYPE = Regex("[a-zA-Z0-9!#$&^_.+-]+/[a-zA-Z0-9!#$&^_.+-]+")
private val CAMERA_OUTPUT_LIFETIME = TimeUnit.DAYS.toMillis(1)

private fun cameraDirectory(context: Context) = File(context.filesDir, "camera-output")

internal fun createCameraOutput(context: Context): File {
    val directory = cameraDirectory(context)
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException("Cannot create the private camera output directory")
    }
    return File.createTempFile("Photo-", ".jpg", directory)
}

internal fun restoredCameraOutput(context: Context, name: String?): File? =
    name?.takeIf(CAMERA_NAME::matches)?.let { File(cameraDirectory(context), it) }

internal fun cleanCameraOutputs(context: Context, retainedName: String?) {
    val expired = System.currentTimeMillis() - CAMERA_OUTPUT_LIFETIME
    cameraDirectory(context).listFiles().orEmpty().filter {
        it.name != retainedName && CAMERA_NAME.matches(it.name) && it.isFile && it.lastModified() < expired
    }.forEach { it.delete() }
}

private fun cameraAuthority(context: Context) = "${context.packageName}.camera-output"

internal fun cameraOutputUri(context: Context, output: File): Uri =
    FileProvider.getUriForFile(context, cameraAuthority(context), output)

internal fun revokeCameraOutput(context: Context, output: File) {
    context.revokeUriPermission(
        cameraOutputUri(context, output),
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
}

internal fun outboundShareIntent(context: Context, capture: Capture, asset: (String) -> File): Intent {
    val outgoing = Intent(Intent.ACTION_SEND)
    val hash = capture.asset
    if (hash == null) {
        return outgoing.setType("text/plain").putExtra(Intent.EXTRA_TEXT, requireNotNull(capture.text))
    }
    val original = asset(hash)
    require(original.isFile)
    val name = capture.name.orEmpty().substringAfterLast('/').substringAfterLast('\\')
        .filterNot(Char::isISOControl).take(200).ifBlank { "attachment" }
    val mime = capture.mime?.takeIf(MIME_TYPE::matches)
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        ?: when (capture.kind) {
            "image" -> "image/*"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.capture-share", original, name)
        .buildUpon().appendQueryParameter("mime", mime).build()
    return outgoing.setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(name, uri) }
}
