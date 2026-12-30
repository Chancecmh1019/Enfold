package com.enfold.studio.shared

object SearchText {
    fun normalize(value: String): String = value.lowercase()
    fun grams(value: String): List<String> {
        val text = normalize(value)
        val glyphs = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            val width = if (text[index].isHighSurrogate() && index + 1 < text.length &&
                text[index + 1].isLowSurrogate()) 2 else 1
            glyphs += text.substring(index, index + width)
            index += width
        }
        return glyphs.zipWithNext { a, b -> a + b }
    }
}
