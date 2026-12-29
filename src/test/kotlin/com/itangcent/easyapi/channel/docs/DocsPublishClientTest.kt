package com.itangcent.easyapi.channel.docs

import com.intellij.openapi.project.Project
import com.itangcent.easyapi.core.http.HttpRequest
import com.itangcent.easyapi.core.http.HttpResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock

class DocsPublishClientTest {

    private val project: Project = mock()

    @Test
    fun `returns the documentation url on success`() = runBlocking {
        var captured: HttpRequest? = null
        val client = DocsPublishClient { _, request ->
            captured = request
            HttpResponse(
                code = 200,
                body = """{"ok":true,"projectId":"demo","endpointCount":2,"url":"http://127.0.0.1:3780/p/demo"}""",
            )
        }

        val outcome = client.publish(project, "http://127.0.0.1:3780/", "secret", """{"schemaVersion":1}""")
        val ok = outcome as DocsPublishOutcome.Ok
        assertEquals("http://127.0.0.1:3780/p/demo", ok.url)
        assertEquals("demo", ok.projectId)
        assertEquals("POST", captured?.method)
        assertEquals("http://127.0.0.1:3780/api/v1/publish", captured?.url)
        assertTrue(captured!!.headers.any { it.first == "Authorization" && it.second == "Bearer secret" })
    }

    @Test
    fun `fails on unauthorized and invalid url`() = runBlocking {
        val client = DocsPublishClient { _, _ -> HttpResponse(code = 401, body = "unauthorized") }
        val unauthorized = client.publish(project, "http://127.0.0.1:3780", null, "{}")
        assertTrue(unauthorized is DocsPublishOutcome.Failed)
        assertTrue((unauthorized as DocsPublishOutcome.Failed).message.contains("401"))

        val invalid = DocsPublishClient().publish(project, "ftp://example.com", null, "{}")
        assertTrue(invalid is DocsPublishOutcome.Failed)
    }

    @Test
    fun `fails when the site cannot be reached`() = runBlocking {
        val client = DocsPublishClient { _, _ -> throw IllegalStateException("connection refused") }
        val outcome = client.publish(project, "http://127.0.0.1:3780", null, "{}")
        val failed = outcome as DocsPublishOutcome.Failed
        assertTrue(failed.message.contains("connection refused"))
    }
}
