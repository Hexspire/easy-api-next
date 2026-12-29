package com.itangcent.easyapi.channel.docs

import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.itangcent.easyapi.core.settings.SettingBinder
import com.itangcent.easyapi.core.settings.Settings
import com.itangcent.easyapi.core.settings.settings
import com.itangcent.easyapi.core.settings.ui.SettingsPanel
import javax.swing.JComponent
import javax.swing.JPanel

class DocsSettingsPanel(private val project: Project) : SettingsPanel<Settings> {
    private val urlField = JBTextField()
    private val tokenField = JBPasswordField()
    private val projectIdField = JBTextField()

    override val component: JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent("Docs server:", urlField)
        .addLabeledComponent("Token:", tokenField)
        .addLabeledComponent("Project id:", projectIdField)
        .addComponentFillVertically(JPanel(), 0)
        .panel

    override fun resetFrom(settings: Settings?) {
        val current = project.settings<DocsSettings>()
        urlField.text = current.docsServerUrl ?: DocsUrls.DEFAULT_SERVER
        tokenField.text = current.docsToken.orEmpty()
        projectIdField.text = current.docsProjectId.orEmpty()
    }

    override fun applyTo(settings: Settings) {
        SettingBinder.getInstance(project).updateDocs {
            docsServerUrl = urlField.text.trim().ifBlank { DocsUrls.DEFAULT_SERVER }
            docsToken = String(tokenField.password).ifBlank { null }
            docsProjectId = projectIdField.text.trim().ifBlank { null }
        }
    }

    override fun isModified(settings: Settings?): Boolean {
        val current = project.settings<DocsSettings>()
        if (urlField.text.trim() != (current.docsServerUrl ?: DocsUrls.DEFAULT_SERVER)) return true
        if (String(tokenField.password) != current.docsToken.orEmpty()) return true
        if (projectIdField.text.trim() != current.docsProjectId.orEmpty()) return true
        return false
    }
}

private fun SettingBinder.updateDocs(updater: DocsSettings.() -> Unit) {
    read(DocsSettings::class).also(updater).let { save(it) }
}
