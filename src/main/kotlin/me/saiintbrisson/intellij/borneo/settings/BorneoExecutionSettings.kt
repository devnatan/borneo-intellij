package me.saiintbrisson.intellij.borneo.settings

import com.intellij.openapi.externalSystem.model.settings.ExternalSystemExecutionSettings

class BorneoExecutionSettings(
    val borneoExecutable: String = "borneo"
) : ExternalSystemExecutionSettings()
