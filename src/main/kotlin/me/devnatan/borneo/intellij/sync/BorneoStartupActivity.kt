package me.devnatan.borneo.intellij.sync

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import me.devnatan.borneo.intellij.build.BorneoSyncService
import me.devnatan.borneo.intellij.BorneoSettings

// TODO: This only syncs the first linked project. Loop over `linkedProjectsSettings` so all
//  linked Borneo projects get re-imported on IDE startup.
// TODO: Consider gating the startup sync behind a "reload on open" preference — an unconditional
//  sync on every open can be slow/expensive for large projects and can race with the user's
//  first actions in the editor.
class BorneoStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val settings = project.getService(BorneoSettings::class.java)
        val linked = settings.linkedProjectsSettings.firstOrNull() ?: return
        val projectPath = linked.externalProjectPath

        project.getService(BorneoSyncService::class.java).sync(projectPath)
    }
}
