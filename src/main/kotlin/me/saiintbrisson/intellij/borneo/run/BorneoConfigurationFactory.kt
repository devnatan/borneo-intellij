package me.saiintbrisson.intellij.borneo.run

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.openapi.project.Project
import javax.swing.Icon

class BorneoConfigurationFactory(
    type: BorneoRunConfigurationType,
    private val factoryName: String,
    val defaultCommand: String,
    private val factoryIcon: Icon
) : ConfigurationFactory(type) {

    override fun getId(): String = "Borneo$factoryName"

    override fun getName(): String = "Borneo $factoryName"

    override fun getIcon(): Icon = factoryIcon

    override fun createTemplateConfiguration(project: Project): RunConfiguration {
        return BorneoRunConfiguration(project, this, "Borneo $factoryName").apply {
            command = defaultCommand
        }
    }
}
