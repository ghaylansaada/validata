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
package io.ghaylan.validata.web.fixture.dto

import com.fasterxml.jackson.annotation.JsonProperty
import io.ghaylan.validata.constraint.annotation.Compare
import io.ghaylan.validata.constraint.annotation.Min
import io.ghaylan.validata.constraint.annotation.Required
import io.ghaylan.validata.constraint.annotation.Size
import io.ghaylan.validata.schema.Validatable
import org.springframework.web.bind.annotation.BindParam

/** `@ModelAttribute` payload covering binding names, nesting, lists and cross-field refs. */
@Validatable
data class UserFilter(
	@Required
	@Size(min = 3)
	val name: String? = null,
	@BindParam("user_age")
	@Min("18")
	val age: Int? = null,
	@JsonProperty("new_secret")
	val secret: String? = null,
	// Refers to the Jackson wire name, as a generated `Type_` constant would.
	@Compare(ref = "new_secret", operation = Compare.Operation.EQ)
	val confirmSecret: String? = null,
	val address: AddressFilter? = null,
	val tags: List<@Size(min = 2) String>? = null,
	val items: List<ItemFilter>? = null,
	val meta: Map<String, @Size(min = 2) String>? = null,
)

@Validatable
data class AddressFilter(
	@Size(min = 2)
	val city: String? = null,
)

@Validatable
data class ItemFilter(
	@Size(min = 3)
	val sku: String? = null,
)

/** Non-null property without a default: absence is a binding failure. */
@Validatable
data class StrictFilter(
	val limit: Int,
	val label: String,
	@BindParam("sort_by")
	val sortBy: String = "name",
	val owner: StrictOwner? = null,
	val members: List<StrictMember>? = null,
)

@Validatable
data class StrictOwner(
	@BindParam("owner_id")
	val id: String,
	val note: String? = null,
)

@Validatable
data class StrictMember(
	val login: String,
	val note: String? = null,
)
