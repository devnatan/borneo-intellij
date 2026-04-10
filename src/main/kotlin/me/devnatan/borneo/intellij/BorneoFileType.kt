package me.devnatan.borneo.intellij

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.icons.AllIcons
import javax.swing.Icon

// TODO: getDefaultExtension returns "" because borneo.kdl is matched by exact filename rather
//  than extension. Returning an empty string causes some IntelliJ APIs (New File templates,
//  ExtensionFileNameMatcher) to misbehave. Consider returning "kdl" and registering an exact
//  filename matcher instead.
// TODO: Ship a proper Borneo icon instead of the generic AllIcons.FileTypes.Config — the manifest
//  is the plugin's flagship file type and deserves brand recognition.
object BorneoFileType : LanguageFileType(BorneoLanguage) {
    override fun getName(): String = "Borneo"
    override fun getDescription(): String = "Borneo build manifest"
    override fun getDefaultExtension(): String = ""
    override fun getIcon(): Icon = AllIcons.FileTypes.Config
}
