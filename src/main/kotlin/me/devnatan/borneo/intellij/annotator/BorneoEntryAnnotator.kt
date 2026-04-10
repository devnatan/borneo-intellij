package me.devnatan.borneo.intellij.annotator

import com.intellij.execution.Executor
import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.icons.AllIcons
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import me.devnatan.borneo.intellij.BorneoConstants
import me.devnatan.borneo.intellij.run.BorneoRunConfiguration
import me.devnatan.borneo.intellij.run.BorneoRunConfigurationType
import javax.swing.Icon

internal data class EntryLineInfo(
    val lineStartOffset: Int,
    val lineEndOffset: Int,
    val entryClass: String,
)

// FIXME: This annotator walks the file as plain text and regex-matches lines. Once the KDL PSI
//  is implemented (see BorneoParserDefinition), switch to walking KdlNodes — the current approach
//  silently fails on entries inside comments, multi-line strings, or with unusual whitespace.
internal class BorneoEntryAnnotator : ExternalAnnotator<EntryLineInfo?, EntryLineInfo?>() {

    override fun collectInformation(file: PsiFile): EntryLineInfo? {
        if (file.name != BorneoConstants.MANIFEST_FILE) return null
        val text = file.text
        val lines = text.lines()
        var offset = 0

        for (line in lines) {
            val lineStart = offset
            val lineEnd = offset + line.length
            val match = ENTRY_PATTERN.find(line.trim())
            if (match != null) {
                return EntryLineInfo(lineStart, lineEnd, match.groupValues[1])
            }
            offset = lineEnd + 1
        }
        return null
    }

    override fun doAnnotate(collectedInfo: EntryLineInfo?): EntryLineInfo? = collectedInfo

    override fun apply(file: PsiFile, annotationResult: EntryLineInfo?, holder: AnnotationHolder) {
        val entry = annotationResult ?: return

        holder.newAnnotation(HighlightSeverity.INFORMATION, "Run ${entry.entryClass}")
            .range(TextRange(entry.lineStartOffset, entry.lineEndOffset))
            .gutterIconRenderer(EntryRunGutterIcon(entry.entryClass))
            .create()
    }

    companion object {
        private val ENTRY_PATTERN = Regex("""^entry\s+"([^"]+)"""")
    }
}

private class EntryRunGutterIcon(
    private val entryClass: String,
) : GutterIconRenderer() {

    override fun getIcon(): Icon = AllIcons.RunConfigurations.TestState.Run

    override fun getTooltipText(): String = "Run '$entryClass'"

    override fun getAlignment(): Alignment = Alignment.CENTER

    override fun isNavigateAction(): Boolean = true

    override fun getClickAction(): AnAction = createRunAction("Run '$entryClass'", DefaultRunExecutor.getRunExecutorInstance())

    override fun getPopupMenuActions(): ActionGroup {
        return DefaultActionGroup(
            createRunAction("Run '$entryClass'", DefaultRunExecutor.getRunExecutorInstance()),
            createRunAction("Debug '$entryClass'", DefaultDebugExecutor.getDebugExecutorInstance()),
        )
    }

    private fun createRunAction(text: String, executor: Executor): AnAction {
        return object : AnAction(text, null, executor.icon) {
            override fun actionPerformed(e: AnActionEvent) {
                val project = e.project ?: return
                val settings = getOrCreateRunSettings(project)
                ProgramRunnerUtil.executeConfiguration(settings, executor)
            }
        }
    }

    private fun getOrCreateRunSettings(project: Project): RunnerAndConfigurationSettings {
        val runManager = RunManager.getInstance(project)
        val configType = BorneoRunConfigurationType.getInstance()

        val existing = runManager.allSettings.find {
            it.type == configType && (it.configuration as? BorneoRunConfiguration)?.command == "run"
        }

        if (existing != null) return existing

        val settings = runManager.createConfiguration("Borneo Run", configType.runFactory)
        (settings.configuration as? BorneoRunConfiguration)?.workingDirectory = project.basePath ?: ""
        runManager.addConfiguration(settings)
        runManager.selectedConfiguration = settings
        return settings
    }

    override fun equals(other: Any?): Boolean =
        other is EntryRunGutterIcon && other.entryClass == entryClass

    override fun hashCode(): Int = entryClass.hashCode()
}
