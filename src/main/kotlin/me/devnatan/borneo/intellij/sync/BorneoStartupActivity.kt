package me.devnatan.borneo.intellij.sync

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import me.devnatan.borneo.intellij.build.BorneoSyncService
import me.devnatan.borneo.intellij.BorneoSettings

class BorneoStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val settings = project.getService(BorneoSettings::class.java)
        val linked = settings.linkedProjectsSettings.firstOrNull() ?: return
        val projectPath = linked.externalProjectPath

        // Trigger sync when opening a linked Borneo project
        project.getService(BorneoSyncService::class.java).sync(projectPath)
    }
}
