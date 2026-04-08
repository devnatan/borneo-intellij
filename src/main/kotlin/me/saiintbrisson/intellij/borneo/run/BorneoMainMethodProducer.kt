package me.saiintbrisson.intellij.borneo.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiModifier
import com.intellij.psi.util.PsiTreeUtil
import me.saiintbrisson.intellij.borneo.settings.BorneoSettings

/**
 * Produces "Borneo Run" configurations from Java main methods
 * and Kotlin main functions (via light classes).
 */
class BorneoMainMethodProducer : LazyRunConfigurationProducer<BorneoRunConfiguration>() {

    override fun getConfigurationFactory(): ConfigurationFactory =
        BorneoRunConfigurationType.getInstance().runFactory

    override fun isConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext
    ): Boolean {
        if (configuration.command != "run") return false
        if (!isBorneoProject(context)) return false
        return findMainMethod(context) != null
    }

    override fun setupConfigurationFromContext(
        configuration: BorneoRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>
    ): Boolean {
        if (!isBorneoProject(context)) return false
        val mainElement = findMainMethod(context) ?: return false

        configuration.command = "run"
        configuration.name = "Borneo Run"
        configuration.workingDirectory = context.project.basePath ?: return false
        sourceElement.set(mainElement)
        return true
    }

    private fun findMainMethod(context: ConfigurationContext): PsiElement? {
        val element = context.psiLocation ?: return null

        // Try Java PsiMethod (also covers Kotlin light classes)
        val method = PsiTreeUtil.getParentOfType(element, PsiMethod::class.java, false)
        if (method != null && isJavaMainMethod(method)) {
            return method.nameIdentifier ?: method
        }

        // Try finding main in enclosing class (for clicking inside the class body)
        val containingClass = PsiTreeUtil.getParentOfType(element, com.intellij.psi.PsiClass::class.java)
        if (containingClass != null) {
            val main = containingClass.methods.firstOrNull { isJavaMainMethod(it) }
            if (main != null) return main.nameIdentifier ?: main
        }

        // Try Kotlin top-level main via reflection (avoids hard dependency on Kotlin plugin)
        return findKotlinMainFunction(element)
    }

    private fun isJavaMainMethod(method: PsiMethod): Boolean {
        if (method.name != "main") return false
        if (!method.hasModifierProperty(PsiModifier.STATIC)) return false
        if (!method.hasModifierProperty(PsiModifier.PUBLIC)) return false
        val params = method.parameterList.parameters
        if (params.size != 1) return false
        val paramType = params[0].type.canonicalText
        return paramType == "java.lang.String[]" || paramType == "String[]"
    }

    private fun findKotlinMainFunction(element: PsiElement): PsiElement? {
        return try {
            val ktFunctionClass = Class.forName("org.jetbrains.kotlin.psi.KtNamedFunction")

            // Walk up to find a KtNamedFunction
            var current: PsiElement? = element
            var ktFunction: PsiElement? = null
            while (current != null) {
                if (ktFunctionClass.isInstance(current)) {
                    ktFunction = current
                    break
                }
                current = current.parent
            }
            if (ktFunction == null) return null

            val getName = ktFunctionClass.getMethod("getName")
            val name = getName.invoke(ktFunction) as? String ?: return null
            if (name != "main") return null

            // Check it's a top-level function (parent is KtFile)
            val parent = ktFunction.parent
            val ktFileClass = Class.forName("org.jetbrains.kotlin.psi.KtFile")
            if (!ktFileClass.isInstance(parent)) return null

            ktFunction
        } catch (_: Exception) {
            null
        }
    }

    private fun isBorneoProject(context: ConfigurationContext): Boolean {
        val settings = context.project.getService(BorneoSettings::class.java)
        return settings.linkedProjectsSettings.isNotEmpty()
    }
}
