package com.itangcent.easyapi.channel.docs

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.itangcent.easyapi.channel.spi.Channel
import com.itangcent.easyapi.channel.spi.ChannelConfig
import com.itangcent.easyapi.channel.spi.ChannelOptionsPanel
import com.itangcent.easyapi.core.dashboard.ApiScanner
import com.itangcent.easyapi.core.export.ApiEndpoint
import com.itangcent.easyapi.core.export.ExportContext
import com.itangcent.easyapi.core.export.ExportResult
import com.itangcent.easyapi.core.ide.support.NotificationUtils
import com.itangcent.easyapi.core.internal.threading.swing
import com.itangcent.easyapi.core.logging.IdeaLog
import com.itangcent.easyapi.core.settings.Settings
import com.itangcent.easyapi.core.settings.settings
import com.itangcent.easyapi.core.settings.ui.SettingsPanel
import kotlin.reflect.KClass

/**
 * Publishes the **whole project** API catalog to an EasyApi docs site.
 *
 * The endpoints passed in by the export dialog are ignored. A partial export
 * would otherwise replace the published catalog with a subset. Every publish
 * re-scans the project and replaces the catalog for the configured project id.
 */
class DocsChannel : Channel, IdeaLog {

    override val id: String = "docs"
    override val displayName: String = "Docs"
    override val supportsGrpc: Boolean = true
    override val exposeAsAction: Boolean = true
    override val actionText: String = "Publish to Docs"
    override val settingsType: KClass<out Settings> = DocsSettings::class
    override val settingsTabOrder: Int = 30

    /**
     * Test seam. Production always scans the whole project. The extension point
     * requires a no-arg constructor, so tests replace these after construction.
     */
    internal var scanAll: suspend (Project, ProgressIndicator?) -> List<ApiEndpoint> =
        { project, indicator -> ApiScanner.getInstance(project).scanAll(indicator) }

    internal var client: DocsPublishClient = DocsPublishClient()

    override fun createOptionsPanel(project: Project): ChannelOptionsPanel = DocsOptionsPanel(project)

    override fun createSettingsPanel(project: Project): SettingsPanel<*> = DocsSettingsPanel(project)

    override suspend fun export(context: ExportContext): ExportResult {
        LOG.info("DocsChannel.export: selection=${context.endpointsToExport.size}")
        val project = context.project
        val settings = project.settings<DocsSettings>()
        val typed = context.channelConfig as? DocsConfig

        val serverUrl = typed?.serverUrl?.takeIf { it.isNotBlank() }
            ?: settings.docsServerUrl?.takeIf { it.isNotBlank() }
            ?: return ExportResult.Error("Docs server URL is empty. Set it in Settings → EasyApi → Docs.")
        if (DocsUrls.normalizeBase(serverUrl) == null) {
            return ExportResult.Error("Docs server URL is invalid: $serverUrl")
        }

        val projectId = typed?.projectId?.takeIf { it.isNotBlank() }
            ?: settings.docsProjectId?.takeIf { it.isNotBlank() }
            ?: DocsUrls.slugify(project.name)
        if (!DocsUrls.isValidProjectId(projectId)) {
            return ExportResult.Error("Docs project id is invalid: $projectId")
        }

        val token = typed?.token?.takeIf { it.isNotBlank() } ?: settings.docsToken

        val endpoints = try {
            scanAll(project, context.indicator)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            LOG.warn("DocsChannel.export: full project scan failed", e)
            return ExportResult.Error("Failed to scan project APIs: ${e.message}")
        }
        if (context.endpointsToExport.isNotEmpty() && context.endpointsToExport.size != endpoints.size) {
            LOG.info(
                "DocsChannel.export: publishing the full project catalog " +
                    "(${endpoints.size}) instead of the ${context.endpointsToExport.size} selected endpoints"
            )
        }
        if (endpoints.isEmpty()) {
            return ExportResult.Error("No API endpoints found in the project")
        }

        val catalog = DocsCatalogFormatter.format(
            endpoints = endpoints,
            projectId = projectId,
            projectName = project.name,
        )
        return when (val outcome = client.publish(project, serverUrl, token, catalog)) {
            is DocsPublishOutcome.Ok -> ExportResult.Success(
                count = endpoints.size,
                target = outcome.url,
                metadata = DocsExportMetadata(
                    docsUrl = outcome.url,
                    projectId = outcome.projectId.ifBlank { projectId },
                    endpointCount = endpoints.size,
                ),
            )
            is DocsPublishOutcome.Failed -> ExportResult.Error(outcome.message)
        }
    }

    override suspend fun handleResult(
        project: Project,
        result: ExportResult.Success,
        config: ChannelConfig,
    ): Boolean {
        val metadata = result.metadata as? DocsExportMetadata ?: return false
        swing {
            NotificationUtils.notifyInfoWithLinks(
                project,
                "API Docs",
                "Published ${metadata.endpointCount} APIs. <a href=\"${metadata.docsUrl}\">Open documentation</a>",
            )
        }
        return true
    }
}
