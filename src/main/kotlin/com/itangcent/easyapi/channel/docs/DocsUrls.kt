package com.itangcent.easyapi.channel.docs

import java.net.URI

/** URL and project-id rules shared by the docs channel and the portal contract. */
object DocsUrls {
    const val DEFAULT_SERVER = "http://127.0.0.1:3780"
    const val PUBLISH_PATH = "/api/v1/publish"
    private val PROJECT_ID = Regex("^[A-Za-z0-9._-]{1,80}$")

    fun normalizeBase(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/') ?: return null
        if (trimmed.isEmpty()) return null
        val base = if (trimmed.endsWith(PUBLISH_PATH)) trimmed.removeSuffix(PUBLISH_PATH) else trimmed
        val uri = runCatching { URI(base) }.getOrNull() ?: return null
        if (uri.scheme != "http" && uri.scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return base.trimEnd('/')
    }

    fun publishUrl(base: String): String = base.trimEnd('/') + PUBLISH_PATH

    fun docsUrl(base: String, projectId: String): String =
        base.trimEnd('/') + "/p/" + projectId

    fun isValidProjectId(id: String): Boolean = PROJECT_ID.matches(id)

    fun slugify(name: String): String {
        val slug = name.trim().lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-', '.', '_')
            .take(80)
        return slug.ifBlank { "project" }
    }
}
