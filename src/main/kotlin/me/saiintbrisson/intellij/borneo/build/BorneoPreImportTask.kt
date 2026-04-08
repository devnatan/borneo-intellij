package me.saiintbrisson.intellij.borneo.build

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import java.io.BufferedReader
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class BorneoPreImportTask(
    private val project: Project,
    private val projectPath: String,
    private val executable: String,
    private val command: String = "sync",
) {
    private val exitCodeRef = AtomicReference<Int>(null)
    private val outputLines = mutableListOf<String>()

    fun run(): Int {
        val latch = CountDownLatch(1)

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Borneo ${command.replaceFirstChar { it.uppercase() }}", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                indicator.text = "Borneo: starting build..."

                try {
                    val process = ProcessBuilder(executable, "--format", "json", command)
                        .directory(File(projectPath))
                        .redirectErrorStream(true)
                        .start()

                    processWithIndicator(process.inputStream.bufferedReader(), indicator)

                    val code = process.waitFor()
                    exitCodeRef.set(code)

                    if (code == 0) {
                        indicator.text = "Borneo: build completed"
                        indicator.fraction = 1.0
                    } else {
                        indicator.text = "Borneo: build failed (exit code $code)"
                    }
                } catch (e: Exception) {
                    exitCodeRef.set(-1)
                    indicator.text = "Borneo: ${e.message}"
                } finally {
                    latch.countDown()
                }
            }
        })

        latch.await()
        return exitCodeRef.get() ?: -1
    }

    fun getOutputLines(): List<String> = synchronized(outputLines) { outputLines.toList() }

    private fun processWithIndicator(reader: BufferedReader, indicator: ProgressIndicator) {
        val totalStarted = AtomicInteger(0)
        val totalCompleted = AtomicInteger(0)
        val phaseCounters = mutableMapOf<String, IntArray>() // [started, completed]

        reader.forEachLine { line ->
            synchronized(outputLines) { outputLines.add(line) }

            val event = BorneoEvent.parse(line.trim()) ?: return@forEachLine

            when (event.event) {
                "begin" -> {
                    val key = event.key ?: return@forEachLine
                    val msg = event.msg ?: key
                    totalStarted.incrementAndGet()

                    val phase = phaseOf(key)
                    val counts = phaseCounters.getOrPut(phase) { intArrayOf(0, 0) }
                    counts[0]++

                    if (indicator.isIndeterminate) indicator.isIndeterminate = false
                    indicator.fraction = totalCompleted.get().toDouble() / totalStarted.get().toDouble()
                    indicator.text = "$phase (${counts[1]}/${counts[0]})"
                    indicator.text2 = msg
                }
                "end" -> {
                    val key = event.key ?: return@forEachLine
                    totalCompleted.incrementAndGet()

                    val phase = phaseOf(key)
                    val counts = phaseCounters[phase]
                    if (counts != null) {
                        counts[1]++
                        indicator.fraction = totalCompleted.get().toDouble() / totalStarted.get().toDouble()
                        indicator.text = "$phase (${counts[1]}/${counts[0]})"
                    }
                    indicator.text2 = event.msg ?: ""
                }
                "log" -> {
                    indicator.text = event.msg ?: ""
                    indicator.text2 = ""
                }
                "fatal" -> {
                    indicator.text = "Error: ${event.msg}"
                }
                "update" -> {
                    indicator.text2 = event.msg ?: ""
                }
            }
        }
    }

    private fun phaseOf(key: String): String {
        return when {
            key.startsWith("resolve:") -> "Resolving"
            key.startsWith("dl:") -> "Downloading"
            key == "javac" -> "Compiling Java"
            key == "kotlinc" -> "Compiling Kotlin"
            key == "compile-tests" -> "Compiling tests"
            key == "package" -> "Packaging"
            key == "shadow" -> "Bundling"
            else -> "Processing"
        }
    }
}
