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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.RandomPortsCassandraConfigurator;
import com.github.nosan.embedded.cassandra.TestCassandraConfigurator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with {@link Nested @Nested} test
 * classes.
 *
 * @author Dmytro Nosan
 */
// tag::nested[]
@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class })
class NestedClassIntegrationTests {

	// end::nested[]
	private final Cassandra enclosingCassandra;

	NestedClassIntegrationTests(Cassandra cassandra) {
		this.enclosingCassandra = cassandra;
	}

	// tag::nested[]
	@Nested
	class NestedTests {

		@Test
		void usesCassandraOfEnclosingClass(Cassandra cassandra) {
			// end::nested[]
			assertThat(cassandra).isSameAs(NestedClassIntegrationTests.this.enclosingCassandra);
			// tag::nested[]
			assertThat(cassandra.isRunning()).isTrue();
		}

	}

	// end::nested[]
	@Nested
	@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class })
	class SameAnnotationNestedTests {

		@Test
		void startsAnotherCassandra(Cassandra cassandra) {
			assertThat(cassandra).isNotSameAs(NestedClassIntegrationTests.this.enclosingCassandra);
			assertThat(cassandra.isRunning()).isTrue();
			assertThat(NestedClassIntegrationTests.this.enclosingCassandra.isRunning()).isTrue();
		}

	}
	// tag::nested[]

}
// end::nested[]
