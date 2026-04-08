package me.saiintbrisson.intellij.borneo.run

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import javax.swing.DefaultComboBoxModel
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JTextField

class BorneoRunConfigurationEditor(private val project: Project) : SettingsEditor<BorneoRunConfiguration>() {

    private val commandCombo = JComboBox(DefaultComboBoxModel(COMMANDS))
    private val argumentsField = JTextField()
    private val workingDirField = JTextField()

    override fun createEditor(): JComponent = panel {
        row("Command:") {
            cell(commandCombo).align(AlignX.FILL)
        }
        row("Arguments:") {
            cell(argumentsField).align(AlignX.FILL)
                .comment("Additional command-line arguments")
        }
        row("Working directory:") {
            textFieldWithBrowseButton(
                FileChooserDescriptorFactory.createSingleFolderDescriptor().withTitle("Select Working Directory"),
                project
            ).align(AlignX.FILL)
                .applyToComponent {
                    text = workingDirField.text
                    workingDirField.addPropertyChangeListener("text") { text = workingDirField.text }
                    addActionListener { workingDirField.text = text }
                }
        }
    }

    override fun applyEditorTo(config: BorneoRunConfiguration) {
        config.command = commandCombo.selectedItem as? String ?: "build"
        config.arguments = argumentsField.text
        config.workingDirectory = workingDirField.text
    }

    override fun resetEditorFrom(config: BorneoRunConfiguration) {
        commandCombo.selectedItem = config.command
        argumentsField.text = config.arguments
        workingDirField.text = config.workingDirectory
    }

    companion object {
        private val COMMANDS = arrayOf("build", "run", "test", "clean")
    }
}
