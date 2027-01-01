package com.enfold.studio

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest

/** Raw ML Kit line in reading order. Coordinates are normalized to the upright image. */
internal data class OrganizerOcrLine(
    val text: String,
    val block: Int,
    val order: Int,
    val left: Int?,
    val top: Int?,
    val right: Int?,
    val bottom: Int?,
)

/**
 * Stores spans and geometry, never the recognized words themselves.
 * The raw-text digest prevents joining stale boxes to a subsequent recognition.
 */
internal object OrganizerOcrLayout {
    const val maxLines = 512
    private const val version = 1
    // Version, asset digest string, raw-text digest, line count, then 18 bytes/line.
    const val maxBytes = 1 + 66 + 32 + 2 + 18 * maxLines
    private val assetDigest = Regex("[0-9a-f]{64}")

    fun encode(raw: String, asset: String, lines: List<OrganizerOcrLine>): ByteArray? {
        if (!assetDigest.matches(asset) || lines.size !in 1..maxLines) return null
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { data ->
            data.writeByte(version)
            data.writeUTF(asset)
            data.write(digest(raw))
            data.writeShort(lines.size)
            var cursor = 0
            var previousBlock = 0
            for ((order, line) in lines.withIndex()) {
                if (line.order != order || line.block !in previousBlock..maxLines || line.text.isBlank()) return null
                val start = raw.indexOf(line.text, cursor)
                if (start < 0 || !raw.isBlankFrom(cursor, start)) return null
                val end = start + line.text.length
                if (!line.hasValidBounds()) return null
                data.writeInt(start)
                data.writeInt(end)
                data.writeShort(line.block)
                for (value in listOf(line.left, line.top, line.right, line.bottom)) data.writeShort(value ?: -1)
                cursor = end
                previousBlock = line.block
            }
            // Do not claim that a partial alignment describes the whole recognized image.
            if (!raw.isBlankFrom(cursor, raw.length)) return null
        }
        return output.toByteArray()
    }

    fun decode(raw: String, asset: String, bytes: ByteArray): List<OrganizerOcrLine>? {
        if (!assetDigest.matches(asset) || bytes.size > maxBytes) return null
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use { data ->
                if (data.readUnsignedByte() != version || data.readUTF() != asset) return null
                val hash = ByteArray(32).also(data::readFully)
                if (!hash.contentEquals(digest(raw))) return null
                val count = data.readUnsignedShort()
                if (count !in 1..maxLines) return null
                var cursor = 0
                var previousBlock = 0
                val lines = List(count) { order ->
                    val start = data.readInt()
                    val end = data.readInt()
                    val block = data.readUnsignedShort()
                    if (start !in cursor until raw.length || end !in (start + 1)..raw.length ||
                        block !in previousBlock..maxLines || !raw.isBlankFrom(cursor, start)) return null
                    val line = OrganizerOcrLine(
                        raw.substring(start, end), block, order, data.readBound(), data.readBound(),
                        data.readBound(), data.readBound(),
                    )
                    if (line.text.isBlank() || !line.hasValidBounds()) return null
                    cursor = end
                    previousBlock = block
                    line
                }
                if (data.read() != -1 || !raw.isBlankFrom(cursor, raw.length)) null else lines
            }
        } catch (_: java.io.IOException) {
            null
        }
    }

    private fun DataInputStream.readBound(): Int? = readShort().toInt().takeUnless { it == -1 }

    private fun OrganizerOcrLine.hasValidBounds(): Boolean {
        if (left == null || top == null || right == null || bottom == null) {
            return left == null && top == null && right == null && bottom == null
        }
        return left in 0..1000 && top in 0..1000 && right in left..1000 && bottom in top..1000
    }

    private fun String.isBlankFrom(start: Int, end: Int) = (start until end).all { this[it].isWhitespace() }

    private fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
}
