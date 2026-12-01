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
import org.junit.jupiter.api.TestInstance;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.RandomPortsCassandraConfigurator;
import com.github.nosan.embedded.cassandra.TestCassandraConfigurator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for injecting {@link Cassandra} into the constructor of a test class.
 *
 * @author Dmytro Nosan
 */
@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class })
class ConstructorInjectionIntegrationTests {

	private final Cassandra cassandra;

	ConstructorInjectionIntegrationTests(Cassandra cassandra) {
		this.cassandra = cassandra;
	}

	@Test
	void injectsRunningCassandra(Cassandra cassandra) {
		assertThat(this.cassandra).isSameAs(cassandra);
		assertThat(this.cassandra.isRunning()).isTrue();
	}

	@Nested
	class NestedTests {

		private final Cassandra nestedCassandra;

		NestedTests(Cassandra cassandra) {
			this.nestedCassandra = cassandra;
		}

		@Test
		void injectsCassandraOfEnclosingClass() {
			assertThat(this.nestedCassandra).isSameAs(ConstructorInjectionIntegrationTests.this.cassandra);
			assertThat(this.nestedCassandra.isRunning()).isTrue();
		}

	}

	@Nested
	@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class })
	class AnnotatedNestedTests {

		private final Cassandra annotatedCassandra;

		AnnotatedNestedTests(Cassandra cassandra) {
			this.annotatedCassandra = cassandra;
		}

		@Test
		void injectsOwnRunningCassandra(Cassandra cassandra) {
			assertThat(this.annotatedCassandra).isSameAs(cassandra);
			assertThat(this.annotatedCassandra).isNotSameAs(ConstructorInjectionIntegrationTests.this.cassandra);
			assertThat(this.annotatedCassandra.isRunning()).isTrue();
		}

	}

	@Nested
	@TestInstance(TestInstance.Lifecycle.PER_CLASS)
	@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class })
	class PerClassTests {

		private final Cassandra perClassCassandra;

		// the test instance is created before the Cassandra of this class is started
		PerClassTests(Cassandra cassandra) {
			this.perClassCassandra = cassandra;
		}

		@Test
		void injectsOwnRunningCassandra(Cassandra cassandra) {
			assertThat(this.perClassCassandra).isSameAs(cassandra);
			assertThat(this.perClassCassandra).isNotSameAs(ConstructorInjectionIntegrationTests.this.cassandra);
			assertThat(this.perClassCassandra.isRunning()).isTrue();
		}

	}

}
