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

package io.ghaylan.validata.intellij.editor.annotator

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import io.ghaylan.validata.intellij.analysis.modelattribute.ModelAttributeAnalysis
import org.jetbrains.kotlin.psi.KtParameter

/**
 * Underlines `@ModelAttribute` uses that KSP rejects on `@Validate` handlers.
 *
 * Logic lives in [ModelAttributeAnalysis].
 *
 * @author Ghaylan Saada
 */
class ModelAttributeAnnotator: Annotator {
	
	override fun annotate(
		element: PsiElement,
		holder: AnnotationHolder
	) {
		val parameter = element as? KtParameter
			?: return
		val finding = ModelAttributeAnalysis.finding(parameter)
			?: return
		holder.newAnnotation(HighlightSeverity.ERROR, finding.message)
			.range(finding.highlightElement.textRange)
			.create()
	}
}
