package com.enfold.studio

/** Reframe the same two trusted-role messages for the selected publisher template. */
internal enum class OrganizerPromptFormat { Qwen, Lfm, Granite }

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
    return when (format) {
        OrganizerPromptFormat.Lfm -> (systemStart + system + userStart + user + assistantStart).encodeToByteArray()
        OrganizerPromptFormat.Granite -> (
            "<|start_of_role|>system<|end_of_role|>" + system + "<|end_of_text|>\n" +
                "<|start_of_role|>user<|end_of_role|>" + user + "<|end_of_text|>\n" +
                "<|start_of_role|>assistant<|end_of_role|>"
            ).encodeToByteArray()
        OrganizerPromptFormat.Qwen -> prompt
    }
}


internal fun SmartOrganizerModel.promptFormat(): OrganizerPromptFormat = when (this) {
    SmartOrganizerModel.Lfm -> OrganizerPromptFormat.Lfm
    SmartOrganizerModel.Granite -> OrganizerPromptFormat.Granite
    SmartOrganizerModel.ReAligned -> OrganizerPromptFormat.Qwen
}
