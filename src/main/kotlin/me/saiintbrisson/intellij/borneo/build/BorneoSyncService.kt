package me.saiintbrisson.intellij.borneo.build

import com.intellij.openapi.components.Service
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.project.Project
import me.saiintbrisson.intellij.borneo.BorneoConstants

@Service(Service.Level.PROJECT)
class BorneoSyncService(private val project: Project) {

    fun sync(projectPath: String) {
        ExternalSystemUtil.refreshProject(
            projectPath,
            ImportSpecBuilder(project, BorneoConstants.SYSTEM_ID)
                .forceWhenUptodate(true)
        )
    }
}
