package com.itangcent.easyapi.channel.docs

import com.itangcent.easyapi.channel.spi.ChannelConfig

/**
 * Per-publish overrides collected from the export dialog or the Publish dialog.
 * Blank fields fall back to [DocsSettings].
 */
data class DocsConfig(
    val serverUrl: String? = null,
    val token: String? = null,
    val projectId: String? = null,
) : ChannelConfig()
