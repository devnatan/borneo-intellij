package me.saiintbrisson.intellij.borneo.sync

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import me.saiintbrisson.intellij.borneo.build.BorneoSyncService
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings

class BorneoStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val settings = project.getService(BorneoSettings::class.java)
        val linked = settings.linkedProjectsSettings.firstOrNull() ?: return
        val projectPath = linked.externalProjectPath

        // Trigger sync when opening a linked Borneo project
        project.getService(BorneoSyncService::class.java).sync(projectPath)
    }
}
