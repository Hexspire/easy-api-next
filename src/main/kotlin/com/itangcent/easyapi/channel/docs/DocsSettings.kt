package com.itangcent.easyapi.channel.docs

import com.itangcent.easyapi.core.settings.Scope
import com.itangcent.easyapi.core.settings.Settings
import com.itangcent.easyapi.core.settings.StorageScope

/**
 * Persistent defaults for publishing the project API catalog to a docs site.
 *
 * URL and token are machine-wide. The project id is per repository so two
 * IDEA projects do not overwrite each other's documentation.
 */
data class DocsSettings(
    @StorageScope(Scope.APPLICATION) var docsServerUrl: String? = DocsUrls.DEFAULT_SERVER,
    @StorageScope(Scope.APPLICATION) var docsToken: String? = null,
    @StorageScope(Scope.PROJECT) var docsProjectId: String? = null,
) : Settings
