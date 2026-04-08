package me.saiintbrisson.intellij.borneo

import com.intellij.openapi.externalSystem.ExternalSystemAutoImportAware
import com.intellij.openapi.externalSystem.ExternalSystemManager
import com.intellij.openapi.externalSystem.model.ProjectSystemId
import com.intellij.openapi.externalSystem.service.project.ExternalSystemProjectResolver
import com.intellij.openapi.externalSystem.task.ExternalSystemTaskManager
import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.project.Project
import com.intellij.execution.configurations.SimpleJavaParameters
import com.intellij.openapi.util.Pair
import com.intellij.util.Function
import me.saiintbrisson.intellij.borneo.service.BorneoProjectResolver
import me.saiintbrisson.intellij.borneo.service.BorneoTaskManager
import me.saiintbrisson.intellij.borneo.settings.BorneoExecutionSettings
import me.saiintbrisson.intellij.borneo.settings.BorneoLocalSettings
import me.saiintbrisson.intellij.borneo.settings.BorneoProjectSettings
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings
import me.saiintbrisson.intellij.borneo.settings.BorneoSettingsListener
import me.saiintbrisson.intellij.borneo.sync.BorneoAutoImportAware

class BorneoManager : ExternalSystemAutoImportAware, ExternalSystemManager<
    BorneoProjectSettings,
    BorneoSettingsListener,
    BorneoSettings,
    BorneoLocalSettings,
    BorneoExecutionSettings
> {
    override fun getSystemId(): ProjectSystemId = BorneoConstants.SYSTEM_ID

    override fun getSettingsProvider(): Function<Project, BorneoSettings> =
        Function { project -> project.getService(BorneoSettings::class.java) }

    override fun getLocalSettingsProvider(): Function<Project, BorneoLocalSettings> =
        Function { project -> project.getService(BorneoLocalSettings::class.java) }

    override fun getExecutionSettingsProvider(): Function<Pair<Project, String>, BorneoExecutionSettings> =
        Function { pair ->
            val project = pair.first
            val settings = project.getService(BorneoSettings::class.java)
            val linkedSettings = settings.getLinkedProjectSettings(pair.second)
            val executable = linkedSettings?.borneoExecutable ?: "borneo"
            BorneoExecutionSettings(executable)
        }

    override fun getProjectResolverClass(): Class<out ExternalSystemProjectResolver<BorneoExecutionSettings>> =
        BorneoProjectResolver::class.java

    override fun getTaskManagerClass(): Class<out ExternalSystemTaskManager<BorneoExecutionSettings>> =
        BorneoTaskManager::class.java

    override fun getExternalProjectDescriptor(): FileChooserDescriptor =
        FileChooserDescriptor(true, false, false, false, false, false)
            .withFileFilter { it.name == BorneoConstants.MANIFEST_FILE }

    override fun enhanceRemoteProcessing(parameters: SimpleJavaParameters) {}

    // ExternalSystemAutoImportAware delegation
    private val autoImportAware = BorneoAutoImportAware()

    override fun getAffectedExternalProjectPath(changedFileOrDirPath: String, project: Project): String? {
        val settings = project.getService(BorneoSettings::class.java)
        val isAutoReload = settings.linkedProjectsSettings.any { it.autoReload }
        if (!isAutoReload) return null
        return autoImportAware.getAffectedExternalProjectPath(changedFileOrDirPath, project)
    }

    override fun getAffectedExternalProjectFiles(projectPath: String?, project: Project): MutableList<java.io.File> {
        val settings = project.getService(BorneoSettings::class.java)
        val isAutoReload = settings.linkedProjectsSettings.any { it.autoReload }
        if (!isAutoReload) return mutableListOf()
        return autoImportAware.getAffectedExternalProjectFiles(projectPath, project)
    }
}
