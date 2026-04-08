package me.saiintbrisson.intellij.borneo.manifest

import me.saiintbrisson.intellij.borneo.kdl.KdlParser
import java.io.File

data class LockArtifact(
    val coordinates: String,
    val source: String?,
    val path: String?,
    val checksum: String?,
    val scope: String,
    val depth: Int,
    val isLocal: Boolean,
)

data class LockFile(
    val version: String,
    val artifacts: List<LockArtifact>,
)

object LockFileParser {

    fun parseFile(file: File): LockFile? {
        if (!file.exists()) return null
        return parse(file.readText())
    }

    fun parse(content: String): LockFile {
        val doc = KdlParser.parse(content)

        val version = doc.nodes.find { it.name == "version" }
            ?.getArgument(0)?.asString() ?: "1"

        val artifacts = mutableListOf<LockArtifact>()

        for (node in doc.nodes) {
            when (node.name) {
                "artifact" -> {
                    val coords = node.getArgument(0)?.asString() ?: continue
                    val source = node.getProperty("source")?.asString()
                    val path = node.getProperty("path")?.asString()
                    val checksum = node.getProperty("checksum")?.asString()
                    val scope = node.getProperty("scope")?.asString() ?: "compile"
                    val depth = node.getProperty("depth")?.asLong()?.toInt() ?: 0

                    artifacts.add(
                        LockArtifact(
                            coordinates = coords,
                            source = source,
                            path = path,
                            checksum = checksum,
                            scope = scope,
                            depth = depth,
                            isLocal = false,
                        )
                    )
                }
                "local" -> {
                    val path = node.getProperty("path")?.asString() ?: continue
                    val checksum = node.getProperty("checksum")?.asString()

                    artifacts.add(
                        LockArtifact(
                            coordinates = path,
                            source = null,
                            path = path,
                            checksum = checksum,
                            scope = "compile",
                            depth = 0,
                            isLocal = true,
                        )
                    )
                }
            }
        }

        return LockFile(version = version, artifacts = artifacts)
    }
}
