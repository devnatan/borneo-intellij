package me.devnatan.borneo.intellij.settings

import com.intellij.openapi.externalSystem.settings.ExternalProjectSettings

// FIXME: BorneoSettingsState stores these in a LinkedHashSet, but this class inherits the
//  default identity-based equals/hashCode. Two instances describing the same project path are
//  treated as distinct, which can cause duplicate entries after clone/persist cycles. Override
//  equals/hashCode based on `externalProjectPath` (the identity used everywhere else).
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
