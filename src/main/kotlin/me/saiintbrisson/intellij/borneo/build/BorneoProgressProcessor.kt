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
    private val phaseCounters = mutableMapOf<String, PhaseProgress>()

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

        val phase = phaseOf(key)
        val counter = phaseCounters.getOrPut(phase) { PhaseProgress(phase) }
        counter.started++

        val progress = counter.progressText()
        listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, "$progress $msg"))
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

        val phase = phaseOf(key)
        val counter = phaseCounters[phase]
        if (counter != null) {
            counter.completed++
            val progress = counter.progressText()
            val display = msg ?: key
            listener.onStatusChange(ExternalSystemTaskNotificationEvent(id, "$progress $display"))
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

    private fun phaseOf(key: String): String {
        return when {
            key.startsWith("resolve:") -> "Resolving"
            key.startsWith("dl:") -> "Downloading"
            key == "javac" || key == "kotlinc" -> "Compiling"
            key == "compile-tests" -> "Compiling tests"
            key == "package" -> "Packaging"
            key == "shadow" -> "Bundling"
            else -> "Processing"
        }
    }

    private data class PhaseProgress(val phase: String, var started: Int = 0, var completed: Int = 0) {
        fun progressText(): String = "[$phase $completed/$started]"
    }
}
