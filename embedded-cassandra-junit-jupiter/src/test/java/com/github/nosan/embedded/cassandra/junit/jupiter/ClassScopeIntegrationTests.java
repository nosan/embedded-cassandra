/*
 * Copyright 2026-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.nosan.embedded.cassandra.junit.jupiter;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with the
 * {@link EmbeddedCassandra.Scope#CLASS class} scope, and a composed annotation on a test
 * method.
 *
 * @author Dmytro Nosan
 */
// tag::class-scope[]
@EmbeddedCassandra(configurator = RandomPortsConfigurator.class, scope = EmbeddedCassandra.Scope.CLASS)
// end::class-scope[]
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
// tag::class-scope[]
class ClassScopeIntegrationTests {

	// end::class-scope[]
	private static Cassandra classCassandra;

	// tag::class-scope[]
	@Test
	// end::class-scope[]
	@Order(1)
	// tag::class-scope[]
	void usesRandomPorts(Settings settings) {
		assertThat(settings.getPort()).isNotEqualTo(9042);
	}

	// end::class-scope[]
	@Test
	@Order(2)
	void sameCassandraForEveryTest(Cassandra first, Cassandra second) {
		assertThat(first).isSameAs(second);
		assertThat(first.isRunning()).isTrue();
		classCassandra = first;
	}

	// tag::method[]
	@Test
	// end::method[]
	@Order(3)
	// tag::method[]
	@CustomCassandra
	void methodAnnotationStartsAnotherCassandra(Cassandra cassandra) {
		// end::method[]
		// the Cassandra of the class keeps running next to the one of this method
		assertThat(cassandra).isNotSameAs(classCassandra);
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(classCassandra.isRunning()).isTrue();
		assertThat(cassandra.getSettings().getPort()).isNotEqualTo(classCassandra.getSettings().getPort());
		// tag::method[]
		assertThat(cassandra.getName()).isEqualTo("custom");
	}

	// end::method[]
	// tag::class-scope[]

}
// end::class-scope[]
