package com.itangcent.easyapi.channel.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsUrlsTest {

    @Test
    fun `normalizes a base url and a publish url`() {
        assertEquals("http://127.0.0.1:3780", DocsUrls.normalizeBase("http://127.0.0.1:3780/"))
        assertEquals(
            "http://127.0.0.1:3780",
            DocsUrls.normalizeBase("http://127.0.0.1:3780/api/v1/publish"),
        )
        assertEquals(
            "http://127.0.0.1:3780/api/v1/publish",
            DocsUrls.publishUrl("http://127.0.0.1:3780"),
        )
        assertEquals("http://127.0.0.1:3780/p/demo", DocsUrls.docsUrl("http://127.0.0.1:3780", "demo"))
    }

    @Test
    fun `rejects urls that are not http`() {
        assertNull(DocsUrls.normalizeBase(""))
        assertNull(DocsUrls.normalizeBase("ftp://example.com"))
        assertNull(DocsUrls.normalizeBase("not a url"))
    }

    @Test
    fun `slugifies a project name into a portal id`() {
        assertEquals("easy-api-next", DocsUrls.slugify("Easy API Next"))
        assertEquals("project", DocsUrls.slugify("!!!"))
        assertTrue(DocsUrls.isValidProjectId("easy-api-next"))
        assertFalse(DocsUrls.isValidProjectId("../etc"))
        assertFalse(DocsUrls.isValidProjectId("has space"))
    }
}
