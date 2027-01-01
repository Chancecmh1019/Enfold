package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PinnedModelTransferTest {
    private val source = URI("https://huggingface.co/vendor/model/resolve/fixed/model.gguf")
    private val correctSha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test fun sameOriginAndPinnedCdnAreAllowed() {
        assertEquals("huggingface.co", validatedModelRedirect(source, "/download").host)
        assertEquals("cas-bridge.xethub.hf.co",
            validatedModelRedirect(source, "https://cas-bridge.xethub.hf.co/bridge").host)
    }

    @Test fun rejectsSpoofedAndNonTlsRedirects() {
        for (candidate in listOf("https://huggingface.co.invalid/model", "http://huggingface.co/model",
            "https://huggingface.co:8443/model", "https://other@huggingface.co/model", "//127.0.0.1/model",
            "https://huggingface.co/model#fragment", "https://hf.co/model")) {
            assertThrows(candidate, IOException::class.java) { validatedModelRedirect(source, candidate) }
        }
    }

    @Test fun copiesOnlyTheExactBytesAndReportsProgress() {
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        copyPinnedModel("abc".byteInputStream(), output, 3, correctSha, {}, { progress += it })
        assertArrayEquals("abc".toByteArray(), output.toByteArray())
        assertEquals(listOf(3L), progress)
    }

    @Test fun refusesTruncatedOversizedAndAlteredBodies() {
        for (body in listOf("ab", "abcd", "xyz")) {
            val out = ByteArrayOutputStream()
            assertThrows(IOException::class.java) {
                copyPinnedModel(body.byteInputStream(), out, 3, correctSha, {}, {})
            }
            if (body.length > 3) assertEquals(0, out.size())
        }
    }

    @Test fun cancellationDoesNotPublishAnyBytes() {
        val output = ByteArrayOutputStream()
        var calls = 0
        assertThrows(CancellationException::class.java) {
            copyPinnedModel("abc".byteInputStream(), output, 3, correctSha,
                { if (++calls == 2) throw CancellationException() }, {})
        }
        assertEquals(0, output.size())
    }
}
