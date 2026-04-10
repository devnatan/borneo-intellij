package me.devnatan.borneo.intellij.manifest

import me.devnatan.borneo.intellij.kdl.KdlNode
import me.devnatan.borneo.intellij.kdl.KdlParser
import java.io.File

// TODO: Introduce a dedicated `BorneoManifestException` (or similar) instead of raising raw
//  IllegalStateException via `error(...)`. Callers (BorneoProjectResolver) currently have no way
//  to distinguish a malformed manifest from any other runtime failure, which makes user-facing
//  error reporting impossible.
// TODO: Validate enum-like fields here (dependency scope ∈ {compile, runtime, provided, processor,
//  test}; repository checksum-policy ∈ {fail, warn, ignore}; build packaging, etc). Currently
//  invalid values silently fall through and surface as confusing errors downstream.
object ManifestParser {

    fun parse(kdlContent: String): BorneoManifest {
        val document = KdlParser.parse(kdlContent)
        val nodes = document.nodes

        fun findNode(name: String): KdlNode? = nodes.firstOrNull { it.name == name }
        fun stringArg(name: String): String? = findNode(name)?.getArgument(0)?.asString()

        val group = stringArg("group") ?: error("Missing required 'group' in borneo.kdl")
        val artifact = stringArg("artifact") ?: error("Missing required 'artifact' in borneo.kdl")
        val version = stringArg("version") ?: error("Missing required 'version' in borneo.kdl")

        return BorneoManifest(
            group = group,
            artifact = artifact,
            version = version,
            description = stringArg("description"),
            author = stringArg("author"),
            entry = stringArg("entry"),
            source = stringArg("source") ?: "src/main/java",
            resources = stringArg("resources") ?: "src/main/resources",
            java = findNode("java")?.let { parseJavaConfig(it) },
            repositories = findNode("repositories")?.let { parseRepositoriesConfig(it) },
            dependencies = findNode("dependencies")?.let { parseDependencies(it) } ?: emptyList(),
            kotlin = findNode("kotlin")?.let { parseKotlinConfig(it) },
            build = findNode("build")?.let { parseBuildConfig(it) },
            test = findNode("test")?.let { parseTestConfig(it) },
        )
    }

    fun parseFile(file: File): BorneoManifest {
        return parse(file.readText())
    }

    private fun parseJavaConfig(node: KdlNode): JavaConfig {
        val release = node.getChild("release")?.getArgument(0)?.asString()
        val compilerArgs = node.getChild("compiler-args")
            ?.arguments
            ?.mapNotNull { it.asString() }
            ?: emptyList()

        return JavaConfig(
            release = release,
            compilerArgs = compilerArgs,
        )
    }

    private fun parseRepositoriesConfig(node: KdlNode): RepositoriesConfig {
        val strategy = node.getProperty("strategy")?.asString() ?: "race"
        val repositories = node.children.map { child ->
            val url = if (child.name == "central") {
                "central"
            } else {
                // The node name is the URL (quoted string used as node name)
                child.name
            }
            val checksumPolicy = child.getProperty("checksum-policy")?.asString() ?: "fail"
            val enabled = child.getProperty("enabled")?.asBoolean() ?: true

            RepositoryEntry(
                url = url,
                checksumPolicy = checksumPolicy,
                enabled = enabled,
            )
        }

        return RepositoriesConfig(
            strategy = strategy,
            repositories = repositories,
        )
    }

    private fun parseDependencies(node: KdlNode): List<BorneoDependency> {
        return node.children.map { child ->
            val scope = child.name
            val coordinates = child.getArgument(0)?.asString()
            val path = child.getProperty("path")?.asString()
            val type = child.getProperty("type")?.asString() ?: "jar"
            val classifier = child.getProperty("classifier")?.asString()
            val exclusions = child.getChildren("exclude").mapNotNull { exclude ->
                exclude.getArgument(0)?.asString()
            }

            BorneoDependency(
                scope = scope,
                coordinates = coordinates,
                path = path,
                type = type,
                classifier = classifier,
                exclusions = exclusions,
            )
        }
    }

    private fun parseKotlinConfig(node: KdlNode): KotlinConfig {
        val version = node.getArgument(0)?.asString()
        val source = node.getChild("source")?.getArgument(0)?.asString() ?: "src/main/kotlin"
        val testSource = node.getChild("test-source")?.getArgument(0)?.asString() ?: "src/test/kotlin"
        val compilerArgs = node.getChild("compiler-args")
            ?.arguments
            ?.mapNotNull { it.asString() }
            ?: emptyList()

        return KotlinConfig(
            version = version,
            source = source,
            testSource = testSource,
            compilerArgs = compilerArgs,
        )
    }

    private fun parseBuildConfig(node: KdlNode): BuildConfig {
        val packaging = node.getChild("packaging")?.getArgument(0)?.asString() ?: "jar"
        val output = node.getChild("output")?.getArgument(0)?.asString()
        // FIXME: This double-parses `shadow` (once as String, once as Boolean) because the KDL parser
        //  sometimes yields KdlBoolean and sometimes KdlString for bare `true`/`false`. Fix the
        //  parser to always emit KdlBoolean for those literals, then simplify this to a single call.
        val shadowStr = node.getChild("shadow")?.getArgument(0)?.asString()
        val shadow = shadowStr?.toBooleanStrictOrNull() ?: (node.getChild("shadow")?.getArgument(0)?.asBoolean() ?: false)
        val postBuild = node.getChild("post-build")?.getArgument(0)?.asString()
        val manifestNode = node.getChild("manifest")
        val manifest = manifestNode?.children?.associate { entry ->
            entry.name to (entry.getArgument(0)?.asString() ?: "")
        } ?: emptyMap()

        return BuildConfig(
            packaging = packaging,
            output = output,
            shadow = shadow,
            postBuild = postBuild,
            manifest = manifest,
        )
    }

    private fun parseTestConfig(node: KdlNode): TestConfig {
        val source = node.getChild("source")?.getArgument(0)?.asString() ?: "src/test/java"
        val resources = node.getChild("resources")?.getArgument(0)?.asString() ?: "src/test/resources"
        val jvmArgs = node.getChild("jvm-args")
            ?.arguments
            ?.mapNotNull { it.asString() }
            ?: emptyList()

        return TestConfig(
            source = source,
            resources = resources,
            jvmArgs = jvmArgs,
        )
    }
}
