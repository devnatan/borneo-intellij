package me.devnatan.borneo.intellij.settings

import com.intellij.openapi.externalSystem.model.settings.ExternalSystemExecutionSettings

class BorneoExecutionSettings(
    val borneoExecutable: String = "borneo"
) : ExternalSystemExecutionSettings()
