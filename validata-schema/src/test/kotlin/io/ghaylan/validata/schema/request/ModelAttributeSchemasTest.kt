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
package io.ghaylan.validata.schema.request

import io.ghaylan.validata.schema.ObjectSchema
import io.ghaylan.validata.schema.PropertyPath
import io.ghaylan.validata.schema.PropertySpec
import io.ghaylan.validata.schema.shape.ObjectRefShape
import io.ghaylan.validata.schema.shape.ScalarKind
import io.ghaylan.validata.schema.shape.ScalarShape
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalStateException
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Flattening of `@ModelAttribute` schemas into the query section.
 *
 * @author Ghaylan Saada
 */
class ModelAttributeSchemasTest {
	
	private class Node(val userName: String, val next: Node? = null)
	
	private val node: ObjectSchema by lazy {
		ObjectSchema(
			type = Node::class.java,
			properties = listOf(
				PropertySpec(
					declaredName = "userName",
					externalName = "user_name",
					shape = ScalarShape(ScalarKind.STRING),
					read = { (it as Node).userName }),
				PropertySpec(
					declaredName = "next",
					externalName = "next_node",
					shape = ObjectRefShape(lazy { node }),
					read = { (it as Node).next },
					bindingName = "after")))
	}
	
	private fun flatten(vararg slots: String) = ModelAttributeSchemas.queryParams(
		endpointId = "C#x()",
		own = null,
		attributes = slots.map { it to node })
	
	@Test
	@DisplayName("uses binding names and reads each field through the bound object")
	fun bindingNamesAndReaders() {
		val query = flatten("slot")
		assertThat(query.properties.map { it.externalName }).containsExactly("userName", "after")
		assertThat(query.properties.first().read.read(mapOf("slot" to Node("ann")))).isEqualTo("ann")
		assertThat(query.properties.first().read.read(emptyMap<String, Any?>())).isNull()
	}
	
	@Test
	@DisplayName("references written with Jackson names still resolve")
	fun jacksonNamesResolve() {
		val query = flatten("slot")
		assertThat(PropertyPath.findProperty(query, "user_name")?.declaredName).isEqualTo("userName")
	}
	
	@Test
	@DisplayName("self-referencing types are renamed lazily at every depth")
	fun recursiveType() {
		val after = flatten("slot").byExternalName.getValue("after")
		val child = (after.shape as ObjectRefShape).ref.value
		assertThat(child.byExternalName.keys).containsExactly("userName", "after")
		assertThat((child.byExternalName.getValue("after").shape as ObjectRefShape).ref.value).isSameAs(child)
		assertThat(node.byExternalName.keys).containsExactly("user_name", "next_node")
	}
	
	@Test
	@DisplayName("two query inputs with one name are rejected")
	fun duplicateNames() {
		assertThatIllegalStateException()
			.isThrownBy { flatten("first", "second") }
			.withMessageContaining("two query inputs named 'userName'")
			.withMessageContaining("C#x()")
	}
}
