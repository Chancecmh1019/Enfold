package com.enfold.studio

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

internal sealed interface WebReadResult {
    data class Success(val body: String, val isHtml: Boolean, val partial: Boolean) : WebReadResult
    data class Failure(val reason: WebReadFailure, val httpStatus: Int? = null) : WebReadResult
}

internal enum class WebReadFailure {
    InvalidAddress, UnsafeDestination, Cleartext, Network, Timeout, RedirectLimit, HttpStatus,
    UnsupportedContent, InvalidResponse, Empty,
}

/** A one-shot, credential-free HTTPS reader for use only after the caller's opt-in. */
internal object PublicWebReader {
    private const val REQUEST_MILLIS = 12_000L
    private val dns = ThreadPoolExecutor(2, 2, 5, TimeUnit.SECONDS, ArrayBlockingQueue(4),
        { work -> Thread(work, "enfold-web-dns").apply { isDaemon = true } })
        .apply { allowCoreThreadTimeOut(true) }
    private val timer = ScheduledThreadPoolExecutor(1) { work ->
        Thread(work, "enfold-web-deadline").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
    private val tls by lazy {
        SSLContext.getInstance("TLS").apply { init(emptyArray(), null, null) }.socketFactory
    }

    /** Blocks on bounded DNS and socket I/O; the caller owns cancellation and IO dispatch. */
    fun read(address: String): WebReadResult {
        val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REQUEST_MILLIS)
        fun timeLeft(): Long {
            val remaining = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())
            if (remaining <= 0) throw TimeoutException()
            return remaining
        }
        return readPublicWeb(
            address,
            resolve = { host ->
                val lookup = dns.submit<List<InetAddress>> { InetAddress.getAllByName(host).toList() }
                try { lookup.get(timeLeft(), TimeUnit.MILLISECONDS) }
                finally { lookup.cancel(true) }
            },
            exchange = { request, ip, consume ->
                Socket(Proxy.NO_PROXY).use { raw ->
                    val closeAtDeadline = timer.schedule({ runCatching { raw.close() } }, timeLeft(), TimeUnit.MILLISECONDS)
                    try {
                        raw.soTimeout = timeLeft().toInt()
                        raw.connect(InetSocketAddress(ip, 443), timeLeft().toInt())
                        check(raw.inetAddress == ip)
                        (tls.createSocket(raw, request.host, 443, true) as SSLSocket).use { secure ->
                            secure.soTimeout = timeLeft().toInt()
                            secure.enabledProtocols = secure.supportedProtocols.filter { it in setOf("TLSv1.2", "TLSv1.3") }
                                .toTypedArray()
                            secure.sslParameters = secure.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                            secure.startHandshake()
                            val output = secure.outputStream
                            output.write(request.header.toByteArray(Charsets.US_ASCII))
                            output.flush()
                            consume(secure.inputStream.buffered())
                        }
                    } catch (failure: IOException) {
                        timeLeft()
                        throw failure
                    } finally {
                        closeAtDeadline.cancel(false)
                    }
                }
            },
        )
    }
}

internal data class PublicWebRequest(val host: String, val header: String)

private class ReadRefusal(val reason: WebReadFailure, val httpStatus: Int? = null) : Exception()
private fun refuse(reason: WebReadFailure, status: Int? = null): Nothing = throw ReadRefusal(reason, status)
private const val MAX_BODY_BYTES = 1024 * 1024
private const val MAX_HEADER_BYTES = 40 * 1024
private const val MAX_LINE_BYTES = 8192
private val redirectStatus = setOf(301, 302, 303, 307, 308)

