package me.saiintbrisson.intellij.borneo.build

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.util.Alarm
import me.saiintbrisson.intellij.borneo.BorneoConstants
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings

@Service(Service.Level.PROJECT)
class BorneoSyncService(private val project: Project) : Disposable {

    private val alarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)
    @Volatile private var pendingSyncPath: String? = null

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
        ExternalSystemUtil.refreshProject(
            projectPath,
            ImportSpecBuilder(project, BorneoConstants.SYSTEM_ID)
                .forceWhenUptodate(true)
                .activateBuildToolWindowOnStart()
        )
    }

    override fun dispose() {}
}
