package me.saiintbrisson.intellij.borneo

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.icons.AllIcons
import javax.swing.Icon

object BorneoFileType : LanguageFileType(BorneoLanguage) {
    override fun getName(): String = "Borneo"
    override fun getDescription(): String = "Borneo build manifest"
    override fun getDefaultExtension(): String = ""
    override fun getIcon(): Icon = AllIcons.FileTypes.Config
}
