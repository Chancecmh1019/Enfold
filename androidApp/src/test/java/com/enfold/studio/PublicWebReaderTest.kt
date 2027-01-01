package com.enfold.studio

import java.net.InetAddress
import java.net.SocketTimeoutException
import org.junit.Assert.*
import org.junit.Test

class PublicWebReaderTest {
    private val public = InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
    private val local = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

    private fun fixture(headers: String, body: ByteArray = byteArrayOf()): ByteArray =
        ("${headers.replace("\n", "\r\n")}\r\n\r\n").toByteArray(Charsets.US_ASCII) + body

    private fun read(headers: String, body: ByteArray = byteArrayOf()): WebReadResult =
        readPublicWeb("https://example.org/", { listOf(public) }) { _, _, use ->
            use(fixture(headers, body).inputStream())
        }

    @Test fun requestPinsTheCheckedAddressAndDoesNotSendCookiesOrAuthorization() {
        val result = readPublicWeb("https://example.org/a?b=2#fragment", { host ->
            assertEquals("example.org", host)
            listOf(public)
        }) { request, peer, use ->
            assertEquals(public, peer)
            assertTrue(request.header.startsWith("GET /a?b=2 HTTP/1.1\r\nHost: example.org\r\n"))
            assertFalse(request.header.contains("Authorization"))
            assertFalse(request.header.contains("Cookie"))
            use(fixture("HTTP/1.1 200 OK\nContent-Type: text/html; charset=UTF-8\nContent-Length: 9",
                "<p>Hi</p>".toByteArray()).inputStream())
        }
        assertEquals(WebReadResult.Success("<p>Hi</p>", true, false), result)
    }

    @Test fun localMixedCleartextAndCredentialsAreRefusedBeforeTransport() {
        var calls = 0
        fun check(url: String, expected: WebReadFailure, answer: List<InetAddress> = listOf(public)) {
            val result = readPublicWeb(url, { answer }) { _, _, _ -> calls++ }
            assertEquals(WebReadResult.Failure(expected), result)
        }
        check("https://example.org/", WebReadFailure.UnsafeDestination, listOf(public, local))
        check("https://localhost/", WebReadFailure.UnsafeDestination)
        check("https://box.home.arpa/", WebReadFailure.UnsafeDestination)
        check("http://example.org/", WebReadFailure.Cleartext)
        check("https://user@example.org/", WebReadFailure.InvalidAddress)
        check("https://example.org:8443/", WebReadFailure.InvalidAddress)
        assertEquals(0, calls)
        assertFalse(isPublicWebAddress(InetAddress.getByAddress(byteArrayOf(100, 64, 0, 1))))
        val ipv6 = ByteArray(16).apply { set(0, 0x26); set(1, 0x07); set(15, 1) }
        assertTrue(isPublicWebAddress(InetAddress.getByAddress(ipv6)))
        ipv6[0] = 0x20; ipv6[1] = 0x02
        assertFalse(isPublicWebAddress(InetAddress.getByAddress(ipv6)))
    }

    @Test fun redirectsResolveRelativePathsAndRecheckEveryDestination() {
        val received = mutableListOf<String>()
        val result = readPublicWeb("https://example.org/a", { listOf(public) }) { request, _, use ->
            received += request.header.lineSequence().first()
            val response = if (received.size == 1) "HTTP/1.1 302 Found\nLocation: /b"
                else "HTTP/1.1 302 Found\nLocation: https://localhost/"
            use(fixture(response).inputStream())
        }
        assertEquals(listOf("GET /a HTTP/1.1", "GET /b HTTP/1.1"), received)
        assertEquals(WebReadResult.Failure(WebReadFailure.UnsafeDestination), result)
        assertEquals(WebReadResult.Failure(WebReadFailure.RedirectLimit),
            read("HTTP/1.1 302 Found\nLocation: /repeat"))
    }

    @Test fun chunkedDecodeAndLengthTruncationAreExplicit() {
        assertEquals(WebReadResult.Success("one two", false, false),
            read("HTTP/1.1 200 OK\nContent-Type: text/plain\nTransfer-Encoding: chunked",
                "3\r\none\r\n4\r\n two\r\n0\r\n\r\n".toByteArray()))
        val length = 1024 * 1024 + 9
        val result = read("HTTP/1.1 200 OK\nContent-Type: text/plain\nContent-Length: $length",
            ByteArray(length) { 'x'.code.toByte() }) as WebReadResult.Success
        assertEquals(1024 * 1024, result.body.length)
        assertTrue(result.partial)
    }

    @Test fun latinAndBig5PagesCanBeDecodedUsingTheirDeclarations() {
        val html = "<meta charset=Big5><p>臺灣的繁體中文網頁</p>"
        assertEquals(WebReadResult.Success(html, true, false),
            read("HTTP/1.0 200 OK\nContent-Type: text/html", html.toByteArray(java.nio.charset.Charset.forName("Big5"))))
    }

    @Test fun charsetUnsupportedContentFramingErrorsAndTimeoutDiffer() {
        assertEquals(WebReadResult.Success("café", false, false),
            read("HTTP/1.0 200 OK\nContent-Type: text/plain; charset=ISO-8859-1",
                "café".toByteArray(Charsets.ISO_8859_1)))
        assertEquals(WebReadResult.Failure(WebReadFailure.UnsupportedContent),
            read("HTTP/1.1 200 OK\nContent-Type: application/pdf", "test".toByteArray()))
        assertEquals(WebReadResult.Failure(WebReadFailure.InvalidResponse),
            read("HTTP/1.1 200 OK\nContent-Type: text/plain\nContent-Length: 7", "short".toByteArray()))
        assertEquals(WebReadResult.Failure(WebReadFailure.HttpStatus, 404), read("HTTP/1.1 404 Not Found"))
        assertEquals(WebReadResult.Failure(WebReadFailure.Timeout),
            readPublicWeb("https://example.org/", { listOf(public) }) { _, _, _ -> throw SocketTimeoutException() })
    }
}
