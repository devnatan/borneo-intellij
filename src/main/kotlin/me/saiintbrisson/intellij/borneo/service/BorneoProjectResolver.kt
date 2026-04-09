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

        // Run borneo sync to download dependencies and update lock file
        if (!isPreviewMode) {
            activateBuildToolWindow(id)
            val syncOk = runBorneoSync(id, projectPath, settings, listener)
            if (!syncOk) {
                listener.onTaskOutput(id, "Skipping project model update due to sync failure\n", false)
            }
        }

        val manifest = ManifestParser.parseFile(manifestFile)

        // Create ProjectData
        val projectData = ProjectData(BorneoConstants.SYSTEM_ID, manifest.artifact, projectPath, projectPath)
        val projectNode = DataNode(ProjectKeys.PROJECT, projectData, null)

        // Create ModuleData
        val moduleId = "${manifest.group}:${manifest.artifact}"
        val ideaModulesDir = "$projectPath/.idea/modules"
        val moduleData = ModuleData(
            moduleId,
            BorneoConstants.SYSTEM_ID,
            StdModuleTypes.JAVA.id,
            manifest.artifact,
            ideaModulesDir,
            projectPath
        )

        manifest.java?.release?.let { release ->
            try {
                val level = LanguageLevel.parse(release)
                if (level != null) {
                    moduleData.setProperty("sourceCompatibility", release)
                    moduleData.setProperty("targetCompatibility", release)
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
            // Build scope map from manifest (source of truth for direct dependencies)
            val manifestScopes = manifest.dependencies
                .filter { it.coordinates != null }
                .associate { it.coordinates!! to it.scope }

            // Use lock file — has all resolved dependencies including transitives
            for (artifact in lockFile.artifacts) {
                // For direct dependencies (depth 0), prefer manifest scope over lock file
                val effectiveArtifact = manifestScopes[artifact.coordinates]?.let { scope ->
                    artifact.copy(scope = scope)
                } ?: artifact

                if (effectiveArtifact.isLocal) {
                    addLocalDependency(moduleNode, moduleData, projectPath, effectiveArtifact.path!!, effectiveArtifact.scope)
                } else {
                    addMavenDependency(moduleNode, moduleData, cacheDir, effectiveArtifact)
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
    ): Boolean {
        val executable = settings?.borneoExecutable ?: "borneo"
        try {
            listener.onTaskOutput(id, "Running: $executable --format json sync\n\n", true)

            val process = ProcessBuilder(executable, "--format", "json", "sync")
                .directory(File(projectPath))
                .redirectErrorStream(true)
                .start()

            val phases = mutableMapOf<String, SyncPhase>()
            val phaseTotals = mutableMapOf<String, Long>()
            process.inputStream.bufferedReader().forEachLine { line ->
                val event = me.saiintbrisson.intellij.borneo.build.BorneoEvent.parse(line.trim())
                if (event != null) {
                    handleSyncEvent(id, listener, event, phases, phaseTotals)
                } else if (line.isNotBlank()) {
                    listener.onTaskOutput(id, "$line\n", true)
                }
            }

            val exitCode = process.waitFor()
            if (exitCode != 0) {
                listener.onTaskOutput(id, "\nBorneo sync failed (exit code $exitCode)\n", false)
                return false
            }
            listener.onTaskOutput(id, "\nSync completed\n", true)
            refreshProjectFiles(id, projectPath)
            return true
        } catch (e: Exception) {
            listener.onTaskOutput(id, "Failed to run borneo: ${e.message}\n", false)
            return false
        }
    }

    private fun refreshProjectFiles(id: ExternalSystemTaskId, projectPath: String) {
        val project = id.findProject() ?: return
        com.intellij.openapi.application.ApplicationManager.getApplication().invokeAndWait {
            val lfs = com.intellij.openapi.vfs.LocalFileSystem.getInstance()
            // Refresh build dir (downloaded JARs)
            val buildDir = lfs.findFileByPath("$projectPath/${BorneoConstants.BUILD_DIR}")
            if (buildDir != null) {
                buildDir.refresh(false, true)
            } else {
                lfs.refreshAndFindFileByPath("$projectPath/${BorneoConstants.BUILD_DIR}")
            }
            // Refresh lock file so editor shows updated content
            lfs.findFileByPath("$projectPath/${BorneoConstants.LOCK_FILE}")?.refresh(false, false)
        }
    }

    private fun handleSyncEvent(
        id: ExternalSystemTaskId,
        listener: ExternalSystemTaskNotificationListener,
        event: me.saiintbrisson.intellij.borneo.build.BorneoEvent,
        phases: MutableMap<String, SyncPhase>,
        phaseTotals: MutableMap<String, Long>
    ) {
        val now = System.currentTimeMillis()
        when (event.event) {
            "begin" -> {
                val key = event.key ?: return
                val msg = event.msg ?: key
                val phaseName = phaseNameOf(key)
                val phase = phases.getOrPut(phaseName) {
                    emitStart(id, listener, phaseName, null, phaseName, now)
                    SyncPhase(startTime = now, total = phaseTotals.remove(phaseName) ?: -1)
                }
                phase.started++

                if (isGroupPhase(key)) {
                    val label = msg.removePrefix("downloading ").removePrefix("resolving ")
                    emitStart(id, listener, key, phaseName, label, now)
                    phase.childLabels[key] = label
                    phase.childStartTimes[key] = now
                    emitProgress(id, listener, phaseName, null, msg, phase.completed, phase.total, now)
                }
            }
            "end" -> {
                val key = event.key ?: return
                val msg = event.msg
                val phaseName = phaseNameOf(key)
                val phase = phases[phaseName] ?: return
                phase.completed++

                if (isGroupPhase(key)) {
                    val label = phase.childLabels.remove(key)
                        ?: msg?.removePrefix("downloading ")?.removePrefix("resolving ") ?: key
                    val childStart = phase.childStartTimes.remove(key) ?: now
                    emitFinish(id, listener, key, phaseName, label, childStart, now)
                    emitProgress(id, listener, phaseName, null, msg ?: phaseName, phase.completed, phase.total, now)
                }

                if (phase.completed >= phase.started) {
                    emitFinish(id, listener, phaseName, null, phaseName, phase.startTime, now)
                    phases.remove(phaseName)
                }
            }
            "log" -> {
                val msg = event.msg ?: ""
                parsePhaseTotal(msg, "Resolving dependencies", RESOLVE_TOTAL_PATTERN, phases, phaseTotals)
                parsePhaseTotal(msg, "Downloading artifacts", DOWNLOAD_TOTAL_PATTERN, phases, phaseTotals)
                listener.onTaskOutput(id, "$msg\n", true)
            }
            "fatal" -> listener.onTaskOutput(id, "FATAL: ${event.msg}\n", false)
            "stdout" -> event.data?.let { listener.onTaskOutput(id, it, true) }
            "stderr" -> event.data?.let { listener.onTaskOutput(id, it, false) }
        }
    }

    private fun emitStart(
        id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener,
        eventId: String, parentId: String?, displayName: String, time: Long
    ) {
        val descriptor = com.intellij.openapi.externalSystem.model.task.event.OperationDescriptor(displayName, time)
        val event = com.intellij.openapi.externalSystem.model.task.event.ExternalSystemStartEvent(eventId, parentId, descriptor)
        listener.onStatusChange(
            com.intellij.openapi.externalSystem.model.task.event.ExternalSystemTaskExecutionEvent(id, event)
        )
    }

    private fun emitFinish(
        id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener,
        eventId: String, parentId: String?, displayName: String, startTime: Long, endTime: Long
    ) {
        val descriptor = com.intellij.openapi.externalSystem.model.task.event.OperationDescriptor(displayName, endTime)
        val result = com.intellij.openapi.externalSystem.model.task.event.SuccessResult(startTime, endTime, false)
        val event = com.intellij.openapi.externalSystem.model.task.event.ExternalSystemFinishEvent(eventId, parentId, descriptor, result)
        listener.onStatusChange(
            com.intellij.openapi.externalSystem.model.task.event.ExternalSystemTaskExecutionEvent(id, event)
        )
    }

    private fun emitProgress(
        id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener,
        eventId: String, parentId: String?, displayName: String, progress: Long, total: Long, time: Long
    ) {
        val descriptor = com.intellij.openapi.externalSystem.model.task.event.OperationDescriptor(displayName, time)
        val event = com.intellij.openapi.externalSystem.model.task.event.ExternalSystemStatusEvent(
            eventId, parentId, descriptor, total, progress, "items"
        )
        listener.onStatusChange(
            com.intellij.openapi.externalSystem.model.task.event.ExternalSystemTaskExecutionEvent(id, event)
        )
    }

    private val RESOLVE_TOTAL_PATTERN = Regex("""resolving (\d+) direct dependenc""")
    private val DOWNLOAD_TOTAL_PATTERN = Regex("""resolved (\d+) artifacts""")

    private fun parsePhaseTotal(msg: String, phaseName: String, pattern: Regex, phases: MutableMap<String, SyncPhase>, phaseTotals: MutableMap<String, Long>) {
        val match = pattern.find(msg) ?: return
        val count = match.groupValues[1].toLongOrNull() ?: return
        val phase = phases[phaseName]
        if (phase != null) {
            phase.total = count
        } else {
            phaseTotals[phaseName] = count
        }
    }

    private fun isGroupPhase(key: String): Boolean =
        key.startsWith("resolve:") || key.startsWith("dl:")

    private fun phaseNameOf(key: String): String = when {
        key.startsWith("resolve:") -> "Resolving dependencies"
        key.startsWith("dl:") -> "Downloading artifacts"
        key == "javac" -> "Compiling Java"
        key == "kotlinc" -> "Compiling Kotlin"
        key == "compile-tests" -> "Compiling tests"
        key == "package" -> "Packaging"
        key == "shadow" -> "Bundling shadow JAR"
        key == "kotlin" -> "Downloading Kotlin"
        else -> key
    }

    private class SyncPhase(
        var started: Long = 0,
        var completed: Long = 0,
        var total: Long = -1,
        var startTime: Long = System.currentTimeMillis(),
        val childLabels: MutableMap<String, String> = mutableMapOf(),
        val childStartTimes: MutableMap<String, Long> = mutableMapOf(),
    )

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

        // Mark Kotlin libraries as internal so the Kotlin plugin recognizes them
        val isKotlinLib = groupId == "org.jetbrains.kotlin" || groupId == "org.jetbrains"
        val libraryData = LibraryData(BorneoConstants.SYSTEM_ID, coords, isKotlinLib)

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

    private fun activateBuildToolWindow(id: ExternalSystemTaskId) {
        val project = id.findProject() ?: return
        com.intellij.openapi.application.ApplicationManager.getApplication().invokeLater {
            val toolWindow = com.intellij.openapi.wm.ToolWindowManager.getInstance(project)
                .getToolWindow("Build")
            toolWindow?.show()
        }
    }

    override fun cancelTask(id: ExternalSystemTaskId, listener: ExternalSystemTaskNotificationListener): Boolean {
        return false
    }
}
