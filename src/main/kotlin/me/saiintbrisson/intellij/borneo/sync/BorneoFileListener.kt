package me.saiintbrisson.intellij.borneo.sync

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import me.saiintbrisson.intellij.borneo.BorneoConstants
import me.saiintbrisson.intellij.borneo.build.BorneoSyncService
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings

class BorneoFileListener(private val project: Project) : BulkFileListener {

    override fun after(events: MutableList<out VFileEvent>) {
        if (project.isDisposed) return

        val settings = project.getService(BorneoSettings::class.java)
        if (!settings.linkedProjectsSettings.any { it.autoReload }) return

        val hasBorneoChange = events.any { event ->
            val name = event.file?.name ?: event.path.substringAfterLast('/')
            name == BorneoConstants.MANIFEST_FILE
        }

        if (hasBorneoChange) {
            val projectPath = settings.linkedProjectsSettings.firstOrNull()?.externalProjectPath ?: return
            project.getService(BorneoSyncService::class.java).sync(projectPath)
        }
    }
}
