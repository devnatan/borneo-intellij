package me.saiintbrisson.intellij.borneo.service

import com.intellij.openapi.externalSystem.model.DataNode
import com.intellij.openapi.externalSystem.model.ProjectKeys
import com.intellij.openapi.externalSystem.model.project.ContentRootData
import com.intellij.openapi.externalSystem.model.project.ExternalSystemSourceType
import com.intellij.openapi.externalSystem.model.project.LibraryData
import com.intellij.openapi.externalSystem.model.project.LibraryDependencyData
import com.intellij.openapi.externalSystem.model.project.LibraryLevel
import com.intellij.openapi.externalSystem.model.project.LibraryPathType
import com.intellij.openapi.externalSystem.model.project.ModuleData
import com.intellij.openapi.externalSystem.model.project.ProjectData
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener
import com.intellij.openapi.externalSystem.service.project.ExternalSystemProjectResolver
import com.intellij.openapi.module.StdModuleTypes
import com.intellij.openapi.roots.DependencyScope
import com.intellij.pom.java.LanguageLevel
import me.saiintbrisson.intellij.borneo.BorneoConstants
import me.saiintbrisson.intellij.borneo.manifest.LockArtifact
import me.saiintbrisson.intellij.borneo.manifest.LockFileParser
import me.saiintbrisson.intellij.borneo.manifest.ManifestParser
import me.saiintbrisson.intellij.borneo.settings.BorneoExecutionSettings
import java.io.File

class BorneoProjectResolver : ExternalSystemProjectResolver<BorneoExecutionSettings> {

    override fun resolveProjectInfo(
        id: ExternalSystemTaskId,
        projectPath: String,
        isPreviewMode: Boolean,
        settings: BorneoExecutionSettings?,
        listener: ExternalSystemTaskNotificationListener
    ): DataNode<ProjectData>? {
        val manifestFile = File(projectPath, BorneoConstants.MANIFEST_FILE)
        if (!manifestFile.exists()) return null

        val manifest = ManifestParser.parseFile(manifestFile)

        // Run borneo sync to resolve dependencies and update lock file
        if (!isPreviewMode) {
            runBorneoSync(id, projectPath, settings, listener)
        }

        // Create ProjectData
        val projectData = ProjectData(BorneoConstants.SYSTEM_ID, manifest.artifact, projectPath, projectPath)
        val projectNode = DataNode(ProjectKeys.PROJECT, projectData, null)

        // Create ModuleData
        val moduleId = "${manifest.group}:${manifest.artifact}"
        val moduleData = ModuleData(
            moduleId,
            BorneoConstants.SYSTEM_ID,
            StdModuleTypes.JAVA.id,
            manifest.artifact,
            projectPath,
            projectPath
        )

        manifest.java?.release?.let { release ->
            try {
                val level = LanguageLevel.parse(release)
                if (level != null) {
                    @Suppress("DEPRECATION")
                    moduleData.targetCompatibility = release
                    @Suppress("DEPRECATION")
                    moduleData.sourceCompatibility = release
                }
            } catch (_: Exception) {}
        }

        val moduleNode = projectNode.createChild(ProjectKeys.MODULE, moduleData)

        // Content root with source directories
        val contentRoot = ContentRootData(BorneoConstants.SYSTEM_ID, projectPath)
        contentRoot.storePath(ExternalSystemSourceType.SOURCE, "$projectPath/${manifest.source}")
        contentRoot.storePath(ExternalSystemSourceType.RESOURCE, "$projectPath/${manifest.resources}")

        // Kotlin source roots
        manifest.kotlin?.let { kotlin ->
            contentRoot.storePath(ExternalSystemSourceType.SOURCE, "$projectPath/${kotlin.source}")
            contentRoot.storePath(ExternalSystemSourceType.TEST, "$projectPath/${kotlin.testSource}")
        }

        manifest.test?.let { test ->
            contentRoot.storePath(ExternalSystemSourceType.TEST, "$projectPath/${test.source}")
            contentRoot.storePath(ExternalSystemSourceType.TEST_RESOURCE, "$projectPath/${test.resources}")
        }

        contentRoot.storePath(ExternalSystemSourceType.EXCLUDED, "$projectPath/${BorneoConstants.BUILD_DIR}")
        moduleNode.createChild(ProjectKeys.CONTENT_ROOT, contentRoot)

        // Emit Kotlin data for facet configuration (compiler only)
        // kotlin-stdlib must be declared explicitly in dependencies { }
        manifest.kotlin?.let { kotlin ->
            val kotlinData = me.saiintbrisson.intellij.borneo.kotlin.BorneoKotlinData(
                version = kotlin.version,
                source = kotlin.source,
                testSource = kotlin.testSource,
                compilerArgs = kotlin.compilerArgs,
                javaRelease = manifest.java?.release,
            )
            moduleNode.createChild(me.saiintbrisson.intellij.borneo.kotlin.BorneoKotlinData.KEY, kotlinData)
        }

        // Resolve dependencies from lock file (includes transitives)
        val cacheDir = File(projectPath, BorneoConstants.LIBRARIES_DIR)
        val lockFile = LockFileParser.parseFile(File(projectPath, BorneoConstants.LOCK_FILE))

        if (lockFile != null) {
            // Use lock file — has all resolved dependencies including transitives
            for (artifact in lockFile.artifacts) {
                if (artifact.isLocal) {
                    addLocalDependency(moduleNode, moduleData, projectPath, artifact.path!!, "compile")
                } else {
                    addMavenDependency(moduleNode, moduleData, cacheDir, artifact)
                }
            }
        } else {
            // Fallback: use manifest dependencies directly (no transitives)
            for (dep in manifest.dependencies) {
                if (dep.path != null) {
                    addLocalDependency(moduleNode, moduleData, projectPath, dep.path, dep.scope)
                } else if (dep.coordinates != null) {
                    addDependencyFromCoordinates(moduleNode, moduleData, cacheDir, dep.coordinates, dep.scope)
                }
            }
        }

        return projectNode
    }

