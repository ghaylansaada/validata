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
package io.ghaylan.validata.samples.user

import com.fasterxml.jackson.annotation.JsonProperty
import io.ghaylan.validata.constraint.annotation.Min
import io.ghaylan.validata.constraint.annotation.Required
import io.ghaylan.validata.constraint.annotation.Size
import io.ghaylan.validata.schema.Validatable
import org.springframework.web.bind.annotation.BindParam

/**
 * Sample `@ModelAttribute` DTO: each property is a query parameter.
 *
 * Spring binds by property name or [BindParam]; [JsonProperty] does not apply to query strings.
 *
 * @property name Required search text, 2–40 characters
 * @property minAge Query parameter `min_age`, at least 18
 * @property nickname Query parameter `nickname` even though its JSON name differs
 * @property address Nested parameters such as `address.city`
 * @property labels Map parameters such as `labels[team]=core`
 *
 * @author Ghaylan Saada
 */
@Validatable
data class UserSearchFilter(
	@Required
	@Size(min = 2, max = 40)
	val name: String? = null,
	
	@BindParam("min_age")
	@Min("18")
	val minAge: Int? = null,
	
	@JsonProperty("nick_name")
	@Size(max = 20)
	val nickname: String? = null,
	
	val address: AddressSearch? = null,
	
	val labels: Map<String, @Size(max = 30) String>? = null,
)

/**
 * Nested part of [UserSearchFilter].
 *
 * @property city At least 2 characters
 *
 * @author Ghaylan Saada
 */
@Validatable
data class AddressSearch(
	@Size(min = 2)
	val city: String? = null,
)
