package me.saiintbrisson.intellij.borneo.settings

import com.intellij.openapi.externalSystem.settings.ExternalProjectSettings

class BorneoProjectSettings : ExternalProjectSettings() {
    var borneoExecutable: String = "borneo"
    var autoReload: Boolean = false

    override fun clone(): BorneoProjectSettings {
        val result = BorneoProjectSettings()
        copyTo(result)
        result.borneoExecutable = borneoExecutable
        result.autoReload = autoReload
        return result
    }
}
