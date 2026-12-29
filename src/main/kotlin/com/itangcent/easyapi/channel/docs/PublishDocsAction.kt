package com.itangcent.easyapi.channel.docs

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.itangcent.easyapi.core.export.ExportOrchestrator
import com.itangcent.easyapi.core.export.ExportResult
import com.itangcent.easyapi.core.ide.DumbModeHelper
import com.itangcent.easyapi.core.ide.support.NotificationUtils
import com.itangcent.easyapi.core.internal.threading.backgroundAsync
import com.itangcent.easyapi.core.internal.threading.swing
import com.itangcent.easyapi.core.logging.IdeaLog
import com.itangcent.easyapi.core.logging.console
import com.itangcent.easyapi.core.settings.SettingBinder
import kotlinx.coroutines.CancellationException

/**
 * Asks for a docs-site URL and publishes the whole project's API catalog.
 *
 * Lives in `channel/docs` so `core` never imports this package. The API Explorer
 * toolbar invokes this action by id.
 */
class PublishDocsAction : AnAction(), IdeaLog {

    init {
        templatePresentation.icon = AllIcons.Actions.Upload
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val console = project.console
        console.info("PublishDocsAction.actionPerformed: project=${project.name}")

        backgroundAsync {
            if (!DumbModeHelper.waitForSmartModeOrNotify(project)) return@backgroundAsync

            val config = swing {
                val dialog = DocsPublishDialog(project)
                if (dialog.showAndGet()) dialog.config() else null
            }
            if (config == null) {
                console.info("PublishDocsAction cancelled")
                return@backgroundAsync
            }

            SettingBinder.getInstance(project).read(DocsSettings::class).also { settings ->
                settings.docsServerUrl = config.serverUrl
                settings.docsToken = config.token
                settings.docsProjectId = config.projectId
                SettingBinder.getInstance(project).save(settings)
            }

            try {
                val result = ExportOrchestrator.getInstance(project).exportViaChannel(
                    channelId = "docs",
                    endpoints = emptyList(),
                    channelConfig = config,
                )
                when (result) {
                    is ExportResult.Success -> console.info(
                        "PublishDocsAction published ${result.count} APIs to ${result.target}"
                    )
                    is ExportResult.Error -> {
                        console.error("PublishDocsAction failed: ${result.message}")
                        NotificationUtils.notifyError(project, "Publish API Docs", result.message)
                    }
                    ExportResult.Cancelled -> console.info("PublishDocsAction cancelled during export")
                }
            } catch (e: CancellationException) {
                console.info("PublishDocsAction cancelled")
                throw e
            } catch (e: Exception) {
                console.error("PublishDocsAction failed", e)
                NotificationUtils.notifyError(
                    project,
                    "Publish API Docs",
                    "Failed to publish APIs: ${e.message}",
                )
            }
        }
    }

    companion object {
        const val ACTION_ID = "com.itangcent.idea.easy_api.actions.PublishDocsAction"
    }
}
