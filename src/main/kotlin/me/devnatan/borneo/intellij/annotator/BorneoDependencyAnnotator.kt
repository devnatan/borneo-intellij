package me.devnatan.borneo.intellij.annotator

import com.intellij.icons.AllIcons
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.editor.markup.EffectType
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.intellij.ui.JBColor
import me.devnatan.borneo.intellij.BorneoConstants
import me.devnatan.borneo.intellij.manifest.LockFileParser
import java.awt.Color
import java.awt.Font
import java.io.File
import javax.swing.Icon
import kotlin.text.iterator

data class DepLineInfo(
    val lineStartOffset: Int,
    val lineEndOffset: Int,
    val textStartOffset: Int,
    val coordinates: String,
    val status: DepStatus,
    val tooltip: String,
)

enum class DepStatus {
    RESOLVED,
    NEEDS_SYNC,
    MISSING_JAR,
    NOT_IN_LOCK,
}

// FIXME: Like BorneoEntryAnnotator, this annotator scans raw text with a regex + manual brace
//  counter. The brace counter doesn't understand strings or comments, so a `{` inside a string
//  literal will throw it off. Rewrite against the KDL AST once available.
// TODO: analyzeDependencies re-parses borneo.lock on every annotation pass. For large lock files
//  this is wasteful — cache the parsed LockFile by (path, modificationStamp) in a project service
//  and invalidate on VFS changes (the BorneoSyncService already watches for them).
class BorneoDependencyAnnotator : ExternalAnnotator<List<DepLineInfo>, List<DepLineInfo>>() {

    override fun collectInformation(file: PsiFile): List<DepLineInfo>? {
        if (file.name != BorneoConstants.MANIFEST_FILE) return null
        val project = file.project
        val projectPath = project.basePath ?: return null
        val text = file.text

        return analyzeDependencies(text, projectPath)
    }

    override fun doAnnotate(collectedInfo: List<DepLineInfo>?): List<DepLineInfo>? {
        return collectedInfo
    }

    override fun apply(file: PsiFile, annotationResult: List<DepLineInfo>?, holder: AnnotationHolder) {
        if (annotationResult == null) return

        for (dep in annotationResult) {
            val icon = when (dep.status) {
                DepStatus.RESOLVED -> AllIcons.RunConfigurations.TestPassed
                DepStatus.NEEDS_SYNC -> AllIcons.Actions.Refresh
                DepStatus.MISSING_JAR -> AllIcons.Actions.Download
                DepStatus.NOT_IN_LOCK -> AllIcons.General.Warning
            }
            val severity = when (dep.status) {
                DepStatus.RESOLVED -> HighlightSeverity.INFORMATION
                DepStatus.NEEDS_SYNC -> HighlightSeverity.INFORMATION
                DepStatus.MISSING_JAR -> HighlightSeverity.INFORMATION
                DepStatus.NOT_IN_LOCK -> HighlightSeverity.INFORMATION
            }

            // TODO: Colors are hardcoded and won't adapt to user themes (Darcula variants, high
            //  contrast, etc). Define TextAttributesKey entries in a BorneoColorSettingsPage and
            //  resolve via EditorColorsManager so they respect the active color scheme.
            val textAttrs = when (dep.status) {
                DepStatus.RESOLVED -> null
                DepStatus.NEEDS_SYNC -> TextAttributes(
                    null, null,
                    JBColor(Color(0x99, 0x99, 0x99), Color(0x70, 0x70, 0x70)),
                    EffectType.WAVE_UNDERSCORE, Font.PLAIN
                )
                DepStatus.MISSING_JAR -> null
                DepStatus.NOT_IN_LOCK -> TextAttributes(
                    null, null,
                    JBColor(Color(0xCC, 0xB3, 0x4D), Color(0x99, 0x8A, 0x3D)),
                    EffectType.WAVE_UNDERSCORE, Font.PLAIN
                )
            }

            // Gutter icon on the full line
            holder.newAnnotation(severity, dep.tooltip)
                .range(TextRange(dep.lineStartOffset, dep.lineEndOffset))
                .gutterIconRenderer(DepGutterIcon(icon, dep.tooltip, dep.coordinates))
                .create()

            // Wave effect only on the text portion (no leading whitespace)
            if (textAttrs != null && dep.textStartOffset < dep.lineEndOffset) {
                holder.newAnnotation(HighlightSeverity.INFORMATION, dep.tooltip)
                    .range(TextRange(dep.textStartOffset, dep.lineEndOffset))
                    .enforcedTextAttributes(textAttrs)
                    .create()
            }
        }
    }

