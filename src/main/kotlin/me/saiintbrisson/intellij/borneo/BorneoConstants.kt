package me.saiintbrisson.intellij.borneo

import com.intellij.openapi.externalSystem.model.ProjectSystemId

object BorneoConstants {
    @JvmField
    val SYSTEM_ID = ProjectSystemId("BORNEO")
    const val MANIFEST_FILE = "borneo.kdl"
    const val LOCK_FILE = "borneo.lock"
    const val BUILD_DIR = "build"
    const val LIBRARIES_DIR = "build/libraries"
}
