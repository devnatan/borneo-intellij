package me.saiintbrisson.intellij.borneo.settings

import com.intellij.openapi.externalSystem.settings.ExternalSystemSettingsListener
import com.intellij.util.messages.Topic

interface BorneoSettingsListener : ExternalSystemSettingsListener<BorneoProjectSettings> {
    companion object {
        @JvmField
        val TOPIC = Topic.create("Borneo settings", BorneoSettingsListener::class.java)
    }
}
