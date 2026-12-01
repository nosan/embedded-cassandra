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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import com.github.nosan.embedded.cassandra.Cassandra;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with the
 * {@link EmbeddedCassandra.Scope#TEST_CLASS test class} scope, and {@code @Nested} test
 * classes with their own annotation.
 *
 * @author Dmytro Nosan
 */
// tag::class-scope[]
@EmbeddedCassandra(configurator = TestCassandraConfigurator.class)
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
	void usesRandomPorts(Cassandra cassandra) {
		assertThat(cassandra.getSettings().getPort()).isNotEqualTo(9042);
	}

	// end::class-scope[]
	@Test
	@Order(2)
	void sameCassandraForEveryTest(Cassandra first, Cassandra second) {
		assertThat(first).isSameAs(second);
		assertThat(first.isRunning()).isTrue();
		classCassandra = first;
	}

	// tag::class-scope[]
	@Nested
	@EmbeddedCassandra(configurator = CustomConfigurator.class)
	class CustomCassandraTests {

		@Test
		void startsAnotherCassandra(Cassandra cassandra) {
			// end::class-scope[]
			// the Cassandra of the enclosing class keeps running next to this one
			assertThat(cassandra).isNotSameAs(classCassandra);
			assertThat(cassandra.isRunning()).isTrue();
			assertThat(classCassandra.isRunning()).isTrue();
			assertThat(cassandra.getSettings().getPort()).isNotEqualTo(classCassandra.getSettings().getPort());
			// tag::class-scope[]
			assertThat(cassandra.getName()).isEqualTo("custom");
		}

	}

	// end::class-scope[]
	// tag::composed-annotation[]
	@Nested
	@CustomCassandra
	class ComposedAnnotationTests {

		@Test
		void composedAnnotation(Cassandra cassandra) {
			assertThat(cassandra.getName()).isEqualTo("custom");
		}

	}

	// end::composed-annotation[]
	// tag::class-scope[]

}
// end::class-scope[]
