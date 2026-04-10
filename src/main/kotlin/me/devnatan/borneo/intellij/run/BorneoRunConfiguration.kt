package me.devnatan.borneo.intellij.run

import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.RunConfigurationBase
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import org.jdom.Element

// TODO: Override `checkConfiguration()` to validate that workingDirectory exists and contains a
//  borneo.kdl, that command is one of the known subcommands, and raise
//  RuntimeConfigurationError so the Run button shows a proper red warning instead of failing at
//  execute time.
class BorneoRunConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    name: String
) : RunConfigurationBase<BorneoCommandLineState>(project, factory, name) {

    var command: String = (factory as? BorneoConfigurationFactory)?.defaultCommand ?: "build"
    var arguments: String = ""
    var workingDirectory: String = project.basePath ?: ""

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState {
        return BorneoCommandLineState(this, environment)
    }

    override fun getConfigurationEditor(): SettingsEditor<BorneoRunConfiguration> {
        return BorneoRunConfigurationEditor(project)
    }

    override fun readExternal(element: Element) {
        super.readExternal(element)
        command = element.getAttributeValue("borneo-command") ?: command
        arguments = element.getAttributeValue("borneo-arguments") ?: ""
        workingDirectory = element.getAttributeValue("borneo-working-dir") ?: project.basePath ?: ""
    }

    override fun writeExternal(element: Element) {
        super.writeExternal(element)
        element.setAttribute("borneo-command", command)
        element.setAttribute("borneo-arguments", arguments)
        element.setAttribute("borneo-working-dir", workingDirectory)
    }
}
