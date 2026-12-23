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
package io.ghaylan.validata.exception

import io.ghaylan.validata.schema.ObjectSchema
import io.ghaylan.validata.schema.PropertySpec
import io.ghaylan.validata.schema.shape.IterableShape
import io.ghaylan.validata.schema.shape.MapShape
import io.ghaylan.validata.schema.shape.ObjectRefShape
import io.ghaylan.validata.schema.shape.TypeShape
import io.ghaylan.validata.schema.spi.GeneratedSchemas

/**
 * Turns the Kotlin constructor failure Spring reports for an absent non-null property into the
 * binding path of that property, e.g. `address.city`.
 *
 * Kotlin names only the class and the parameter, so the path is found in the DTO's generated schema.
 *
 * @author Ghaylan Saada
 */
internal object ConstructorBindingPath {
	
	private val FAILURE = Regex("""Parameter specified as non-null is null: method (.+)\.<init>, parameter (.+)""")
	
	/** Where a class occurs below the DTO; [prefix] is `null` inside a list or map, which has no fixed path. */
	private class Occurrence(
		val schema: ObjectSchema,
		val prefix: String?,
	)
	
	/**
	 * @param dtoType model-attribute class of the handler parameter
	 * @param message object-level binding error message
	 * @return the binding path, or `null` when [message] is something else or the path is ambiguous
	 */
	fun resolve(dtoType: Class<*>, message: String): String? {
		val (className, parameterName) = FAILURE.matchEntire(message)?.destructured ?: return null
		val root = GeneratedSchemas.get(dtoType) ?: return null
		
		val occurrences = ArrayList<Occurrence>()
		collect(root, className, "", HashSet(), occurrences)
		
		val occurrence = occurrences.singleOrNull() ?: return null
		val prefix = occurrence.prefix ?: return null
		val property = occurrence.schema.byDeclaredName[parameterName]
		return prefix + (property?.bindingName ?: parameterName)
	}
	
	private fun collect(
		schema: ObjectSchema,
		className: String,
		prefix: String?,
		ancestors: MutableSet<Class<*>>,
		found: MutableList<Occurrence>,
	) {
		if (schema.type.name == className) found += Occurrence(schema, prefix)
		// A type that contains itself is recorded above, then not walked again.
		if (!ancestors.add(schema.type)) return
		for (property in schema.properties) {
			collect(property.shape, property, className, prefix, ancestors, found)
		}
		ancestors.remove(schema.type)
	}
	
	private fun collect(
		shape: TypeShape,
		property: PropertySpec,
		className: String,
		prefix: String?,
		ancestors: MutableSet<Class<*>>,
		found: MutableList<Occurrence>,
	) {
		when (shape) {
			is ObjectRefShape -> {
				val nested = prefix?.let { "$it${property.bindingName ?: property.declaredName}." }
				collect(shape.ref.value, className, nested, ancestors, found)
			}
			
			is IterableShape -> collect(shape.element, property, className, null, ancestors, found)
			is MapShape -> collect(shape.value, property, className, null, ancestors, found)
			else -> Unit
		}
	}
}
