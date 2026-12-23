/*
 * Copyright 2026 Ghaylan Saada
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.ghaylan.validata.intellij.analysis.modelattribute

import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiModifier
import io.ghaylan.validata.intellij.contract.PropertyRefLibraryFqns
import io.ghaylan.validata.intellij.contract.SpringWebFqns
import io.ghaylan.validata.intellij.discovery.propertyref.PropertyRefAttributeDiscovery
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject

/**
 * IntelliJ twin of the processor's `@ModelAttribute` checks on `@Validate` handlers.
 *
 * **What.** An explicit `@ModelAttribute` must not be combined with another transport annotation,
 * and its type must be a concrete `@Validatable` class.
 *
 * **Not.** An unresolved type is not reported; KSP stays authoritative.
 *
 * @author Ghaylan Saada
 */
internal object ModelAttributeAnalysis {
	
	/**
	 * @property message user-facing error text (wording kept close to KSP diagnostics)
	 * @property highlightElement the `@ModelAttribute` entry
	 */
	data class Finding(
		val message: String,
		val highlightElement: PsiElement,
	)
	
	/** The problem with [parameter], or `null` when KSP would accept it. */
	fun finding(parameter: KtParameter): Finding? {
		val attribute = parameter.annotationEntries.firstOrNull { it.matches(SpringWebFqns.MODEL_ATTRIBUTE) }
			?: return null
		val function = parameter.ownerFunction as? KtNamedFunction ?: return null
		if (!isValidated(function) || bindingDisabled(attribute)) return null
		
		val name = parameter.name ?: return null
		val transports = SpringWebFqns.TRANSPORTS.filter { transport ->
			parameter.annotationEntries.any { it.matches(transport) }
		}
		if (transports.isNotEmpty()) {
			val others = transports.joinToString(" and ") { "@${it.substringAfterLast('.')}" }
			return Finding(
				message = "Parameter '$name' cannot be both @ModelAttribute and $others. Use a single transport annotation.",
				highlightElement = attribute)
		}
		
		if (isConcreteValidatable(parameter.typeReference) != false) return null
		return Finding(
			message = "@ModelAttribute parameter '$name' must be a concrete @Validatable class " +
					"(not a scalar, collection, map, interface, abstract or sealed type).",
			highlightElement = attribute)
	}
	
	/** Method-level `@Validate`, or class-level `@Validate` on a mapped function. */
	private fun isValidated(function: KtNamedFunction): Boolean {
		if (function.annotationEntries.any { it.matches(PropertyRefLibraryFqns.VALIDATE) }) return true
		val owner = function.containingClassOrObject ?: return false
		return owner.annotationEntries.any { it.matches(PropertyRefLibraryFqns.VALIDATE) } &&
				function.annotationEntries.any { entry -> SpringWebFqns.MAPPINGS.any { entry.matches(it) } }
	}
	
	private fun bindingDisabled(attribute: KtAnnotationEntry): Boolean =
		attribute.valueArguments.any {
			it.getArgumentName()?.asName?.asString() == "binding" && it.getArgumentExpression()?.text == "false"
		}
	
	/** `null` when the type cannot be resolved. */
	private fun isConcreteValidatable(reference: KtTypeReference?): Boolean? {
		var type = reference?.typeElement
		while (type is KtNullableType) type = type.innerType
		return when (val declaration = (type as? KtUserType)?.referenceExpression?.mainReference?.resolve()) {
			null -> null
			is KtTypeAlias -> isConcreteValidatable(declaration.getTypeReference())
			is KtClass -> !declaration.isInterface() && !declaration.isEnum() && !declaration.isAnnotation() &&
					!declaration.hasModifier(KtTokens.ABSTRACT_KEYWORD) &&
					!declaration.hasModifier(KtTokens.SEALED_KEYWORD) &&
					declaration.annotationEntries.any { it.matches(PropertyRefLibraryFqns.VALIDATABLE) }
			
			is PsiClass -> !declaration.isInterface && !declaration.hasModifierProperty(PsiModifier.ABSTRACT) &&
					declaration.hasAnnotation(PropertyRefLibraryFqns.VALIDATABLE)
			
			else -> false
		}
	}
	
	/** Resolved FQCN match, falling back to the short name when the annotation is unresolved. */
	private fun KtAnnotationEntry.matches(fqName: String): Boolean {
		if (shortName?.asString() != fqName.substringAfterLast('.')) return false
		val resolved = PropertyRefAttributeDiscovery.resolveAnnotationDeclaration(this)
		val actual = resolved?.let { PropertyRefAttributeDiscovery.annotationFqName(it) }
		return actual == null || actual == fqName
	}
}
