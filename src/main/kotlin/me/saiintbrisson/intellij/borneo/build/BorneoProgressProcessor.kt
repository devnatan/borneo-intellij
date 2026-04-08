package me.saiintbrisson.intellij.borneo.build

import com.intellij.build.events.EventResult
import com.intellij.build.events.impl.FinishEventImpl
import com.intellij.build.events.impl.ProgressBuildEventImpl
import com.intellij.build.events.impl.StartEventImpl
import com.intellij.build.events.impl.SuccessResultImpl
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationEvent
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener
import com.intellij.openapi.externalSystem.model.task.event.ExternalSystemBuildEvent
import java.io.BufferedReader

class BorneoProgressProcessor(
    private val id: ExternalSystemTaskId,
    private val listener: ExternalSystemTaskNotificationListener,
) {
    private val activeTasks = mutableMapOf<String, String>()
    private val activePhases = mutableMapOf<String, PhaseProgress>()
    private var totalCompleted = 0L
    private var totalStarted = 0L

    fun processStream(reader: BufferedReader) {
        reader.forEachLine { line ->
            val event = BorneoEvent.parse(line.trim())
            if (event != null) {
                processEvent(event)
            } else if (line.isNotBlank()) {
                listener.onTaskOutput(id, line + "\n", true)
            }
        }
    }

    private fun processEvent(event: BorneoEvent) {
        when (event.event) {
            "begin" -> handleBegin(event)
            "update" -> handleUpdate(event)
            "end" -> handleEnd(event)
            "log" -> handleLog(event)
            "fatal" -> handleFatal(event)
            "stdout" -> event.data?.let { listener.onTaskOutput(id, it, true) }
            "stderr" -> event.data?.let { listener.onTaskOutput(id, it, false) }
        }
    }

    private fun handleBegin(event: BorneoEvent) {
        val key = event.key ?: return
        val msg = event.msg ?: key
        activeTasks[key] = msg
        totalStarted++

        val phaseName = phaseOf(key)
        val phase = activePhases.getOrPut(phaseName) {
            // Emit a start event for the new phase
            emitBuildEvent(StartEventImpl(phaseName, id, now(), phaseName))
            PhaseProgress(phaseName)
        }
        phase.started++

        // Emit progress for the phase
        emitBuildEvent(ProgressBuildEventImpl(
            key, phaseName, now(), msg, phase.completed, phase.started, "items"
        ))

        listener.onTaskOutput(id, "  ▸ $msg\n", true)
    }

    private fun handleUpdate(event: BorneoEvent) {
        val key = event.key ?: return
        val msg = event.msg ?: return
        activeTasks[key] = msg
        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, msg))
    }

    private fun handleEnd(event: BorneoEvent) {
        val key = event.key ?: return
        val msg = event.msg
        activeTasks.remove(key)
        totalCompleted++

        val phaseName = phaseOf(key)
        val phase = activePhases[phaseName]
        if (phase != null) {
            phase.completed++

            // Update progress for the phase
            emitBuildEvent(ProgressBuildEventImpl(
                key, phaseName, now(), msg ?: key, phase.completed, phase.started, "items"
            ))

            // If all tasks in phase are done, finish the phase
            if (phase.completed >= phase.started && activeTasks.keys.none { phaseOf(it) == phaseName }) {
                emitBuildEvent(FinishEventImpl(
                    phaseName, id, now(), phaseName, SuccessResultImpl()
                ))
                activePhases.remove(phaseName)
            }
        }

        if (msg != null) {
            listener.onTaskOutput(id, "  ✓ $msg\n", true)
        }
    }

    private fun handleLog(event: BorneoEvent) {
        val msg = event.msg ?: return
        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, msg))
        listener.onTaskOutput(id, "$msg\n", true)
    }

    private fun handleFatal(event: BorneoEvent) {
        val msg = event.msg ?: return
        listener.onTaskOutput(id, "FATAL: $msg\n", false)
    }

    private fun emitBuildEvent(buildEvent: com.intellij.build.events.BuildEvent) {
        listener.onStatusChange(ExternalSystemBuildEvent(id, buildEvent))
    }

    private fun now() = System.currentTimeMillis()

    private fun phaseOf(key: String): String {
        return when {
            key.startsWith("resolve:") -> "Resolving dependencies"
            key.startsWith("dl:") -> "Downloading artifacts"
            key == "javac" -> "Compiling Java"
            key == "kotlinc" -> "Compiling Kotlin"
            key == "compile-tests" -> "Compiling tests"
            key == "package" -> "Packaging"
            key == "shadow" -> "Bundling shadow JAR"
            else -> "Processing"
        }
    }

    private data class PhaseProgress(val phase: String, var started: Long = 0, var completed: Long = 0)
}
