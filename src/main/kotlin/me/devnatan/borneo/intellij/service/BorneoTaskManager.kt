package me.devnatan.borneo.intellij.service

import com.intellij.openapi.externalSystem.model.ExternalSystemException
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationEvent
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener
import com.intellij.openapi.externalSystem.task.ExternalSystemTaskManager
import me.devnatan.borneo.intellij.settings.BorneoExecutionSettings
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
        // TODO: Guard against empty taskNames — currently we'd spawn `borneo` with no args.
        // TODO: `jvmAgentSetup` is ignored, so Run-with-Coverage / attach-debug-agent before-run
        //  configurations will not work for Borneo tasks. Thread it into the process env or args.
        val executable = settings?.borneoExecutable ?: "borneo"
        val commands = mutableListOf(executable)
        commands.addAll(taskNames)

        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, "Running: ${commands.joinToString(" ")}"))

        // FIXME: No timeout and no registration for cancellation. A hung `borneo test` blocks
        //  the IDE's external-system thread and the Stop button below does nothing.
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

    // FIXME: Same as BorneoProjectResolver — cancelTask is a no-op. Track the running Process by
    //  task id and destroyForcibly() here.
    override fun cancelTask(id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener): Boolean {
        return false
    }
}
