package me.saiintbrisson.intellij.borneo.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.Project
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel

class BorneoConfigurable(private val project: Project) : BoundConfigurable("Borneo") {

    private var executable: String = ""
    private var autoReload: Boolean = false

    override fun createPanel() = panel {
        row("Borneo executable:") {
            textFieldWithBrowseButton(
                FileChooserDescriptorFactory.createSingleFileDescriptor().withTitle("Select Borneo Executable"),
                project
            ).align(AlignX.FILL)
                .bindText(::executable)
                .comment("Path to the borneo executable. Leave as 'borneo' to use PATH.")
        }
        row {
            checkBox("Auto-reload project on borneo.kdl changes")
                .applyToComponent {
                    isSelected = autoReload
                    addActionListener { autoReload = isSelected }
                }
                .comment("When enabled, the project will automatically re-sync when borneo.kdl or borneo.lock changes.")
        }
    }

    override fun isModified(): Boolean {
        val ps = projectSettings() ?: return executable != "borneo" || autoReload
        return executable != ps.borneoExecutable || autoReload != ps.autoReload
    }

    override fun reset() {
        val ps = projectSettings()
        executable = ps?.borneoExecutable ?: "borneo"
        autoReload = ps?.autoReload ?: false
        super.reset()
    }

    override fun apply() {
        super.apply()
        val settings = project.getService(BorneoSettings::class.java)
        settings.linkedProjectsSettings.forEach {
            it.borneoExecutable = executable
            it.autoReload = autoReload
        }
    }

    private fun projectSettings(): BorneoProjectSettings? {
        val settings = project.getService(BorneoSettings::class.java)
        return settings.linkedProjectsSettings.firstOrNull()
    }
}