    private fun analyzeDependencies(text: String, projectPath: String): List<DepLineInfo> {
        val result = mutableListOf<DepLineInfo>()

        // Parse lock file for resolved artifacts (coordinates -> scope)
        val lockFile = LockFileParser.parseFile(File(projectPath, BorneoConstants.LOCK_FILE))
        val lockScopes = lockFile?.artifacts?.associate { it.coordinates to it.scope } ?: emptyMap()
        val cacheDir = File(projectPath, BorneoConstants.LIBRARIES_DIR)

        // Find dependency lines in the text
        val lines = text.lines()
        var offset = 0
        var inDependencies = false
        var braceDepth = 0

        for (line in lines) {
            val lineStart = offset
            val lineEnd = offset + line.length
            val trimmed = line.trim()

            if (trimmed.startsWith("dependencies")) {
                inDependencies = true
            }

            if (inDependencies) {
                for (ch in trimmed) {
                    if (ch == '{') braceDepth++
                    if (ch == '}') braceDepth--
                }
                if (braceDepth <= 0 && inDependencies && trimmed.contains("}")) {
                    inDependencies = false
                }

                // Match dependency lines like: compile "group:artifact:version"
                val depMatch = DEP_PATTERN.find(trimmed)
                if (depMatch != null) {
                    val manifestScope = depMatch.groupValues[1]
                    val coords = depMatch.groupValues[2]
                    val parts = coords.split(":")
                    if (parts.size >= 3) {
                        val (groupId, artifactId, version) = parts
                        val jarName = "$groupId-$artifactId-$version.jar"
                        val jarExists = File(cacheDir, jarName).exists()
                        val lockScope = lockScopes[coords]

                        val status = when {
                            lockScope == null -> DepStatus.NOT_IN_LOCK
                            !jarExists -> DepStatus.MISSING_JAR
                            lockScope != manifestScope -> DepStatus.NEEDS_SYNC
                            else -> DepStatus.RESOLVED
                        }
                        val tooltip = when (status) {
                            DepStatus.RESOLVED -> "$coords — resolved"
                            DepStatus.NEEDS_SYNC -> "$coords — scope changed ($lockScope → $manifestScope), sync needed"
                            DepStatus.MISSING_JAR -> "$coords — in lock file but JAR missing, run sync"
                            DepStatus.NOT_IN_LOCK -> "$coords — not resolved, run sync"
                        }

                        val leadingSpaces = line.length - line.trimStart().length
                        result.add(DepLineInfo(lineStart, lineEnd, lineStart + leadingSpaces, coords, status, tooltip))
                    }
                }
            }

            offset = lineEnd + 1 // +1 for \n
        }

        return result
    }

    companion object {
        private val DEP_PATTERN = Regex("""^\s*(compile|runtime|provided|processor|test)\s+"([^"]+)"""")
    }
}

private class DepGutterIcon(
    private val icon: Icon,
    private val tooltipText: String,
    private val coordinates: String,
) : GutterIconRenderer() {

    override fun getIcon(): Icon = icon

    override fun getTooltipText(): String = tooltipText

    // TODO: Click action is a no-op placeholder. Intended behavior: for RESOLVED open the
    //  Maven Central page for the coordinates; for NEEDS_SYNC / MISSING_JAR / NOT_IN_LOCK trigger
    //  BorneoSyncService.sync() for the containing project.
    override fun getClickAction(): AnAction = object : AnAction() {
        override fun actionPerformed(e: AnActionEvent) {
        }
    }

    override fun equals(other: Any?): Boolean =
        other is DepGutterIcon && other.coordinates == coordinates

    override fun hashCode(): Int = coordinates.hashCode()
}
