package com.hopeone.myjournal

import com.hopeone.myjournal.ui.journalLinks
import org.junit.Assert.assertEquals
import org.junit.Test

class JournalLinksTest {
    @Test
    fun detectsMultipleLinksAndExcludesSurroundingPunctuation() {
        val body = "첫째 (http://example.com/a_(b)), 둘째 WWW.example.org. 셋째 HTTPS://example.net?q=1&n=2！"
        val links = journalLinks(body)
        assertEquals(
            listOf("http://example.com/a_(b)", "WWW.example.org", "HTTPS://example.net?q=1&n=2"),
            links.map { body.substring(it.start, it.end) },
        )
        assertEquals(
            listOf("http://example.com/a_(b)", "https://WWW.example.org", "https://example.net?q=1&n=2"),
            links.map { it.url },
        )
    }

    @Test
    fun handlesAdjacentLinksAndAvoidsAnEmailOrEmbeddedLink() {
        val body = "a@www.example.org https://example.com?next=https://other.org,www.example.net."
        assertEquals(
            listOf("https://example.com?next=https://other.org", "https://www.example.net"),
            journalLinks(body).map { it.url },
        )
    }
}
