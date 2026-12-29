package com.itangcent.easyapi.channel.docs

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.itangcent.easyapi.core.settings.settings
import javax.swing.JComponent

class DocsPublishDialog(private val project: Project) : DialogWrapper(project) {
    private val urlField = JBTextField()
    private val tokenField = JBPasswordField()
    private val projectIdField = JBTextField()

    init {
        title = "Publish API Docs"
        val settings = project.settings<DocsSettings>()
        urlField.text = settings.docsServerUrl ?: DocsUrls.DEFAULT_SERVER
        tokenField.text = settings.docsToken.orEmpty()
        projectIdField.text = settings.docsProjectId ?: DocsUrls.slugify(project.name)
        init()
    }

    override fun createCenterPanel(): JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent("Docs server:", urlField)
        .addLabeledComponent("Token:", tokenField)
        .addLabeledComponent("Project id:", projectIdField)
        .panel

    override fun doValidate(): ValidationInfo? {
        if (DocsUrls.normalizeBase(urlField.text) == null) {
            return ValidationInfo("Enter an http(s) docs server URL", urlField)
        }
        val projectId = projectIdField.text.trim().ifBlank { DocsUrls.slugify(project.name) }
        if (!DocsUrls.isValidProjectId(projectId)) {
            return ValidationInfo("Project id may contain only letters, digits, dot, underscore and hyphen", projectIdField)
        }
        return null
    }

    fun config(): DocsConfig = DocsConfig(
        serverUrl = urlField.text.trim(),
        token = String(tokenField.password).ifBlank { null },
        projectId = projectIdField.text.trim().ifBlank { DocsUrls.slugify(project.name) },
    )
}