internal fun readPublicWeb(
    address: String,
    resolve: (String) -> List<InetAddress>,
    exchange: (PublicWebRequest, InetAddress, (InputStream) -> Unit) -> Unit,
): WebReadResult {
    return try {
        var uri = parsePublicAddress(address.trim())
        var redirects = 0
        while (true) {
            val host = uri.host.removePrefix("[").removeSuffix("]").lowercase(Locale.ROOT)
            val resolved = resolve(host)
            // Reject mixed public/private DNS answers too. Never pass a hostname to Socket.connect.
            if (resolved.isEmpty() || resolved.any { !isPublicWebAddress(it) }) refuse(WebReadFailure.UnsafeDestination)
            val safe = URI(uri.toASCIIString())
            val path = safe.rawPath.ifEmpty { "/" } + (safe.rawQuery?.let { "?$it" } ?: "")
            val request = PublicWebRequest(host, "GET $path HTTP/1.1\r\nHost: ${safe.host}\r\n" +
                "Connection: close\r\nAccept: text/html, application/xhtml+xml, text/plain\r\nAccept-Encoding: identity\r\n\r\n")
            var reply: WebReply? = null
            exchange(request, resolved.first()) { input -> reply = readReply(input.buffered()) }
            when (val result = requireNotNull(reply)) {
                is WebReply.Text -> return result.result
                is WebReply.Redirect -> {
                    if (redirects++ >= 4) refuse(WebReadFailure.RedirectLimit)
                    uri = parsePublicAddress(uri.resolve(result.location).toString())
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        WebReadResult.Failure(WebReadFailure.InvalidResponse)
    } catch (failure: ReadRefusal) {
        WebReadResult.Failure(failure.reason, failure.httpStatus)
    } catch (_: TimeoutException) {
        WebReadResult.Failure(WebReadFailure.Timeout)
    } catch (_: SocketTimeoutException) {
        WebReadResult.Failure(WebReadFailure.Timeout)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        WebReadResult.Failure(WebReadFailure.Network)
    } catch (_: Exception) {
        WebReadResult.Failure(WebReadFailure.Network)
    }
}

private fun parsePublicAddress(value: String): URI {
    if (value.length > 4096) refuse(WebReadFailure.InvalidAddress)
    val uri = runCatching { URI(value) }.getOrElse { refuse(WebReadFailure.InvalidAddress) }
    if (uri.rawUserInfo != null || uri.host.isNullOrBlank() || (uri.port != -1 && uri.port != 443))
        refuse(WebReadFailure.InvalidAddress)
    if (uri.scheme.equals("http", ignoreCase = true)) refuse(WebReadFailure.Cleartext)
    if (!uri.scheme.equals("https", ignoreCase = true)) refuse(WebReadFailure.InvalidAddress)
    val host = uri.host.lowercase(Locale.ROOT).trimEnd('.')
    if (('%' in host) || ('.' !in host && ':' !in host) || host in setOf("localhost", "home.arpa") ||
        listOf(".localhost", ".local", ".internal", ".home.arpa", ".test", ".invalid", ".onion").any { host.endsWith(it) })
        refuse(WebReadFailure.UnsafeDestination)
    return uri
}

/** App policy: use actual public IPv4 or regular IPv6 global unicast only. */
internal fun isPublicWebAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress) return false
    val bytes = address.address
    fun at(index: Int) = bytes[index].toInt() and 255
    return when (bytes.size) {
        4 -> {
            val a = at(0)
            val b = at(1)
            val c = at(2)
            a in 1..223 && a !in setOf(10, 127) &&
                !(a == 100 && b in 64..127) && !(a == 169 && b == 254) &&
                !(a == 172 && b in 16..31) &&
                !(a == 192 && ((b == 0 && c in setOf(0, 2)) || (b == 88 && c == 99) || b == 168)) &&
                !(a == 198 && (b in 18..19 || (b == 51 && c == 100))) &&
                !(a == 203 && b == 0 && c == 113)
        }
        16 -> {
            val a = at(0)
            val b = at(1)
            val c = at(2)
            val d = at(3)
            a in 0x20..0x3f &&
                !(a == 0x20 && (b == 2 || (b == 1 && (c <= 1 || (c == 0x0d && d == 0xb8))))) &&
                !(a == 0x3f && b == 0xff)
        }
        else -> false
    }
}

private sealed interface WebReply {
    data class Text(val result: WebReadResult.Success) : WebReply
    data class Redirect(val location: String) : WebReply
}

private fun InputStream.httpLine(limit: Int): String {
    val line = ByteArrayOutputStream()
    while (line.size() <= limit) {
        val byte = read()
        if (byte == '\r'.code) {
            if (read() != '\n'.code) refuse(WebReadFailure.InvalidResponse)
            return line.toString(Charsets.ISO_8859_1.name())
        }
        if (byte < 0 || byte == '\n'.code || (byte < 32 && byte != '\t'.code) || byte == 127)
            refuse(WebReadFailure.InvalidResponse)
        line.write(byte)
    }
    refuse(WebReadFailure.InvalidResponse)
}

private fun readReply(input: BufferedInputStream): WebReply {
    val statusLine = input.httpLine(1024)
    val status = Regex("""HTTP/1\.[01] (\d{3})(?: .*|$)""").matchEntire(statusLine)
        ?.groupValues?.get(1)?.toInt() ?: refuse(WebReadFailure.InvalidResponse)
    val headers = linkedMapOf<String, MutableList<String>>()
    var remaining = MAX_HEADER_BYTES
    while (true) {
        val line = input.httpLine(minOf(MAX_LINE_BYTES, remaining))
        remaining -= line.length + 2
        if (remaining < 0) refuse(WebReadFailure.InvalidResponse)
        if (line.isEmpty()) break
        val name = line.substringBefore(':').lowercase(Locale.ROOT)
        if (':' !in line || !name.matches(Regex("""[!#$%&'*+.^_`|~0-9a-z-]+""")))
            refuse(WebReadFailure.InvalidResponse)
        headers.getOrPut(name) { mutableListOf() }.add(line.substringAfter(':').trim())
    }
    fun header(name: String): String? = headers[name]?.let { values ->
        values.singleOrNull() ?: refuse(WebReadFailure.InvalidResponse)
    }
    if (status in redirectStatus) {
        val location = header("location")?.takeIf { it.isNotBlank() && it.length <= 4096 }
            ?: refuse(WebReadFailure.InvalidResponse)
        return WebReply.Redirect(location)
    }
    if (status == 204) refuse(WebReadFailure.Empty)
    if (status != 200) refuse(WebReadFailure.HttpStatus, status)
    val type = header("content-type") ?: refuse(WebReadFailure.UnsupportedContent)
    val mime = type.substringBefore(';').trim().lowercase(Locale.ROOT)
    val isHtml = mime in setOf("text/html", "application/xhtml+xml")
    if (!isHtml && mime != "text/plain") refuse(WebReadFailure.UnsupportedContent)
    if (header("content-encoding")?.equals("identity", ignoreCase = true) == false)
        refuse(WebReadFailure.UnsupportedContent)
    val transfer = header("transfer-encoding")
    val length = header("content-length")?.let {
        if (!it.matches(Regex("""[0-9]+"""))) refuse(WebReadFailure.InvalidResponse)
        it.toLongOrNull() ?: refuse(WebReadFailure.InvalidResponse)
    }
    if (transfer != null && (length != null || !transfer.equals("chunked", ignoreCase = true)))
        refuse(WebReadFailure.InvalidResponse)
    val charsetName = Regex("""(?:^|;)\s*charset\s*=\s*["']?([\w.-]+)""", RegexOption.IGNORE_CASE)
        .find(type)?.groupValues?.get(1)
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    val limit = MAX_BODY_BYTES + 1
    fun copy(count: Long?) {
        var left = count
        while (bytes.size() < limit && left != 0L) {
            val size = minOf(buffer.size.toLong(), (limit - bytes.size()).toLong(), left ?: Long.MAX_VALUE).toInt()
            val got = input.read(buffer, 0, size)
            if (got == -1) {
                if (left != null) refuse(WebReadFailure.InvalidResponse)
                break
            }
            bytes.write(buffer, 0, got)
            if (left != null) left -= got
        }
    }
    if (transfer != null) {
        while (bytes.size() < limit) {
            val chunk = input.httpLine(1024).substringBefore(';')
            if (!chunk.matches(Regex("""[0-9a-fA-F]+"""))) refuse(WebReadFailure.InvalidResponse)
            val count = chunk.toLongOrNull(16) ?: refuse(WebReadFailure.InvalidResponse)
            if (count == 0L) break
            copy(count)
            if (bytes.size() < limit && input.httpLine(0).isNotEmpty()) refuse(WebReadFailure.InvalidResponse)
        }
    } else copy(length)
    val partial = bytes.size() > MAX_BODY_BYTES
    val raw = bytes.toByteArray()
    val htmlDeclaration = if (isHtml && charsetName == null) {
        val prefix = String(raw, 0, minOf(raw.size, 4096), Charsets.ISO_8859_1)
        Regex("""<meta\b[^>]*?\bcharset\s*=\s*["']?([\w.-]+)""", RegexOption.IGNORE_CASE)
            .find(prefix)?.groupValues?.get(1)
    } else null
    val charset = (charsetName ?: htmlDeclaration)?.let { name ->
        runCatching { Charset.forName(name) }.getOrElse { refuse(WebReadFailure.UnsupportedContent) }
    } ?: Charsets.UTF_8
    val decoded = String(raw, 0, minOf(raw.size, MAX_BODY_BYTES), charset).removePrefix("\uFEFF")
    if (decoded.isBlank()) refuse(WebReadFailure.Empty)
    return WebReply.Text(WebReadResult.Success(decoded, isHtml, partial))
}
