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
import io.ghaylan.validata.schema.PropertySpec
import io.ghaylan.validata.schema.shape.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Flattens `@ModelAttribute` DTO schemas into the query section of an [EndpointSchema].
 *
 * Spring binds a model attribute from individual request parameters, so each DTO field is a query
 * input of its own. The runtime query map holds the bound DTO under its argument-slot name; each
 * flattened reader looks the DTO up there and then reads the field.
 *
 * Error paths follow Spring data binding (`@BindParam`, else the Kotlin property name), not Jackson.
 * The Jackson name stays available to cross-field references through [PropertySpec.alias].
 *
 * Called by generated code once per endpoint. Does not mutate the input schemas.
 *
 * @author Ghaylan Saada
 */
object ModelAttributeSchemas {
	
	/** Prefix of the argument-slot name of a model attribute; the rest is the parameter name. */
	const val SLOT_PREFIX: String = "@ModelAttribute:"
	
	/**
	 * Builds the query section for one endpoint.
	 *
	 * @param endpointId endpoint identifier, used in failure messages
	 * @param own schema of the handler's `@RequestParam` parameters, or `null` when it has none
	 * @param attributes argument-slot name to DTO schema, one per model attribute
	 * @return flat schema over the query map
	 * @throws IllegalStateException when two query inputs of the handler share a name
	 */
	fun queryParams(
		endpointId: String,
		own: ObjectSchema?,
		attributes: List<Pair<String, ObjectSchema>>,
	): ObjectSchema {
		val views = ConcurrentHashMap<ObjectSchema, ObjectSchema>()
		val properties = ArrayList<PropertySpec>(own?.properties.orEmpty())
		
		for ((slotName, schema) in attributes) {
			for (property in bindingView(schema, views).properties) {
				val field = property.read
				properties += property.copy(read = { params ->
					(params as Map<*, *>)[slotName]?.let { field.read(it) }
				})
			}
		}
		
		requireUnique(endpointId, properties.map { it.declaredName })
		requireUnique(endpointId, properties.map { it.externalName })
		return ObjectSchema(type = Map::class.java, properties = properties)
	}
	
	private fun requireUnique(endpointId: String, names: List<String>) {
		val seen = HashSet<String>()
		for (name in names) {
			check(seen.add(name)) {
				"Endpoint '$endpointId' has two query inputs named '$name'. Names must be unique across " +
						"@RequestParam parameters and @ModelAttribute properties of one handler; rename one of them."
			}
		}
	}
	
	/** Copy of [schema] whose external names are the Spring binding names, at every depth. */
	private fun bindingView(
		schema: ObjectSchema,
		views: ConcurrentHashMap<ObjectSchema, ObjectSchema>,
	): ObjectSchema {
		views[schema]?.let { return it }
		val view = ObjectSchema(
			type = schema.type,
			properties = schema.properties.map {
				it.copy(
					externalName = it.bindingName ?: it.declaredName,
					alias = it.externalName,
					shape = bindingShape(it.shape, views))
			},
			subtypes = schema.subtypes.mapValues { bindingView(it.value, views) })
		return views.putIfAbsent(schema, view) ?: view
	}
	
	private fun bindingShape(
		shape: TypeShape,
		views: ConcurrentHashMap<ObjectSchema, ObjectSchema>,
	): TypeShape = when (shape) {
		is ScalarShape, is DynamicShape -> shape
		is IterableShape -> IterableShape(bindingShape(shape.element, views), shape.constraints)
		is MapShape -> MapShape(bindingShape(shape.key, views), bindingShape(shape.value, views), shape.constraints)
		// Lazy keeps self-referencing types finite: the nested view is built on first walk.
		is ObjectRefShape -> ObjectRefShape(lazy { bindingView(shape.ref.value, views) }, shape.constraints)
	}
}
