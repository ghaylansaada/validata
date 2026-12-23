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
package io.ghaylan.validata.openapi.springdoc

import io.ghaylan.validata.schema.ObjectSchema
import io.ghaylan.validata.schema.PropertyPath
import io.ghaylan.validata.schema.PropertySpec
import io.ghaylan.validata.schema.request.EndpointSchema
import io.ghaylan.validata.schema.request.ModelAttributeSchemas
import io.ghaylan.validata.schema.shape.IterableShape
import io.ghaylan.validata.schema.shape.MapShape
import io.ghaylan.validata.schema.shape.ObjectRefShape
import io.ghaylan.validata.schema.shape.ScalarShape
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.oas.annotations.Hidden
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.Parameter
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.method.HandlerMethod
import io.swagger.v3.oas.annotations.Parameter as ParameterAnnotation

/**
 * Documents a `@ModelAttribute` as the query parameters Spring actually binds.
 *
 * springdoc shows such an argument as one object parameter named after it, with Jackson names.
 * This replaces it with one parameter per field (`name`, `address.city`, `items[0].sku`), named
 * as data binding expects. Types and descriptions come from swagger's model resolution.
 *
 * A map of simple values is one `deepObject` parameter (`meta[key]=value`); maps of objects are not listed.
 *
 * @property openapi31 which swagger converter registry to resolve DTO types with
 *
 * @author Ghaylan Saada
 */
internal class ModelAttributeParameters(private val openapi31: Boolean) {
	
	/** A field below the top level, which the caller still has to enrich. */
	class NestedParameter(
		val property: PropertySpec,
		val owner: ObjectSchema,
		val parameter: Parameter,
	)
	
	/**
	 * Rewrites the model-attribute parameters of [operation].
	 *
	 * @return parameters for nested fields; top-level ones match `queryParams` by external name
	 */
	fun expand(
		operation: Operation,
		handlerMethod: HandlerMethod,
		endpoint: EndpointSchema,
	): List<NestedParameter> {
		val query = endpoint.queryParams ?: return emptyList()
		val (models, plain) = endpoint.argumentLayout.withIndex()
			.filter { it.value.name.isNotEmpty() }
			.partition { it.value.name.startsWith(ModelAttributeSchemas.SLOT_PREFIX) }
		if (models.isEmpty()) return emptyList()
		
		val requestParamNames = plain.mapTo(HashSet()) { it.value.name }
		val fields = query.properties.filterNot { it.externalName in requestParamNames }
		val nested = ArrayList<NestedParameter>()
		
		for ((index, slot) in models) {
			val argument = handlerMethod.methodParameters[index]
			val objectName = slot.name.removePrefix(ModelAttributeSchemas.SLOT_PREFIX)
			val annotation = argument.getParameterAnnotation(ModelAttribute::class.java)
			val objectNames = listOfNotNull(objectName, annotation?.value, annotation?.name)
				.filterNot { it.isEmpty() || it in requestParamNames }
			operation.parameters?.removeIf { it.`in` == QUERY && it.name in objectNames }
			val hidden = argument.hasParameterAnnotation(Hidden::class.java) ||
					argument.getParameterAnnotation(ParameterAnnotation::class.java)?.hidden == true
			if (hidden) continue
			
			val resolved = ModelConverters.getInstance(openapi31)
				.resolveAsResolvedSchema(AnnotatedType(argument.parameterType).resolveAsRef(false))
				?: continue
			val root = resolved.schema ?: continue
			Walk(operation, resolved.referencedSchemas.orEmpty(), nested)
				.visit(query, fields, root, Prefix(), depth = 1)
		}
		return nested
	}
	
	/** Path so far, in the binding, declared and Jackson spellings. */
	private class Prefix(
		val binding: String = "",
		val declared: String = "",
		val wire: String = "",
	)
	
	private class Walk(
		private val operation: Operation,
		private val components: Map<String, Schema<*>>,
		private val nested: MutableList<NestedParameter>,
	) {
		
		fun visit(
			owner: ObjectSchema,
			properties: List<PropertySpec>,
			node: Schema<*>,
			prefix: Prefix,
			depth: Int,
		) {
			for (property in properties) {
				val wireName = property.alias ?: property.externalName
				val child = node.properties?.get(wireName)
					?: node.properties?.get(property.declaredName)
					?: continue
				val path = Prefix(
					binding = prefix.binding + property.externalName,
					declared = prefix.declared + property.declaredName,
					wire = prefix.wire + wireName)
				
				when (val shape = property.shape) {
					is ObjectRefShape -> descend(shape, deref(child), path, "", depth)
					is MapShape -> if (shape.value is ScalarShape) {
						addLeaf(owner, property, child, path, depth)
							.style(Parameter.StyleEnum.DEEPOBJECT)
							.explode(true)
					}
					is IterableShape -> {
						val element = shape.element
						if (element is ObjectRefShape) {
							val items = child.items ?: deref(child).items ?: continue
							descend(element, deref(items), path, "[0]", depth)
						}
						else {
							addLeaf(owner, property, child, path, depth)
						}
					}
					else -> addLeaf(owner, property, child, path, depth)
				}
			}
		}
		
		private fun descend(
			shape: ObjectRefShape,
			node: Schema<*>,
			path: Prefix,
			index: String,
			depth: Int,
		) {
			// Depth cap also ends self-referencing types.
			if (depth >= PropertyPath.MAX_REFERENCE_PATH_DEPTH) return
			val schema = shape.ref.value
			visit(
				owner = schema,
				properties = schema.properties,
				node = node,
				prefix = Prefix("${path.binding}$index.", "${path.declared}$index.", "${path.wire}$index."),
				depth = depth + 1)
		}
		
		private fun addLeaf(
			owner: ObjectSchema,
			property: PropertySpec,
			node: Schema<*>,
			path: Prefix,
			depth: Int,
		): Parameter {
			val parameters = operation.parameters
				?: ArrayList<Parameter>().also { operation.parameters = it }
			val spellings = setOf(path.binding, path.wire, path.declared)
			// springdoc may already have flattened the object (e.g. `@ParameterObject`).
			val parameter = parameters.firstOrNull { it.`in` == QUERY && it.name in spellings }
				?: Parameter()
					.`in`(QUERY)
					.description(node.description)
					.schema(inline(node))
					.also { parameters.add(it) }
			parameter.name = path.binding
			if (depth > 1) {
				nested += NestedParameter(property.copy(externalName = path.binding), owner, parameter)
			}
			return parameter
		}
		
		/** Component schemas resolved here may not exist in the document, so references are inlined. */
		private fun inline(node: Schema<*>): Schema<*> {
			val schema = deref(node)
			schema.items?.let { schema.items = deref(it) }
			(schema.additionalProperties as? Schema<*>)?.let { schema.additionalProperties = deref(it) }
			schema.types?.takeIf { it.size > 1 }?.remove("null")
			return schema
		}
		
		private fun deref(node: Schema<*>): Schema<*> {
			val ref = node.`$ref`
				?: (node.oneOf ?: node.anyOf ?: node.allOf)?.firstNotNullOfOrNull { it.`$ref` }
				?: return node
			return components[ref.substringAfterLast('/')] ?: node
		}
	}
	
	private companion object {
		
		const val QUERY = "query"
	}
}
