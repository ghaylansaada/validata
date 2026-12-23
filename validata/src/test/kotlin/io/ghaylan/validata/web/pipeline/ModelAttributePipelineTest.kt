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
package io.ghaylan.validata.web.pipeline

import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

class ModelAttributePipelineTest: PipelineIntegrationTest() {
	
	@Test
	@DisplayName("valid input reaches the handler")
	fun validInput() {
		mockMvc.get("/api/model/explicit") {
			param("name", "kotlin")
			param("user_age", "30")
			param("secret", "abc")
			param("confirmSecret", "abc")
			param("address.city", "Paris")
			param("tags", "aa", "bb")
			param("items[0].sku", "abc")
		}
			.andExpect {
				status { isOk() }
				content { string("explicit kotlin") }
			}
	}
	
	@Test
	@DisplayName("violations are reported under the Spring binding names, at every depth")
	fun violationsUseBindingNames() {
		mockMvc.get("/api/model/explicit") {
			param("name", "ab")
			param("user_age", "3")
			param("secret", "abc")
			param("confirmSecret", "xyz")
			param("address.city", "P")
			param("tags", "aa", "b")
			param("items[0].sku", "a")
			param("meta[color]", "r")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'name')].code") { value("TEXT_TOO_SHORT") }
				jsonPath("$[?(@.path == 'user_age')]") { isNotEmpty() }
				jsonPath("$[?(@.path == 'confirmSecret')]") { isNotEmpty() }
				jsonPath("$[?(@.path == 'address.city')].code") { value("TEXT_TOO_SHORT") }
				jsonPath("$[?(@.path == 'tags[1]')].code") { value("TEXT_TOO_SHORT") }
				jsonPath("$[?(@.path == 'items[0].sku')].code") { value("TEXT_TOO_SHORT") }
				jsonPath("$[?(@.path == 'meta[color]')].code") { value("TEXT_TOO_SHORT") }
			}
	}
	
	@Test
	@DisplayName("an unannotated @Validatable parameter is validated next to a @RequestParam")
	fun implicitModelAttribute() {
		mockMvc.get("/api/model/implicit") {
			param("q", "a")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'name')].code") { value("VALUE_MISSING") }
				jsonPath("$[?(@.path == 'q')].code") { value("TEXT_TOO_SHORT") }
			}
	}
	
	@Test
	@DisplayName("form-encoded bodies bind and validate the same way")
	fun formPost() {
		mockMvc.post("/api/model/form") {
			contentType = MediaType.APPLICATION_FORM_URLENCODED
			param("name", "ab")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'name')].code") { value("TEXT_TOO_SHORT") }
			}
	}
	
	@Test
	@DisplayName("an unconvertible value becomes VALUE_TYPE_MISMATCH")
	fun typeMismatch() {
		mockMvc.get("/api/model/explicit") {
			param("name", "kotlin")
			param("user_age", "abc")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'user_age')].code") { value("VALUE_TYPE_MISMATCH") }
				jsonPath("$[?(@.path == 'user_age')].location") { value("QUERY") }
			}
	}
	
	@Test
	@DisplayName("absent non-null properties become VALUE_MISSING")
	fun missingNonNull() {
		mockMvc.get("/api/model/strict") {
			param("label", "a")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'limit')].code") { value("VALUE_MISSING") }
				jsonPath("$[?(@.path == 'limit')].location") { value("QUERY") }
			}
		mockMvc.get("/api/model/strict") {
			param("limit", "1")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'label')].code") { value("VALUE_MISSING") }
			}
	}
	
	@Test
	@DisplayName("an absent non-null property of a nested object is reported under its binding path")
	fun missingNestedNonNull() {
		mockMvc.get("/api/model/strict") {
			param("limit", "1")
			param("label", "a")
			param("owner.note", "x")
		}
			.andExpect {
				status { isBadRequest() }
				jsonPath("$[?(@.path == 'owner.owner_id')].code") { value("VALUE_MISSING") }
			}
	}
	
	@Test
	@DisplayName("a failure inside a list has no known index and keeps Spring's response")
	fun missingNonNullInsideList() {
		mockMvc.get("/api/model/strict") {
			param("limit", "1")
			param("label", "a")
			param("members[0].note", "x")
		}
			.andExpect {
				status { isBadRequest() }
				content { string("") }
			}
	}
}
