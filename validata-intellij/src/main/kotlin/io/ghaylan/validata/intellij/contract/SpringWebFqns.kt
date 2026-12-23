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

package io.ghaylan.validata.intellij.contract

/**
 * Fully-qualified names of Spring Web annotations the plugin reads on the **user project** classpath.
 *
 * Keep aligned with processor `ProcessorFqns`.
 *
 * @author Ghaylan Saada
 */
internal object SpringWebFqns {
	
	private const val BIND = "org.springframework.web.bind.annotation"
	
	/** FQCN of `@ModelAttribute`. */
	const val MODEL_ATTRIBUTE: String = "$BIND.ModelAttribute"
	
	/** Annotations that bind a handler parameter from one part of the request. */
	val TRANSPORTS: List<String> = listOf(
		"$BIND.RequestBody",
		"$BIND.RequestParam",
		"$BIND.RequestHeader",
		"$BIND.PathVariable")
	
	/** Request-mapping annotations; class-level `@Validate` covers only functions that carry one. */
	val MAPPINGS: List<String> = listOf(
		"$BIND.RequestMapping",
		"$BIND.GetMapping",
		"$BIND.PostMapping",
		"$BIND.PutMapping",
		"$BIND.DeleteMapping",
		"$BIND.PatchMapping")
}
