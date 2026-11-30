package com.idontchop.valueoperators.example;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Stream;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Runs the same operator queries against the controller endpoint and the Spring Data REST endpoint.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ValueOperatorsExampleTests {

	/** Endpoint path and the JSON path of the last names in its response. */
	enum Endpoint {
		CONTROLLER("/employees", "$.content[*].lastName"),
		DATA_REST("/api/employees", "$._embedded.employees[*].lastName");

		final String path;
		final String lastNames;

		Endpoint(String path, String lastNames) {
			this.path = path;
			this.lastNames = lastNames;
		}
	}

	@Autowired
	MockMvc mvc;

	static Stream<Arguments> queries() {
		return Stream.of(Endpoint.values()).flatMap(endpoint -> Stream.of(
				Arguments.of(endpoint, "lastName=ci(startsWith(sm))", new String[] { "Smith", "Smithson" }),
				Arguments.of(endpoint, "lastName=Smith&lastName=Hopper", new String[] { "Smith", "Hopper" }),
				Arguments.of(endpoint, "firstName=not(startsWith(A))",
						new String[] { "Hopper", "Smith", "Smithson", "Torvalds", "Hamilton", "Thompson" }),
				Arguments.of(endpoint, "email=endsWith(.org)", new String[] { "Hopper", "Torvalds" }),
				Arguments.of(endpoint, "salary=gte(150000)", new String[] { "Hopper", "Hamilton" }),
				Arguments.of(endpoint, "salary=gt(90000)&salary=and(lt(140000))",
						new String[] { "Turing", "Torvalds" }),
				Arguments.of(endpoint, "hiredOn=lt(2015-01-01)", new String[] { "Hopper", "Hamilton" }),
				Arguments.of(endpoint, "status=contains(LEAVE)", new String[] { "Turing", "Thompson" }),
				Arguments.of(endpoint, "department.name=eq(Sales)", new String[] { "Smith", "Smithson" }),
				Arguments.of(endpoint, "skills.name=eq(java)", new String[] { "Lovelace", "Hopper", "Hamilton" }),
				Arguments.of(endpoint, "skills.years=gte(30)", new String[] { "Torvalds", "Thompson" })));
	}

	@ParameterizedTest(name = "{0} ?{1}")
	@MethodSource("queries")
	void operatorQueries(Endpoint endpoint, String query, String[] expectedLastNames) throws Exception {
		mvc.perform(get(endpoint.path + "?" + query))
			.andExpect(status().isOk())
			.andExpect(jsonPath(endpoint.lastNames, containsInAnyOrder(expectedLastNames)));
	}

	@Disabled("Library 0.2.0 bug: EnumPath eq/ne compare against the raw String, which Hibernate 6 rejects (500)")
	@ParameterizedTest(name = "{0}")
	@MethodSource("endpoints")
	void enumEquality(Endpoint endpoint) throws Exception {
		mvc.perform(get(endpoint.path + "?status=eq(ON_LEAVE)"))
			.andExpect(status().isOk())
			.andExpect(jsonPath(endpoint.lastNames, containsInAnyOrder("Turing", "Thompson")));
	}

	static Stream<Endpoint> endpoints() {
		return Stream.of(Endpoint.values());
	}
}
