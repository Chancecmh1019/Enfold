package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebArticleMarkupTest {
    @Test fun explicitArticleBodyWinsOverNavigationAndRelatedDates() {
        val body = "The city approved a pilot workshop for local library visitors. ".repeat(3)
        val html = """
            <nav><p>投訴爆料</p></nav><main>
            <h1>Library opens a repair workshop</h1>
            <article><div itemprop="articleBody">
              <p>$body</p>
              <aside><p>2027/01/02 16:25</p></aside>
              <p>Bring your own tools.</p>
            </div><div class="related-articles"><p>Travel and food</p></div></article>
            </main><footer>Privacy policy</footer>
        """.trimIndent()
        val selected = requireNotNull(selectWebArticleMarkup(html))
        assertEquals("Library opens a repair workshop", selected.headline)
        assertTrue(selected.body.contains("Bring your own tools"))
        listOf("投訴爆料", "16:25", "Travel and food", "Privacy policy")
            .forEach { assertFalse(selected.body.contains(it)) }
    }

    @Test fun plainPageKeepsItsContentWhenOnlyNavigationIsRecognizable() {
        val cleaned = selectWebArticleMarkup("<nav>Navigation</nav><div><p>Sign-off is optional.</p></div>")
        assertNotNull(cleaned)
        assertTrue(cleaned!!.body.contains("Sign-off is optional."))
        assertFalse(cleaned.body.contains("Navigation"))
    }
}
