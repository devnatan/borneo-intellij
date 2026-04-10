package me.devnatan.borneo.intellij.kotlin

import com.intellij.facet.FacetTypeRegistry
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.externalSystem.model.DataNode
import com.intellij.openapi.externalSystem.model.Key
import com.intellij.openapi.externalSystem.model.project.ModuleData
import com.intellij.openapi.externalSystem.model.project.ProjectData
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider
import com.intellij.openapi.externalSystem.service.project.manage.AbstractProjectDataService
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.config.CompilerSettings
import org.jetbrains.kotlin.config.JvmTarget
import org.jetbrains.kotlin.config.LanguageVersion
import org.jetbrains.kotlin.idea.facet.KotlinFacet
import org.jetbrains.kotlin.idea.facet.KotlinFacetConfiguration
import org.jetbrains.kotlin.idea.facet.KotlinFacetType
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms

class BorneoKotlinDataService : AbstractProjectDataService<BorneoKotlinData, Module>() {

    private val log = Logger.getInstance(BorneoKotlinDataService::class.java)

    override fun getTargetDataKey(): Key<BorneoKotlinData> = BorneoKotlinData.KEY

    override fun importData(
        toImport: Collection<DataNode<BorneoKotlinData>>,
        projectData: ProjectData?,
        project: Project,
        modelsProvider: IdeModifiableModelsProvider
    ) {
        log.info("Borneo Kotlin data service: importing ${toImport.size} entries")
        for (dataNode in toImport) {
            val kotlinData = dataNode.data
            val moduleNode = dataNode.parent ?: continue
            val moduleData = moduleNode.data as? ModuleData ?: continue
            val module = modelsProvider.findIdeModule(moduleData) ?: continue
            configureKotlinFacet(module, kotlinData, modelsProvider)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun configureKotlinFacet(
        module: Module,
        kotlinData: BorneoKotlinData,
        modelsProvider: IdeModifiableModelsProvider
    ) {
        val facetType = FacetTypeRegistry.getInstance().findFacetType(KotlinFacetType.ID) ?: run {
            log.warn("KotlinFacetType not found in registry")
            return
        }
        val facetModel = modelsProvider.getModifiableFacetModel(module)

        var facet = facetModel.getFacetByType(facetType.id) as? KotlinFacet
        if (facet == null) {
            val config = facetType.createDefaultConfiguration() as KotlinFacetConfiguration
            facet = KotlinFacet(module, "Kotlin", config)
            facetModel.addFacet(facet)
            log.info("Created Kotlin facet for module: ${module.name}")
        }

        val settings = (facet.configuration as KotlinFacetConfiguration).settings

        // TODO: Hardcoded fallback to JVM_21 will silently become stale. Derive the fallback from
        //  the project SDK (ProjectRootManager.getInstance(project).projectSdk) instead of
        //  pinning a specific LTS — otherwise users on newer/older JDKs get a mismatched facet.
        val jvmTarget = kotlinData.javaRelease?.let { release ->
            JvmTarget.entries.find { it.description == release || it.description == "1.$release" }
        } ?: JvmTarget.JVM_21

        val versionStr = kotlinData.version
        val languageVersion = versionStr?.let {
            LanguageVersion.fromVersionString(it)
                ?: LanguageVersion.fromVersionString(it.substringBeforeLast('.'))
        }

        // Configure facet settings
        settings.useProjectSettings = false
        settings.targetPlatform = JvmPlatforms.jvmPlatformByTargetVersion(jvmTarget)

        if (languageVersion != null) {
            settings.languageLevel = languageVersion
            settings.apiLevel = languageVersion
        }

        // Initialize compiler arguments — required for Kotlin analysis to work
        val args = K2JVMCompilerArguments()
        args.jvmTarget = jvmTarget.description
        if (languageVersion != null) {
            args.languageVersion = languageVersion.versionString
            args.apiVersion = languageVersion.versionString
        }
        args.autoAdvanceLanguageVersion = false
        args.autoAdvanceApiVersion = false
        if (kotlinData.compilerArgs.isNotEmpty()) {
            args.freeArgs = kotlinData.compilerArgs.toMutableList()
        }
        settings.compilerArguments = args

        // Initialize compiler settings
        if (settings.compilerSettings == null) {
            settings.compilerSettings = CompilerSettings()
        }

        settings.updateMergedArguments()

        log.info("Configured Kotlin: language=${languageVersion}, jvmTarget=$jvmTarget, for module: ${module.name}")
    }
}
