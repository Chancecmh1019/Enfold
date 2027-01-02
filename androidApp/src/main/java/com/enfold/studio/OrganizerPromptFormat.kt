package com.enfold.studio

/** Reframe the same two trusted-role messages for the selected publisher template. */
internal enum class OrganizerPromptFormat(val prependBos: Boolean = false) {
    Qwen, Lfm(true), Granite, LfmReasoning(true), Gemma(true),
}

internal fun adaptOrganizerPrompt(prompt: ByteArray, format: OrganizerPromptFormat): ByteArray {
    if (format == OrganizerPromptFormat.Qwen) return prompt
    val template = prompt.decodeToString(throwOnInvalidSequence = true)
    val systemStart = "<|im_start|>system\n"
    val userStart = "<|im_end|>\n<|im_start|>user\n"
    val assistantStart = "<|im_end|>\n<|im_start|>assistant\n"
    val emptyThink = "<think>\n\n</think>\n\n"
    require(template.startsWith(systemStart) && template.endsWith(assistantStart + emptyThink))
    val first = template.indexOf(userStart, systemStart.length)
    require(first >= systemStart.length)
    val system = template.substring(systemStart.length, first)
    val user = template.substring(first + userStart.length,
        template.length - assistantStart.length - emptyThink.length)
    fun escapeRoles(text: String): String = text
        .replace("<|", "<\u200B|")
        .replace("<start_of_turn>", "<\u200Bstart_of_turn>")
        .replace("<end_of_turn>", "<\u200Bend_of_turn>")
        .replace("<bos>", "<\u200Bbos>")
        .replace("<eos>", "<\u200Beos>")
        .replace("<think>", "<\u200Bthink>")
        .replace("</think>", "</\u200Bthink>")
    val safeSystem = escapeRoles(system)
    val safeUser = escapeRoles(user)
    return when (format) {
        OrganizerPromptFormat.Lfm -> (systemStart + safeSystem + userStart + safeUser + assistantStart).encodeToByteArray()
        OrganizerPromptFormat.LfmReasoning ->
            (systemStart + safeSystem + userStart + safeUser + assistantStart + "<think></think>").encodeToByteArray()
        OrganizerPromptFormat.Gemma ->
            "<start_of_turn>user\n$safeSystem\n\n$safeUser<end_of_turn>\n<start_of_turn>model\n".encodeToByteArray()
        OrganizerPromptFormat.Granite -> (
            "<|start_of_role|>system<|end_of_role|>" + safeSystem + "<|end_of_text|>\n" +
                "<|start_of_role|>user<|end_of_role|>" + safeUser + "<|end_of_text|>\n" +
                "<|start_of_role|>assistant<|end_of_role|>"
            ).encodeToByteArray()
        OrganizerPromptFormat.Qwen -> prompt
    }
}
