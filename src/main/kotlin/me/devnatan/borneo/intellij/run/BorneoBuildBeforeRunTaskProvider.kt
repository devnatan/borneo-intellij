package me.devnatan.borneo.intellij.run

import com.intellij.execution.BeforeRunTask
import com.intellij.execution.BeforeRunTaskProvider
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.util.Key
import me.devnatan.borneo.intellij.BorneoSettings
import java.io.File
import javax.swing.Icon

class BorneoBuildBeforeRunTask : BeforeRunTask<BorneoBuildBeforeRunTask>(BorneoBuildBeforeRunTaskProvider.ID) {
    init {
        isEnabled = true
    }
}

class BorneoBuildBeforeRunTaskProvider : BeforeRunTaskProvider<BorneoBuildBeforeRunTask>() {

    override fun getId(): Key<BorneoBuildBeforeRunTask> = ID

    override fun getName(): String = "Borneo Build"

    override fun getIcon(): Icon = AllIcons.Actions.Compile

    override fun createTask(runConfiguration: RunConfiguration): BorneoBuildBeforeRunTask? {
        if (runConfiguration is BorneoRunConfiguration && runConfiguration.command == "build") {
            return null // Don't add "build" before a build config
        }
        if (runConfiguration is BorneoRunConfiguration) {
            return BorneoBuildBeforeRunTask()
        }
        return null
    }

    override fun executeTask(
        context: DataContext,
        configuration: RunConfiguration,
        environment: ExecutionEnvironment,
        task: BorneoBuildBeforeRunTask
    ): Boolean {
        val project = environment.project
        val settings = project.getService(BorneoSettings::class.java)
        val executable = settings.linkedProjectsSettings.firstOrNull()?.borneoExecutable ?: "borneo"

        val workingDir = when (configuration) {
            is BorneoRunConfiguration -> configuration.workingDirectory
            else -> project.basePath ?: return false
        }

        // FIXME: Build output is silently drained and the exception message is swallowed. When
        //  the before-run build fails, the user sees "Borneo Build failed" with zero diagnostic
        //  information — no compiler errors, no stderr. Pipe the output into a ConsoleView or at
        //  least into the Build tool window via BuildContentManager.
        // TODO: No timeout + no cancellation (same pattern as BorneoTaskManager / ProjectResolver).
        return try {
            val process = ProcessBuilder(executable, "build")
                .directory(File(workingDir))
                .redirectErrorStream(true)
                .start()

            process.inputStream.bufferedReader().forEachLine { /* consume */ }
            process.waitFor() == 0
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        val ID = Key.create<BorneoBuildBeforeRunTask>("Borneo.Build.BeforeRun")
    }
}
