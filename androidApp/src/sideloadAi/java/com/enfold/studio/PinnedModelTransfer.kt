package com.enfold.studio

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

// HTTPS delivery hosts documented by Hugging Face, including its Xet bridge.
private val modelDeliveryHosts = setOf(
    "huggingface.co",
    "cas-bridge.xethub.hf.co", "cas-bridge.xethub-eu.hf.co",
    "transfer.xethub.hf.co", "transfer.xethub-eu.hf.co",
    "us.aws.cdn.hf.co", "us.gcp.cdn.hf.co",
    "cdn-lfs.huggingface.co", "cdn-lfs-us-1.hf.co", "cdn-lfs-eu-1.hf.co",
)

internal fun validatedModelRedirect(from: URI, location: String): URI {
    val target = try { from.resolve(location) } catch (_: IllegalArgumentException) {
        throw IOException("Invalid model download URL.")
    }
    if (target.scheme != "https" ||
        target.host?.lowercase(Locale.ROOT) !in modelDeliveryHosts ||
        (target.port != -1 && target.port != 443) ||
        target.rawUserInfo != null || target.rawFragment != null) {
        throw IOException("Unexpected model download destination.")
    }
    return target
}

internal class ModelResponse(val input: InputStream, private val connection: HttpsURLConnection) : Closeable {
    override fun close() {
        try { input.close() } finally { connection.disconnect() }
    }
}

internal fun openPinnedModel(initial: URI, expectedBytes: Long, running: () -> Unit): ModelResponse {
    var next = validatedModelRedirect(initial, initial.toString())
    repeat(6) {
        running()
        val connection = next.toURL().openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept-Encoding", "identity")
        var retained = false
        try {
            when (connection.responseCode) {
                200 -> {
                    val encoding = connection.contentEncoding
                    if (encoding != null && !encoding.equals("identity", ignoreCase = true)) {
                        throw IOException("Unexpected model content encoding.")
                    }
                    val length = connection.getHeaderField("Content-Length")
                    if (length != null && length.toLongOrNull() != expectedBytes) {
                        throw IOException("Unexpected model content length.")
                    }
                    val stream = connection.inputStream
                    retained = true
                    return ModelResponse(stream, connection)
                }
                301, 302, 303, 307, 308 -> {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Model redirect has no location.")
                    next = validatedModelRedirect(next, location)
                }
                else -> throw IOException("The model endpoint did not return an artifact.")
            }
        } finally {
            if (!retained) connection.disconnect()
        }
    }
    throw IOException("Too many model download redirects.")
}

/** Copy at most the pinned size; even a correctly sized body must match its SHA-256. */
internal fun copyPinnedModel(
    input: InputStream,
    output: OutputStream,
    expectedBytes: Long,
    expectedSha256: String,
    running: () -> Unit,
    progress: (Long) -> Unit,
) {
    require(expectedBytes > 0 && expectedSha256.matches(Regex("[a-f0-9]{64}")))
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(128 * 1024)
    var transferred = 0L
    while (true) {
        running()
        val bytes = input.read(buffer)
        running()
        if (bytes < 0) break
        if (bytes == 0 || bytes > expectedBytes - transferred) throw IOException("Unexpected model body size.")
        digest.update(buffer, 0, bytes)
        output.write(buffer, 0, bytes)
        transferred += bytes
        progress(transferred)
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    if (transferred != expectedBytes || actual != expectedSha256) throw IOException("Model integrity check failed.")
}
