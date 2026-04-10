package me.devnatan.borneo.intellij.run

import com.intellij.execution.DefaultExecutionResult
import com.intellij.execution.ExecutionResult
import com.intellij.execution.Executor
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.KillableColoredProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.ui.ConsoleView
import me.devnatan.borneo.intellij.BorneoSettings

class BorneoCommandLineState(
    private val config: BorneoRunConfiguration,
    environment: ExecutionEnvironment
) : CommandLineState(environment) {

    override fun startProcess(): ProcessHandler {
        // TODO: Picking the first linked project is wrong when multiple Borneo projects are
        //  linked in the same IDE window. Match by `config.workingDirectory` to find the correct
        //  BorneoProjectSettings.
        val settings = config.project.getService(BorneoSettings::class.java)
        val executable = settings.linkedProjectsSettings.firstOrNull()?.borneoExecutable ?: "borneo"

        val commandLine = GeneralCommandLine(executable, config.command)
            .withWorkDirectory(config.workingDirectory)
            .withCharset(Charsets.UTF_8)
            .withParentEnvironmentType(GeneralCommandLine.ParentEnvironmentType.CONSOLE)

        // FIXME: Splitting on whitespace breaks any argument that contains spaces, even when the
        //  user quoted it (e.g. `--jvm-arg "-Xmx 1g"`). Use ParametersListUtil.parse(config.arguments)
        //  which handles quoting the way every other IntelliJ run configuration does.
        if (config.arguments.isNotBlank()) {
            commandLine.addParameters(config.arguments.split("\\s+".toRegex()))
        }

        val handler = KillableColoredProcessHandler(commandLine)
        ProcessTerminatedListener.attach(handler)
        return handler
    }

    override fun execute(executor: Executor, runner: ProgramRunner<*>): ExecutionResult {
        val handler = startProcess()
        val console: ConsoleView = createConsole(executor)!!
        console.attachToProcess(handler)
        return DefaultExecutionResult(console, handler)
    }
}
