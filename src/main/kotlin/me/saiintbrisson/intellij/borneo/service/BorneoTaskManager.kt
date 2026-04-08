package me.saiintbrisson.intellij.borneo.service

import com.intellij.openapi.externalSystem.model.ExternalSystemException
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationEvent
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener
import com.intellij.openapi.externalSystem.task.ExternalSystemTaskManager
import me.saiintbrisson.intellij.borneo.settings.BorneoExecutionSettings
import java.io.File

class BorneoTaskManager : ExternalSystemTaskManager<BorneoExecutionSettings> {

    override fun executeTasks(
        id: ExternalSystemTaskId,
        taskNames: MutableList<String>,
        projectPath: String,
        settings: BorneoExecutionSettings?,
        jvmAgentSetup: String?,
        listener: ExternalSystemTaskNotificationListener
    ) {
        val executable = settings?.borneoExecutable ?: "borneo"
        val commands = mutableListOf(executable)
        commands.addAll(taskNames)

        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, "Running: ${commands.joinToString(" ")}"))

        val process = ProcessBuilder(commands)
            .directory(File(projectPath))
            .redirectErrorStream(true)
            .start()

        process.inputStream.bufferedReader().forEachLine { line ->
            listener.onTaskOutput(id, line + "\n", true)
        }

        val exitCode = process.waitFor()
        if (exitCode != 0) {
            throw ExternalSystemException("Borneo process exited with code $exitCode")
        }
    }

    override fun cancelTask(id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener): Boolean {
        return false
    }
}
