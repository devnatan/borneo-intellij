package me.saiintbrisson.intellij.borneo.kotlin

import com.intellij.openapi.externalSystem.model.Key
import com.intellij.openapi.externalSystem.model.ProjectKeys
import java.io.Serializable

data class BorneoKotlinData(
    val version: String?,
    val source: String,
    val testSource: String,
    val compilerArgs: List<String>,
    val javaRelease: String? = null,
) : Serializable {
    companion object {
        private const val serialVersionUID = 1L

        @JvmField
        val KEY = Key.create(BorneoKotlinData::class.java, ProjectKeys.MODULE.processingWeight + 1)
    }
}
