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
package io.ghaylan.validata.processor.integration

import com.tschuchort.compiletesting.KotlinCompilation
import io.ghaylan.validata.processor.support.KspCompileSupport
import org.assertj.core.api.Assertions.assertThat
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Which handler parameters become model attributes, and the code generated for them.
 *
 * @author Ghaylan Saada
 */
@OptIn(ExperimentalCompilerApi::class)
class ModelAttributeProcessorTest {
	
	private fun compile(handlerParameters: String) = KspCompileSupport.compile(
		"""
		package sample

		import io.ghaylan.validata.schema.Validate
		import io.ghaylan.validata.schema.Validatable
		import jakarta.validation.Valid
		import org.springdoc.core.annotations.ParameterObject
		import org.springframework.web.bind.annotation.*

		@Validatable
		data class Filter(@BindParam("user_name") val name: String?)

		data class Unmarked(val name: String?)

		@Validatable(subtypes = [Validatable.Subtype(name = "a", type = AbstractImpl::class)])
		abstract class AbstractFilter { val name: String? = null }

		@Validatable
		class AbstractImpl : AbstractFilter()

		@Validatable(subtypes = [Validatable.Subtype(name = "c", type = Concrete::class)])
		interface PolymorphicFilter

		@Validatable
		data class Concrete(val name: String?) : PolymorphicFilter

		annotation class CurrentUser

		@RestController
		class SearchController {
			@GetMapping("/x")
			@Validate
			fun search($handlerParameters): String = "ok"
		}
		""".trimIndent(),
	)
	
	private fun endpointSource(handlerParameters: String): String {
		val result = compile(handlerParameters)
		assertThat(result.exitCode).`as`(result.messages).isEqualTo(KotlinCompilation.ExitCode.OK)
		return KspCompileSupport.generatedSources(result)
			.first { it.readText().contains("return EndpointSchema(") }
			.readText()
	}
	
	@Test
	@DisplayName("@ModelAttribute and unannotated @Validatable parameters fill the query section")
	fun explicitAndImplicit() {
		for (parameter in listOf(
			"@ModelAttribute filter: Filter",
			"filter: Filter",
			"@Valid filter: Filter",
			"@ParameterObject filter: Filter",
		)) {
			val source = endpointSource(parameter)
			assertThat(source).`as`(parameter)
				.contains("queryParams = ModelAttributeSchemas.queryParams(")
				.contains("own = null")
				.contains("\"@ModelAttribute:filter\" to GeneratedSchemaLookup.requireGeneratedSchema(Filter::class.java)")
				.contains("kind = EndpointArgumentKind.QUERY, name = \"@ModelAttribute:filter\"")
		}
	}
	
	@Test
	@DisplayName("@RequestParam parameters stay alongside the model attribute, without extra path constants")
	fun mixedWithRequestParam() {
		val result = compile("filter: Filter, @RequestParam q: String?")
		assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
		val sources = KspCompileSupport.generatedSourceText(result)
		assertThat(sources).contains("own = ObjectSchema(")
		assertThat(sources).contains("const val Q: String = \"q\"")
		assertThat(sources).doesNotContain("const val FILTER")
		assertThat(sources).contains("bindingName = \"user_name\"")
	}
	
	@Test
	@DisplayName("parameters that belong to other resolvers are ignored")
	fun otherParametersIgnored() {
		for (parameter in listOf(
			"@CurrentUser filter: Filter",
			"filter: Unmarked",
			"filter: AbstractFilter",
			"@ModelAttribute(binding = false) filter: Filter",
		)) {
			assertThat(endpointSource(parameter)).`as`(parameter)
				.contains("queryParams = null")
				.contains("kind = EndpointArgumentKind.OTHER")
		}
	}
	
	@Test
	@DisplayName("explicit @ModelAttribute on an unsupported type fails the build")
	fun unsupportedTypes() {
		for (type in listOf("String", "Unmarked", "List<Filter>", "Map<String, String>", "AbstractFilter", "PolymorphicFilter")) {
			val result = compile("@ModelAttribute filter: $type")
			assertThat(result.exitCode).`as`(type).isNotEqualTo(KotlinCompilation.ExitCode.OK)
			assertThat(result.messages).`as`(type).contains("must be a concrete @Validatable class")
		}
	}
	
	@Test
	@DisplayName("@ModelAttribute cannot be combined with another transport annotation")
	fun dualAnnotation() {
		val result = compile("@ModelAttribute @RequestBody filter: Filter")
		assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
		assertThat(result.messages).contains("cannot be both")
	}
}
