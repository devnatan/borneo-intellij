package me.saiintbrisson.intellij.borneo.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement
import me.saiintbrisson.intellij.borneo.BorneoConstants

class BorneoRunProducer : LazyRunConfigurationProducer<BorneoRunConfiguration>() {

    override fun getConfigurationFactory(): ConfigurationFactory =
        BorneoRunConfigurationType.getInstance().runFactory

    override fun isConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        return file.name == BorneoConstants.MANIFEST_FILE && configuration.command == "run"
    }

    override fun setupConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        if (file.name != BorneoConstants.MANIFEST_FILE) return false

        configuration.command = "run"
        configuration.name = "Borneo Run"
        configuration.workingDirectory = file.parent?.path ?: return false
        return true
    }
}

class BorneoBuildProducer : LazyRunConfigurationProducer<BorneoRunConfiguration>() {

    override fun getConfigurationFactory(): ConfigurationFactory =
        BorneoRunConfigurationType.getInstance().buildFactory

    override fun isConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        return file.name == BorneoConstants.MANIFEST_FILE && configuration.command == "build"
    }

    override fun setupConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        if (file.name != BorneoConstants.MANIFEST_FILE) return false

        configuration.command = "build"
        configuration.name = "Borneo Build"
        configuration.workingDirectory = file.parent?.path ?: return false
        return true
    }
}

class BorneoTestProducer : LazyRunConfigurationProducer<BorneoRunConfiguration>() {

    override fun getConfigurationFactory(): ConfigurationFactory =
        BorneoRunConfigurationType.getInstance().testFactory

    override fun isConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        return file.name == BorneoConstants.MANIFEST_FILE && configuration.command == "test"
    }

    override fun setupConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>
    ): Boolean {
        val file = context.location?.virtualFile ?: return false
        if (file.name != BorneoConstants.MANIFEST_FILE) return false

        configuration.command = "test"
        configuration.name = "Borneo Test"
        configuration.workingDirectory = file.parent?.path ?: return false
        return true
    }
}
