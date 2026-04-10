package me.saiintbrisson.intellij.borneo.sync

import com.intellij.openapi.externalSystem.ExternalSystemAutoImportAware
import com.intellij.openapi.project.Project
import me.saiintbrisson.intellij.borneo.BorneoConstants
import java.io.File

class BorneoAutoImportAware : ExternalSystemAutoImportAware {

    override fun getAffectedExternalProjectPath(changedFileOrDirPath: String, project: Project): String? {
        val file = File(changedFileOrDirPath)

        // Only watch borneo.kdl ince borneo.lock is a build artifact that changes during sync
        if (file.name == BorneoConstants.MANIFEST_FILE) {
            return file.parentFile?.absolutePath
        }
        return null
    }

    override fun getAffectedExternalProjectFiles(projectPath: String?, project: Project): MutableList<File> {
        if (projectPath == null) return mutableListOf()
        val manifest = File(projectPath, BorneoConstants.MANIFEST_FILE)
        return if (manifest.exists()) mutableListOf(manifest) else mutableListOf()
    }
}
