package me.saiintbrisson.intellij.borneo.build

import com.intellij.build.BuildViewManager
import com.intellij.build.DefaultBuildDescriptor
import com.intellij.build.events.MessageEvent
import com.intellij.build.events.impl.*
import com.intellij.openapi.components.Service
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.project.Project
import me.saiintbrisson.intellij.borneo.BorneoConstants
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings
import java.io.File

@Service(Service.Level.PROJECT)
class BorneoSyncService(private val project: Project) {

    fun sync(projectPath: String, thenRefresh: Boolean = true) {
        val settings = project.getService(BorneoSettings::class.java)
        val executable = settings.linkedProjectsSettings.firstOrNull()?.borneoExecutable ?: "borneo"

        val buildId = "borneo-sync-${System.currentTimeMillis()}"
        val viewManager = project.getService(BuildViewManager::class.java)

        val descriptor = DefaultBuildDescriptor(
            buildId, "Borneo", projectPath, System.currentTimeMillis()
        )

        viewManager.onEvent(buildId, StartBuildEventImpl(descriptor, "Syncing..."))

        Thread {
            var success = false
            try {
                success = runSync(buildId, viewManager, projectPath, executable)
            } catch (e: Exception) {
                viewManager.onEvent(buildId, MessageEventImpl(
                    buildId, MessageEvent.Kind.ERROR, "Borneo", "Failed to run borneo: ${e.message}", null
                ))
            } finally {
                val result = if (success) SuccessResultImpl() else FailureResultImpl()
                viewManager.onEvent(buildId, FinishBuildEventImpl(
                    buildId, null, System.currentTimeMillis(),
                    if (success) "Sync completed" else "Sync failed", result
                ))

                if (thenRefresh) {
                    ExternalSystemUtil.refreshProject(
                        projectPath,
                        ImportSpecBuilder(project, BorneoConstants.SYSTEM_ID)
                            .forceWhenUptodate(true)
                    )
                }
            }
        }.start()
    }

    private fun runSync(
        buildId: String,
        viewManager: BuildViewManager,
        projectPath: String,
        executable: String,
    ): Boolean {
        val process = ProcessBuilder(executable, "--format", "json", "sync")
            .directory(File(projectPath))
            .redirectErrorStream(true)
            .start()

        val phases = mutableMapOf<String, PhaseState>()
        val reader = process.inputStream.bufferedReader()

        reader.forEachLine { line ->
            val event = BorneoEvent.parse(line.trim()) ?: return@forEachLine

            when (event.event) {
                "begin" -> {
                    val key = event.key ?: return@forEachLine
                    val msg = event.msg ?: key
                    val phaseName = phaseOf(key)
                    val phase = phases.getOrPut(phaseName) {
                        viewManager.onEvent(buildId, StartEventImpl(
                            phaseName, buildId, System.currentTimeMillis(), phaseName
                        ))
                        PhaseState()
                    }
                    phase.started++

                    // Create a child node for this individual task under the phase
                    viewManager.onEvent(buildId, StartEventImpl(
                        key, phaseName, System.currentTimeMillis(), msg
                    ))

                    viewManager.onEvent(buildId, ProgressBuildEventImpl(
                        phaseName, buildId, System.currentTimeMillis(),
                        "$phaseName (${phase.completed}/${phase.started})",
                        phase.completed, phase.started, "items"
                    ))
                }
                "end" -> {
                    val key = event.key ?: return@forEachLine
                    val msg = event.msg
                    val phaseName = phaseOf(key)
                    val phase = phases[phaseName] ?: return@forEachLine
                    phase.completed++

                    // Finish the individual task node
                    viewManager.onEvent(buildId, FinishEventImpl(
                        key, phaseName, System.currentTimeMillis(),
                        msg ?: key, SuccessResultImpl()
                    ))

                    viewManager.onEvent(buildId, ProgressBuildEventImpl(
                        phaseName, buildId, System.currentTimeMillis(),
                        "$phaseName (${phase.completed}/${phase.started})",
                        phase.completed, phase.started, "items"
                    ))

                    if (phase.completed >= phase.started) {
                        viewManager.onEvent(buildId, FinishEventImpl(
                            phaseName, buildId, System.currentTimeMillis(),
                            phaseName, SuccessResultImpl()
                        ))
                        phases.remove(phaseName)
                    }
                }
                "log" -> {
                    val msg = event.msg ?: return@forEachLine
                    viewManager.onEvent(buildId, OutputBuildEventImpl(
                        buildId, "$msg\n", true
                    ))
                }
                "fatal" -> {
                    val msg = event.msg ?: return@forEachLine
                    viewManager.onEvent(buildId, MessageEventImpl(
                        buildId, MessageEvent.Kind.ERROR, "Borneo", msg, null
                    ))
                }
                "stdout" -> {
                    event.data?.let {
                        viewManager.onEvent(buildId, OutputBuildEventImpl(buildId, it, true))
                    }
                }
                "stderr" -> {
                    event.data?.let {
                        viewManager.onEvent(buildId, OutputBuildEventImpl(buildId, it, false))
                    }
                }
            }
        }

        return process.waitFor() == 0
    }

    private fun phaseOf(key: String): String = when {
        key.startsWith("resolve:") -> "Resolving dependencies"
        key.startsWith("dl:") -> "Downloading artifacts"
        key == "javac" -> "Compiling Java"
        key == "kotlinc" -> "Compiling Kotlin"
        key == "compile-tests" -> "Compiling tests"
        key == "package" -> "Packaging"
        key == "shadow" -> "Bundling shadow JAR"
        key == "kotlin" -> "Kotlin compiler"
        else -> key // Use the key itself as the phase name for unknown tasks
    }

    private class PhaseState(var started: Long = 0, var completed: Long = 0)
}
