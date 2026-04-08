package me.saiintbrisson.intellij.borneo.manifest

data class BorneoManifest(
    val group: String,
    val artifact: String,
    val version: String,
    val description: String? = null,
    val author: String? = null,
    val entry: String? = null,
    val source: String = "src/main/java",
    val resources: String = "src/main/resources",
    val java: JavaConfig? = null,
    val repositories: RepositoriesConfig? = null,
    val dependencies: List<BorneoDependency> = emptyList(),
    val kotlin: KotlinConfig? = null,
    val build: BuildConfig? = null,
    val test: TestConfig? = null,
)

data class JavaConfig(
    val release: String? = null,
    val compilerArgs: List<String> = emptyList(),
)

data class RepositoriesConfig(
    val strategy: String = "race",
    val repositories: List<RepositoryEntry> = emptyList(),
)

data class RepositoryEntry(
    val url: String,
    val checksumPolicy: String = "fail",
    val enabled: Boolean = true,
)

data class BorneoDependency(
    val scope: String,
    val coordinates: String? = null,
    val path: String? = null,
    val type: String = "jar",
    val classifier: String? = null,
    val exclusions: List<String> = emptyList(),
)

data class KotlinConfig(
    val version: String? = null,
    val source: String = "src/main/kotlin",
    val testSource: String = "src/test/kotlin",
    val compilerArgs: List<String> = emptyList(),
)

data class BuildConfig(
    val packaging: String = "jar",
    val output: String? = null,
    val shadow: Boolean = false,
    val postBuild: String? = null,
    val manifest: Map<String, String> = emptyMap(),
)

data class TestConfig(
    val source: String = "src/test/java",
    val resources: String = "src/test/resources",
    val jvmArgs: List<String> = emptyList(),
)
