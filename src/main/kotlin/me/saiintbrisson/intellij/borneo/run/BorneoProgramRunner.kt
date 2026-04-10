package me.saiintbrisson.intellij.borneo.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.configurations.RunnerSettings
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.runners.RunContentBuilder

class BorneoProgramRunner : ProgramRunner<RunnerSettings> {

    override fun getRunnerId(): String = "BorneoProgramRunner"

    override fun canRun(executorId: String, profile: RunProfile): Boolean {
        return profile is BorneoRunConfiguration
    }

    override fun execute(environment: ExecutionEnvironment) {
        val state = environment.state ?: throw ExecutionException("RunProfileState is null")
        val result = state.execute(environment.executor, this)
            ?: throw ExecutionException("ExecutionResult is null")

        RunContentBuilder(result, environment).showRunContent(environment.contentToReuse)
    }
}
