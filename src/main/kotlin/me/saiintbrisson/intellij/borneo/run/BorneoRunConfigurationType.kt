package me.saiintbrisson.intellij.borneo.run

import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.icons.AllIcons

class BorneoRunConfigurationType : ConfigurationTypeBase(
    ID,
    "Borneo",
    "Run Borneo commands",
    AllIcons.Actions.Execute
) {
    val buildFactory = BorneoConfigurationFactory(this, "Build", "build", AllIcons.Actions.Compile)
    val runFactory = BorneoConfigurationFactory(this, "Run", "run", AllIcons.Actions.Execute)
    val testFactory = BorneoConfigurationFactory(this, "Test", "test", AllIcons.RunConfigurations.TestState.Run)
    val cleanFactory = BorneoConfigurationFactory(this, "Clean", "clean", AllIcons.Actions.GC)

    init {
        addFactory(buildFactory)
        addFactory(runFactory)
        addFactory(testFactory)
        addFactory(cleanFactory)
    }

    companion object {
        const val ID = "BorneoRunConfiguration"

        fun getInstance(): BorneoRunConfigurationType =
            ConfigurationTypeUtil.findConfigurationType(BorneoRunConfigurationType::class.java)
    }
}
