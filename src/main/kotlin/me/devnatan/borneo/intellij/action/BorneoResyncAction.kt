package me.devnatan.borneo.intellij.action

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import me.devnatan.borneo.intellij.BorneoConstants
import me.devnatan.borneo.intellij.build.BorneoSyncService

class BorneoResyncAction : AnAction(
    "Borneo: Reload Project",
    "Force reload of the Borneo project (re-sync dependencies and configuration)",
    AllIcons.Actions.Refresh
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val basePath = project.basePath ?: return
        project.getService(BorneoSyncService::class.java).sync(basePath)
    }

    override fun update(e: AnActionEvent) {
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
        val isBorneoFile = file != null &&
            (file.name == BorneoConstants.MANIFEST_FILE || file.name == BorneoConstants.LOCK_FILE)
        e.presentation.isVisible = isBorneoFile
        e.presentation.isEnabled = isBorneoFile && e.project != null
    }
}
