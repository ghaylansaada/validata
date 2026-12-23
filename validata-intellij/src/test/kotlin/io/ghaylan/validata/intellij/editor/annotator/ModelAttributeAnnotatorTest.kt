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

import io.ghaylan.validata.intellij.support.ValidataLightPlatformTestCase
import org.junit.jupiter.api.DisplayName

/**
 * IDE diagnostics for `@ModelAttribute` on `@Validate` handlers.
 *
 * @author Ghaylan Saada
 */
class ModelAttributeAnnotatorTest: ValidataLightPlatformTestCase() {
	
	@DisplayName("a concrete @Validatable model attribute has no error")
	fun testConcreteValidatableIsAccepted() {
		assertNoModelAttributeError(
			"""
			@Validate
			fun search(@ModelAttribute filter: Filter?) = Unit
			""")
	}
	
	@DisplayName("handlers without @Validate are left alone")
	fun testUnvalidatedHandlerIsIgnored() {
		assertNoModelAttributeError(
			"""
			fun search(@ModelAttribute filter: Unmarked) = Unit
			""")
	}
	
	@DisplayName("binding = false opts out")
	fun testBindingDisabledIsIgnored() {
		assertNoModelAttributeError(
			"""
			@Validate
			fun search(@ModelAttribute(binding = false) filter: Unmarked) = Unit
			""")
	}
	
	@DisplayName("a type without @Validatable is an error")
	fun testUnmarkedTypeIsError() {
		assertModelAttributeError(
			"""
			@Validate
			fun search(@ModelAttribute filter: Unmarked) = Unit
			""",
			"concrete @Validatable class")
	}
	
	@DisplayName("an abstract @Validatable type is an error")
	fun testAbstractTypeIsError() {
		assertModelAttributeError(
			"""
			@Validate
			fun search(@ModelAttribute filter: Base) = Unit
			""",
			"concrete @Validatable class")
	}
	
	@DisplayName("combining with another transport annotation is an error")
	fun testSecondTransportIsError() {
		assertModelAttributeError(
			"""
			@Validate
			fun search(@ModelAttribute @RequestParam filter: Filter) = Unit
			""",
			"cannot be both @ModelAttribute and @RequestParam")
	}
	
	@DisplayName("class-level @Validate covers mapped functions")
	fun testClassLevelValidateCoversMappedFunctions() {
		assertModelAttributeError(
			"""
			@Validate
			class Controller {
			  @GetMapping
			  fun search(@ModelAttribute filter: Unmarked) = Unit
			}
			""",
			"concrete @Validatable class")
	}
	
	private fun assertNoModelAttributeError(handler: String) {
		val descriptions = highlight(handler)
		assertTrue("unexpected error: $descriptions", descriptions.none { it.contains("@ModelAttribute") })
	}
	
	private fun assertModelAttributeError(handler: String, message: String) {
		val descriptions = highlight(handler)
		assertTrue("expected '$message', got: $descriptions", descriptions.any { it.contains(message) })
	}
	
	private fun highlight(handler: String): List<String> {
		addLibraryMarkers()
		myFixture.addFileToProject(
			"org/springframework/web/bind/annotation/Stubs.kt",
			"""
			package org.springframework.web.bind.annotation
			annotation class ModelAttribute(val value: String = "", val binding: Boolean = true)
			annotation class RequestParam
			annotation class GetMapping
			""".trimIndent())
		myFixture.addFileToProject(
			"io/ghaylan/validata/schema/Validate.kt",
			"""
			package io.ghaylan.validata.schema
			annotation class Validate
			""".trimIndent())
		myFixture.configureByText(
			"Handler.kt",
			"""
			package test.model
			import io.ghaylan.validata.schema.Validatable
			import io.ghaylan.validata.schema.Validate
			import org.springframework.web.bind.annotation.*

			@Validatable
			data class Filter(val name: String?)
			data class Unmarked(val name: String?)
			@Validatable
			abstract class Base
			""".trimIndent() + "\n" + handler.trimIndent())
		return myFixture.doHighlighting().mapNotNull { it.description }
	}
}
