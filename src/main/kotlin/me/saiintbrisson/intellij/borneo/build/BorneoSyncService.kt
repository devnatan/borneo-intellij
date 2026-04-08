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
        ).apply {
            isActivateToolWindowWhenAdded = true
            isActivateToolWindowWhenFailed = true
            isAutoFocusContent = false
        }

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
                            .dontReportRefreshErrors()
                            .dontNavigateToError()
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
                    val phaseInfo = phaseOf(key)
                    val phase = phases.getOrPut(phaseInfo.name) {
                        viewManager.onEvent(buildId, StartEventImpl(
                            phaseInfo.name, buildId, System.currentTimeMillis(), phaseInfo.name
                        ))
                        PhaseState()
                    }
                    phase.started++

                    if (phaseInfo.showChildren) {
                        val childLabel = displayName(key, msg)
                        viewManager.onEvent(buildId, StartEventImpl(
                            childLabel, phaseInfo.name, System.currentTimeMillis(), childLabel
                        ))
                        phase.childLabels[key] = childLabel
                    }

                    viewManager.onEvent(buildId, ProgressBuildEventImpl(
                        phaseInfo.name, buildId, System.currentTimeMillis(),
                        "$msg",
                        phase.completed, phase.started, "items"
                    ))
                }
                "end" -> {
                    val key = event.key ?: return@forEachLine
                    val msg = event.msg
                    val phaseInfo = phaseOf(key)
                    val phase = phases[phaseInfo.name] ?: return@forEachLine
                    phase.completed++

                    if (phaseInfo.showChildren) {
                        val childLabel = phase.childLabels[key] ?: displayName(key, msg ?: key)
                        viewManager.onEvent(buildId, FinishEventImpl(
                            childLabel, phaseInfo.name, System.currentTimeMillis(),
                            childLabel, SuccessResultImpl()
                        ))
                    }

                    viewManager.onEvent(buildId, ProgressBuildEventImpl(
                        phaseInfo.name, buildId, System.currentTimeMillis(),
                        msg ?: phaseInfo.name,
                        phase.completed, phase.started, "items"
                    ))

                    if (phase.completed >= phase.started) {
                        viewManager.onEvent(buildId, FinishEventImpl(
                            phaseInfo.name, buildId, System.currentTimeMillis(),
                            phaseInfo.name, SuccessResultImpl()
                        ))
                        phases.remove(phaseInfo.name)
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

    private fun displayName(key: String, msg: String): String {
        // Strip prefixes like "dl:", "resolve:" and verbs like "downloading ", "resolving "
        return msg
            .removePrefix("downloading ")
            .removePrefix("resolving ")
    }

    private data class PhaseInfo(val name: String, val showChildren: Boolean)

    private fun phaseOf(key: String): PhaseInfo = when {
        key.startsWith("resolve:") -> PhaseInfo("Resolving dependencies", showChildren = true)
        key.startsWith("dl:") -> PhaseInfo("Downloading artifacts", showChildren = true)
        key == "javac" -> PhaseInfo("Compiling Java", showChildren = false)
        key == "kotlinc" -> PhaseInfo("Compiling Kotlin", showChildren = false)
        key == "compile-tests" -> PhaseInfo("Compiling tests", showChildren = false)
        key == "package" -> PhaseInfo("Packaging", showChildren = false)
        key == "shadow" -> PhaseInfo("Bundling shadow JAR", showChildren = false)
        key == "kotlin" -> PhaseInfo("Downloading Kotlin", showChildren = false)
        else -> PhaseInfo(key, showChildren = false)
    }

    private class PhaseState(
        var started: Long = 0,
        var completed: Long = 0,
        val childLabels: MutableMap<String, String> = mutableMapOf(),
    )
}
