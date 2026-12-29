package com.itangcent.easyapi.channel.docs

import com.itangcent.easyapi.core.export.ApiEndpoint
import com.itangcent.easyapi.core.export.ExportContext
import com.itangcent.easyapi.core.export.ExportResult
import com.itangcent.easyapi.core.export.HttpMethod
import com.itangcent.easyapi.core.export.httpMetadata
import com.itangcent.easyapi.core.http.HttpResponse
import com.itangcent.easyapi.testFramework.EasyApiLightCodeInsightFixtureTestCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class DocsChannelTest : EasyApiLightCodeInsightFixtureTestCase() {

    fun testExportPublishesTheFullProjectCatalogEvenWhenSelectionIsSmaller() = runTest {
        val selected = endpoint("/selected")
        val full = listOf(endpoint("/users"), endpoint("/orders"), endpoint("/health"))
        var publishedBody: String? = null

        val channel = DocsChannel()
        channel.scanAll = { _, _ -> full }
        channel.client = DocsPublishClient { _, request ->
            publishedBody = request.body
            HttpResponse(
                code = 200,
                body = """{"ok":true,"projectId":"demo","endpointCount":3,"url":"http://127.0.0.1:3780/p/demo"}""",
            )
        }

        val result = channel.export(
            ExportContext(
                project = project,
                endpoints = listOf(selected),
                channelConfig = DocsConfig(
                    serverUrl = "http://127.0.0.1:3780",
                    projectId = "demo",
                ),
            )
        )

        val success = result as ExportResult.Success
        assertEquals(3, success.count)
        assertEquals("http://127.0.0.1:3780/p/demo", success.target)
        assertTrue(publishedBody!!.contains("/users"))
        assertTrue(publishedBody!!.contains("/orders"))
        assertTrue(publishedBody!!.contains("/health"))
        assertTrue(!publishedBody!!.contains("/selected"))
    }

    fun testExportFailsWhenScanFindsNothing() = runTest {
        val channel = DocsChannel()
        channel.scanAll = { _, _ -> emptyList() }
        val result = channel.export(
            ExportContext(
                project = project,
                endpoints = emptyList(),
                channelConfig = DocsConfig(serverUrl = "http://127.0.0.1:3780", projectId = "demo"),
            )
        )
        assertTrue(result is ExportResult.Error)
        assertTrue((result as ExportResult.Error).message.contains("No API endpoints"))
    }

    fun testExportFailsWhenProjectIdIsInvalid() = runTest {
        val channel = DocsChannel()
        channel.scanAll = { _, _ -> listOf(endpoint("/users")) }
        val result = channel.export(
            ExportContext(
                project = project,
                endpoints = emptyList(),
                channelConfig = DocsConfig(serverUrl = "http://127.0.0.1:3780", projectId = "../etc"),
            )
        )
        assertTrue(result is ExportResult.Error)
    }

    private fun endpoint(path: String) = ApiEndpoint(
        name = path,
        metadata = httpMetadata(path = path, method = HttpMethod.GET),
    )
}
