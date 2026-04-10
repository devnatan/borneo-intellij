package me.devnatan.borneo.intellij

import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.lexer.EmptyLexer
import com.intellij.lexer.Lexer
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

// FIXME: This is a stub ParserDefinition — it uses EmptyLexer, consumes the whole file in a
//  single marker, and throws in createElement. As a result borneo.kdl has no syntax highlighting,
//  structure view, brace matching, or completion. The principal feature described in CLAUDE.md
//  (KDL completion for nodes/props/coordinates) requires a real lexer + parser feeding proper
//  PsiElements. Hook KdlParser (me.devnatan.borneo.intellij.kdl) into a PsiBuilder or generate
//  a Grammar-Kit grammar.
class BorneoParserDefinition : ParserDefinition {

    companion object {
        val FILE = IFileElementType(BorneoLanguage)
    }

    override fun createLexer(project: Project?): Lexer = EmptyLexer()

    override fun createParser(project: Project?): PsiParser = PsiParser { root, builder ->
        val marker = builder.mark()
        while (!builder.eof()) {
            builder.advanceLexer()
        }
        marker.done(root)
        builder.treeBuilt
    }

    override fun getFileNodeType(): IFileElementType = FILE

    override fun getCommentTokens(): TokenSet = TokenSet.EMPTY

    override fun getStringLiteralElements(): TokenSet = TokenSet.EMPTY

    override fun createElement(node: ASTNode): PsiElement =
        throw UnsupportedOperationException("Not needed")

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        object : PsiFileBase(viewProvider, BorneoLanguage) {
            override fun getFileType(): FileType = BorneoFileType
        }
}
