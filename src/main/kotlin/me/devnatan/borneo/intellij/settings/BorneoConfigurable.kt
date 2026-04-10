package me.devnatan.borneo.intellij.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.Project
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import me.devnatan.borneo.intellij.BorneoSettings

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
                .bindSelected(::autoReload)
                .comment("When enabled, the project will automatically re-sync when borneo.kdl changes.")
        }
    }

    override fun reset() {
        val ps = projectSettings()
        executable = ps?.borneoExecutable ?: "borneo"
        autoReload = ps?.autoReload ?: false
        super.reset()
    }

    // FIXME: apply() overwrites the executable/autoReload of *every* linked project with the
    //  same value. When the user opens Settings with N linked Borneo projects, editing just one
    //  field silently resets all others. Either show a per-project UI (combo box to pick which
    //  linked project to edit) or store these as global settings instead of per-project.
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
