package com.enfold.studio

import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * A versioned password-encrypted envelope around an ordinary Enfold ZIP backup.
 * The outer header contains the format identifier, version and random KDF salt.
 */
internal object EncryptedBackup {
    private val magic = "ENFOLDBK".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 32
    private const val ITERATIONS = 600_000
    private const val SEGMENT_BYTES = 64 * 1024

    class AuthenticationException(cause: IOException) :
        IOException("Wrong password or damaged encrypted backup", cause)

    /** Recognize this format even when a future version cannot yet be opened. */
    fun isEncrypted(input: BufferedInputStream): Boolean {
        input.mark(magic.size)
        return try {
            magic.all { input.read() == (it.toInt() and 0xff) }
        } finally {
            input.reset()
        }
    }

    suspend fun encrypt(
        output: OutputStream,
        password: CharArray,
        writeBackup: suspend (OutputStream) -> Unit,
    ) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val header = magic + VERSION + salt
        val aead = primitive(password, salt)
        output.write(header)
        val ciphertext = aead.newEncryptingStream(keepOpen(output), header)
        // The ZIP writer owns its stream. Finish the AEAD only if the ZIP writer succeeds.
        writeBackup(keepOpen(ciphertext))
        ciphertext.close()
    }

    /**
     * Authenticate through the final segment. A failed call can have written an authenticated
     * prefix, so the caller must use private staging and must not publish it unless this returns.
     */
    suspend fun decrypt(input: InputStream, output: OutputStream, password: CharArray) {
        val header = ByteArray(magic.size + 1 + SALT_BYTES)
        try {
            DataInputStream(input).readFully(header)
        } catch (failure: EOFException) {
            throw AuthenticationException(failure)
        }
        if (!header.copyOfRange(0, magic.size).contentEquals(magic)) {
            throw IOException("Invalid encrypted backup header")
        }
        if (header[magic.size] != VERSION) {
            throw IOException("Unsupported encrypted backup version")
        }
        val aead = primitive(password, header.copyOfRange(magic.size + 1, header.size))
        val decrypted = try {
            aead.newDecryptingStream(input, header)
        } catch (failure: GeneralSecurityException) {
            throw IOException("Could not open encrypted backup", failure)
        } catch (failure: IOException) {
            throw AuthenticationException(failure)
        }
        decrypted.use {
            val buffer = ByteArray(32 * 1024)
            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val bytes = try {
                        decrypted.read(buffer)
                    } catch (failure: IOException) {
                        throw AuthenticationException(failure)
                    }
                    if (bytes < 0) break
                    output.write(buffer, 0, bytes)
                }
            } finally {
                buffer.fill(0)
            }
        }
    }

    private fun primitive(password: CharArray, salt: ByteArray): StreamingAead {
        require(password.isNotEmpty()) { "A password is required" }
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BYTES * 8)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            // Tink handles authenticated framing, subkey derivation and nonces.
            AesGcmHkdfStreaming(key, "HmacSHA256", KEY_BYTES, SEGMENT_BYTES, 0)
        } finally {
            key.fill(0)
        }
    }

    private fun keepOpen(output: OutputStream) = object : OutputStream() {
        override fun write(value: Int) = output.write(value)
        override fun write(bytes: ByteArray, offset: Int, count: Int) = output.write(bytes, offset, count)
        override fun flush() = output.flush()
        override fun close() = flush()
    }
}
