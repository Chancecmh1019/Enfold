package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyMarkdownTest {
    @Test fun softWrappedParagraphsAndHeadingsAreReadableBlocks() {
        val text = "# Policy\n\n## Section\n\nFirst line\ncontinues here.\n\n- Bullet\n"
        assertEquals(listOf(
            PolicyBlock(PolicyBlockKind.Heading, "Section"),
            PolicyBlock(PolicyBlockKind.Paragraph, "First line continues here."),
            PolicyBlock(PolicyBlockKind.Bullet, "Bullet"),
        ), parsePolicyMarkdown(text))
    }

    @Test fun labelsStayReadableAndOnlyHttpsLinksAreClickable() {
        assertEquals(listOf(
            PolicySpan("政策"), PolicySpan("摘要", bold = true), PolicySpan("："),
            PolicySpan("官方", url = "https://example.org/policy"), PolicySpan("、"),
            PolicySpan("其他"),
        ), policySpans("政策**摘要**：[官方](https://example.org/policy)、[其他](intent:open)"))
    }
}
