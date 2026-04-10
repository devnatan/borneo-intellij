package me.devnatan.borneo.intellij.sync

import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.externalSystem.autolink.ExternalSystemProjectLinkListener
import com.intellij.openapi.externalSystem.autolink.ExternalSystemUnlinkedProjectAware
import com.intellij.openapi.externalSystem.model.ProjectSystemId
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import me.devnatan.borneo.intellij.BorneoConstants
import me.devnatan.borneo.intellij.build.BorneoSyncService
import me.devnatan.borneo.intellij.settings.BorneoProjectSettings
import me.devnatan.borneo.intellij.settings.BorneoSettingsListener
import me.devnatan.borneo.intellij.BorneoSettings
import java.nio.file.Path

class BorneoUnlinkedProjectAware : ExternalSystemUnlinkedProjectAware {

    private val log = Logger.getInstance(BorneoUnlinkedProjectAware::class.java)

    override val systemId: ProjectSystemId = BorneoConstants.SYSTEM_ID

    override fun isBuildFile(project: Project, buildFile: VirtualFile): Boolean {
        return buildFile.name == BorneoConstants.MANIFEST_FILE
    }

    override fun isLinkedProject(project: Project, externalProjectPath: String): Boolean {
        val settings = project.getService(BorneoSettings::class.java)
        val linked = settings.linkedProjectsSettings
        val normalized = normalizePath(externalProjectPath)
        val result = linked.any { normalizePath(it.externalProjectPath) == normalized }
        // TODO: isLinkedProject is called frequently (every auto-import check). Demote this to
        //  log.debug to avoid flooding idea.log in normal use.
        log.info("isLinkedProject($externalProjectPath) -> $result (linked: ${linked.map { it.externalProjectPath }})")
        return result
    }

    override fun subscribe(project: Project, listener: ExternalSystemProjectLinkListener, parentDisposable: Disposable) {
        val settings = project.getService(BorneoSettings::class.java)
        settings.subscribe(object : BorneoSettingsListener {
            override fun onProjectsLinked(linkedSettings: MutableCollection<BorneoProjectSettings>) {
                linkedSettings.forEach { listener.onProjectLinked(it.externalProjectPath) }
            }
            override fun onProjectsUnlinked(linkedProjectPaths: MutableSet<String>) {
                linkedProjectPaths.forEach { listener.onProjectUnlinked(it) }
            }
        }, parentDisposable)
    }

    override fun linkAndLoadProject(project: Project, externalProjectPath: String) {
        val settings = project.getService(BorneoSettings::class.java)
        val projectSettings = BorneoProjectSettings()
        projectSettings.externalProjectPath = externalProjectPath
        settings.linkProject(projectSettings)
        log.info("Linked Borneo project at: $externalProjectPath")

        // Run sync with BuildView, then refresh the project model
        project.getService(BorneoSyncService::class.java)
            .sync(externalProjectPath)
    }

    override suspend fun unlinkProject(project: Project, externalProjectPath: String) {
        val settings = project.getService(BorneoSettings::class.java)
        val normalized = normalizePath(externalProjectPath)
        val toRemove = settings.linkedProjectsSettings
            .filter { normalizePath(it.externalProjectPath) == normalized }
        toRemove.forEach { settings.unlinkExternalProject(it.externalProjectPath) }
        log.info("Unlinked Borneo project at: $externalProjectPath")
    }

    private fun normalizePath(path: String): String {
        return try {
            Path.of(path).toAbsolutePath().normalize().toString()
        } catch (_: Exception) {
            path.replace("\\", "/").trimEnd('/')
        }
    }
}