    private fun runBorneoSync(
        id: ExternalSystemTaskId,
        projectPath: String,
        settings: BorneoExecutionSettings?,
        listener: ExternalSystemTaskNotificationListener
    ) {
        val executable = settings?.borneoExecutable ?: "borneo"
        val project = id.findProject() ?: return

        listener.onTaskOutput(id, "Running: $executable --format json sync\n\n", true)

        val task = me.saiintbrisson.intellij.borneo.build.BorneoPreImportTask(project, projectPath, executable, "sync")
        val exitCode = task.run()

        // Replay output to sync console
        val processor = me.saiintbrisson.intellij.borneo.build.BorneoProgressProcessor(id, listener)
        for (line in task.getOutputLines()) {
            val event = me.saiintbrisson.intellij.borneo.build.BorneoEvent.parse(line.trim())
            if (event != null) {
                // Re-emit as console output only (progress already shown via indicator)
                when (event.event) {
                    "begin" -> event.msg?.let { listener.onTaskOutput(id, "  ▸ $it\n", true) }
                    "end" -> event.msg?.let { listener.onTaskOutput(id, "  ✓ $it\n", true) }
                    "log" -> event.msg?.let { listener.onTaskOutput(id, "$it\n", true) }
                    "fatal" -> event.msg?.let { listener.onTaskOutput(id, "FATAL: $it\n", false) }
                    "stdout" -> event.data?.let { listener.onTaskOutput(id, it, true) }
                    "stderr" -> event.data?.let { listener.onTaskOutput(id, it, false) }
                }
            }
        }

        if (exitCode != 0) {
            listener.onTaskOutput(id, "\nBorneo sync exited with code $exitCode\n", false)
        } else {
            listener.onTaskOutput(id, "\nSync completed successfully\n", true)
        }
    }

    private fun addMavenDependency(
        moduleNode: DataNode<ModuleData>,
        moduleData: ModuleData,
        cacheDir: File,
        artifact: LockArtifact
    ) {
        val coords = artifact.coordinates
        val parts = coords.split(":")
        if (parts.size < 3) return

        val (groupId, artifactId, version) = parts

        val libraryData = LibraryData(BorneoConstants.SYSTEM_ID, coords)

        // Borneo stores JARs as: build/libraries/<groupId>-<artifactId>-<version>.jar
        val jarFileName = "$groupId-$artifactId-$version.jar"
        val jarFile = File(cacheDir, jarFileName)
        if (jarFile.exists()) {
            libraryData.addPath(LibraryPathType.BINARY, jarFile.absolutePath)
        }

        // Check for sources jar
        val sourcesFileName = "$groupId-$artifactId-$version-sources.jar"
        val sourcesFile = File(cacheDir, sourcesFileName)
        if (sourcesFile.exists()) {
            libraryData.addPath(LibraryPathType.SOURCE, sourcesFile.absolutePath)
        }

        val libraryDepData = LibraryDependencyData(moduleData, libraryData, LibraryLevel.MODULE)
        libraryDepData.scope = mapScope(artifact.scope)
        moduleNode.createChild(ProjectKeys.LIBRARY_DEPENDENCY, libraryDepData)
    }

    private fun addDependencyFromCoordinates(
        moduleNode: DataNode<ModuleData>,
        moduleData: ModuleData,
        cacheDir: File,
        coordinates: String,
        scope: String
    ) {
        val parts = coordinates.split(":")
        if (parts.size < 3) return

        val (groupId, artifactId, version) = parts

        val libraryData = LibraryData(BorneoConstants.SYSTEM_ID, coordinates)

        val jarFileName = "$groupId-$artifactId-$version.jar"
        val jarFile = File(cacheDir, jarFileName)
        if (jarFile.exists()) {
            libraryData.addPath(LibraryPathType.BINARY, jarFile.absolutePath)
        }

        val libraryDepData = LibraryDependencyData(moduleData, libraryData, LibraryLevel.MODULE)
        libraryDepData.scope = mapScope(scope)
        moduleNode.createChild(ProjectKeys.LIBRARY_DEPENDENCY, libraryDepData)
    }

    private fun addLocalDependency(
        moduleNode: DataNode<ModuleData>,
        moduleData: ModuleData,
        projectPath: String,
        path: String,
        scope: String
    ) {
        val jarFile = File(projectPath, path)
        val libraryData = LibraryData(BorneoConstants.SYSTEM_ID, jarFile.nameWithoutExtension)
        if (jarFile.exists()) {
            libraryData.addPath(LibraryPathType.BINARY, jarFile.absolutePath)
        }

        val libraryDepData = LibraryDependencyData(moduleData, libraryData, LibraryLevel.MODULE)
        libraryDepData.scope = mapScope(scope)
        moduleNode.createChild(ProjectKeys.LIBRARY_DEPENDENCY, libraryDepData)
    }

    private fun mapScope(scope: String): DependencyScope = when (scope) {
        "compile" -> DependencyScope.COMPILE
        "runtime" -> DependencyScope.RUNTIME
        "provided" -> DependencyScope.PROVIDED
        "test" -> DependencyScope.TEST
        "processor" -> DependencyScope.COMPILE
        else -> DependencyScope.COMPILE
    }

    override fun cancelTask(id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener): Boolean {
        return false
    }
}
