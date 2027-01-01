package com.enfold.studio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class OrganizerPromptFormatTest {
    private val qwen = ("<|im_start|>system\nKeep facts.<|im_end|>\n" +
        "<|im_start|>user\n1: 臺南，請確認。<|im_end|>\n" +
        "<|im_start|>assistant\n<think>\n\n</think>\n\n").encodeToByteArray()

    @Test fun keepsCurrentQwenPromptUnchanged() {
        assertArrayEquals(qwen, adaptOrganizerPrompt(qwen, OrganizerPromptFormat.Qwen))
    }

    @Test fun lfmDoesNotInheritTheQwenEmptyThinkSuffix() {
        assertEquals(qwen.decodeToString().substringBefore("<think>"),
            adaptOrganizerPrompt(qwen, OrganizerPromptFormat.Lfm).decodeToString())
    }

    @Test fun graniteUsesRoleDelimitersAndPreservesBothMessages() {
        assertEquals(
            "<|start_of_role|>system<|end_of_role|>Keep facts.<|end_of_text|>\n" +
                "<|start_of_role|>user<|end_of_role|>1: 臺南，請確認。<|end_of_text|>\n" +
                "<|start_of_role|>assistant<|end_of_role|>",
            adaptOrganizerPrompt(qwen, OrganizerPromptFormat.Granite).decodeToString(),
        )
    }
}
