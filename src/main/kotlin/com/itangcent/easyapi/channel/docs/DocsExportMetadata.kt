package com.itangcent.easyapi.channel.docs

import com.itangcent.easyapi.core.export.ExportMetadata

data class DocsExportMetadata(
    val docsUrl: String,
    val projectId: String,
    val endpointCount: Int,
) : ExportMetadata {
    override fun formatDisplay(): String = docsUrl
}
