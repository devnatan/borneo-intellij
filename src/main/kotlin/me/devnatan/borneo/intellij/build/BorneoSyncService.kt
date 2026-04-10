package me.devnatan.borneo.intellij.build

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.model.DataNode
import com.intellij.openapi.externalSystem.model.project.ProjectData
import com.intellij.openapi.externalSystem.service.project.ExternalProjectRefreshCallback
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.util.Alarm
import me.devnatan.borneo.intellij.BorneoConstants
import me.devnatan.borneo.intellij.BorneoSettings

@Service(Service.Level.PROJECT)
class BorneoSyncService(private val project: Project) : Disposable {

    private val alarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)
    @Volatile private var pendingSyncPath: String? = null

    // TODO: Promote the 1000 ms debounce below to a named constant (e.g. AUTO_SYNC_DEBOUNCE_MS)
    //  so its intent is explicit and it can be tuned from a single place.

    init {
        project.messageBus.connect(this).subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
            override fun after(events: MutableList<out VFileEvent>) {
                if (project.isDisposed) return

                val settings = project.getService(BorneoSettings::class.java)
                if (!settings.linkedProjectsSettings.any { it.autoReload }) return

                val hasBorneoChange = events.any { event ->
                    event is VFileContentChangeEvent && event.file.name == BorneoConstants.MANIFEST_FILE
                }
                if (!hasBorneoChange) return

                val projectPath = settings.linkedProjectsSettings.firstOrNull()?.externalProjectPath ?: return

                // Debounce: wait 1s after last change before syncing
                pendingSyncPath = projectPath
                alarm.cancelAllRequests()
                alarm.addRequest({ triggerPendingSync() }, 1000)
            }
        })
    }

    private fun triggerPendingSync() {
        val path = pendingSyncPath ?: return
        pendingSyncPath = null
        sync(path)
    }

    fun sync(projectPath: String) {
        // Refresh VFS first so IntelliJ sees newly downloaded JARs from borneo sync
        refreshBuildDir(projectPath)

        ExternalSystemUtil.refreshProject(
            projectPath,
            ImportSpecBuilder(project, BorneoConstants.SYSTEM_ID)
                .forceWhenUptodate(true)
                .activateBuildToolWindowOnStart()
                .callback(object : ExternalProjectRefreshCallback {
                    override fun onSuccess(externalProject: DataNode<ProjectData>?) {
                        refreshBuildDir(projectPath)
                    }
                })
        )
    }

    private fun refreshBuildDir(projectPath: String) {
        ApplicationManager.getApplication().invokeAndWait {
            val lfs = LocalFileSystem.getInstance()
            val buildDir = lfs.findFileByPath("$projectPath/${BorneoConstants.BUILD_DIR}")
            if (buildDir != null) {
                buildDir.refresh(false, true)
            } else {
                lfs.refreshAndFindFileByPath("$projectPath/${BorneoConstants.BUILD_DIR}")
            }
            // Refresh lock file so the editor shows updated content
            lfs.findFileByPath("$projectPath/${BorneoConstants.LOCK_FILE}")?.refresh(false, false)
        }
    }

    override fun dispose() {}
}
