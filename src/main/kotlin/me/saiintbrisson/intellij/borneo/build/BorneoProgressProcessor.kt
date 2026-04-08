package me.saiintbrisson.intellij.borneo.build

import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationEvent
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener
import java.io.BufferedReader

class BorneoProgressProcessor(
    private val id: ExternalSystemTaskId,
    private val listener: ExternalSystemTaskNotificationListener,
) {
    private val activeTasks = mutableMapOf<String, String>()
    private val activePhases = mutableMapOf<String, PhaseProgress>()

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

        val phaseName = phaseOf(key)
        val phase = activePhases.getOrPut(phaseName) { PhaseProgress(phaseName) }
        phase.started++

        setStatus("${phase.phase} (${phase.completed}/${phase.started}): $msg")
        listener.onTaskOutput(id, "  ▸ $msg\n", true)
    }

    private fun handleUpdate(event: BorneoEvent) {
        val key = event.key ?: return
        val msg = event.msg ?: return
        activeTasks[key] = msg
        setStatus(msg)
    }

    private fun handleEnd(event: BorneoEvent) {
        val key = event.key ?: return
        val msg = event.msg
        activeTasks.remove(key)

        val phaseName = phaseOf(key)
        val phase = activePhases[phaseName]
        if (phase != null) {
            phase.completed++
            setStatus("${phase.phase} (${phase.completed}/${phase.started})")
        }

        if (msg != null) {
            listener.onTaskOutput(id, "  ✓ $msg\n", true)
        }
    }

    private fun handleLog(event: BorneoEvent) {
        val msg = event.msg ?: return
        setStatus(msg)
        listener.onTaskOutput(id, "$msg\n", true)
    }

    private fun handleFatal(event: BorneoEvent) {
        val msg = event.msg ?: return
        listener.onTaskOutput(id, "FATAL: $msg\n", false)
    }

    private fun setStatus(text: String) {
        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, text))
    }

    private fun phaseOf(key: String): String {
        return when {
            key.startsWith("resolve:") -> "Resolving"
            key.startsWith("dl:") -> "Downloading"
            key == "javac" -> "Compiling Java"
            key == "kotlinc" -> "Compiling Kotlin"
            key == "compile-tests" -> "Compiling tests"
            key == "package" -> "Packaging"
            key == "shadow" -> "Bundling"
            else -> "Processing"
        }
    }

    private data class PhaseProgress(val phase: String, var started: Int = 0, var completed: Int = 0)
}
