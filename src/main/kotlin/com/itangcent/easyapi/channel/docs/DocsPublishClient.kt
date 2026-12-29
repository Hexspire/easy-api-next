package com.itangcent.easyapi.channel.docs

import com.google.gson.JsonParser
import com.intellij.openapi.project.Project
import com.itangcent.easyapi.core.http.HttpClientProvider
import com.itangcent.easyapi.core.http.HttpRequest
import com.itangcent.easyapi.core.http.HttpResponse
import com.itangcent.easyapi.core.http.kv
import com.itangcent.easyapi.core.logging.IdeaLog

sealed class DocsPublishOutcome {
    data class Ok(val url: String, val projectId: String, val endpointCount: Int) : DocsPublishOutcome()
    data class Failed(val message: String, val cause: Throwable? = null) : DocsPublishOutcome()
}

/**
 * Posts a catalog JSON document to `{server}/api/v1/publish`.
 *
 * The HTTP call goes through [HttpClientProvider], so the user's timeout, SSL
 * and `http.call.*` scripts apply the same way they do for other channel uploads.
 */
class DocsPublishClient(
    private val execute: suspend (Project, HttpRequest) -> HttpResponse = { project, request ->
        HttpClientProvider.getInstance(project).getClient().execute(request)
    },
) : IdeaLog {

    suspend fun publish(
        project: Project,
        serverUrl: String,
        token: String?,
        catalogJson: String,
    ): DocsPublishOutcome {
        val base = DocsUrls.normalizeBase(serverUrl)
            ?: return DocsPublishOutcome.Failed("Docs server URL is invalid: $serverUrl")
        val publishUrl = DocsUrls.publishUrl(base)
        val headers = buildList {
            add(kv("Content-Type", "application/json"))
            if (!token.isNullOrBlank()) add(kv("Authorization", "Bearer $token"))
        }
        val response = try {
            execute(
                project,
                HttpRequest(url = publishUrl, method = "POST", headers = headers, body = catalogJson),
            )
        } catch (e: Exception) {
            LOG.warn("Docs publish request failed: $publishUrl", e)
            return DocsPublishOutcome.Failed("Could not reach docs site at $publishUrl: ${e.message}", e)
        }

        if (response.code !in 200..299) {
            val snippet = response.body?.take(300).orEmpty()
            LOG.warn("Docs publish rejected by $publishUrl: HTTP ${response.code} $snippet")
            return DocsPublishOutcome.Failed("Docs site returned HTTP ${response.code}${if (snippet.isBlank()) "" else ": $snippet"}")
        }

        val body = response.body.orEmpty()
        val parsed = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
        val url = parsed?.get("url")?.takeIf { it.isJsonPrimitive }?.asString
            ?: DocsUrls.docsUrl(base, parsed?.get("projectId")?.asString ?: "")
        val projectId = parsed?.get("projectId")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val count = parsed?.get("endpointCount")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        if (url.isBlank() || url.endsWith("/p/")) {
            return DocsPublishOutcome.Failed("Docs site accepted the catalog but did not return a documentation URL")
        }
        return DocsPublishOutcome.Ok(url = url, projectId = projectId, endpointCount = count)
    }
}
