package com.itangcent.easyapi.channel.docs

import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.itangcent.easyapi.channel.spi.ChannelConfig
import com.itangcent.easyapi.channel.spi.ChannelOptionsPanel
import com.itangcent.easyapi.core.settings.settings
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel

class DocsOptionsPanel(private val project: Project) : ChannelOptionsPanel {
    private val urlField = JBTextField()
    private val tokenField = JBPasswordField()
    private val projectIdField = JBTextField()

    override val component: JComponent = FormBuilder.createFormBuilder()
        .addComponent(JLabel("Publishes every API in this project. A subset selection is ignored."))
        .addLabeledComponent("Docs server:", urlField)
        .addLabeledComponent("Token:", tokenField)
        .addLabeledComponent("Project id:", projectIdField)
        .addComponentFillVertically(JPanel(), 0)
        .panel

    override fun onShown() {
        val settings = project.settings<DocsSettings>()
        if (urlField.text.isBlank()) urlField.text = settings.docsServerUrl ?: DocsUrls.DEFAULT_SERVER
        if (tokenField.password.isEmpty() && !settings.docsToken.isNullOrBlank()) {
            tokenField.text = settings.docsToken
        }
        if (projectIdField.text.isBlank()) {
            projectIdField.text = settings.docsProjectId ?: DocsUrls.slugify(project.name)
        }
    }

    override fun buildConfig(): ChannelConfig = DocsConfig(
        serverUrl = urlField.text.trim().ifBlank { null },
        token = String(tokenField.password).ifBlank { null },
        projectId = projectIdField.text.trim().ifBlank { null },
    )
}
