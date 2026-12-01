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
 * Integration tests that a Cassandra of one scope is not reused by another scope with the
 * same configurators.
 *
 * @author Dmytro Nosan
 */
@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class },
		scope = EmbeddedCassandra.Scope.LAUNCHER_SESSION)
class ScopeIsolationIntegrationTests {

	private final Cassandra sessionCassandra;

	ScopeIsolationIntegrationTests(Cassandra cassandra) {
		this.sessionCassandra = cassandra;
	}

	@Test
	void sessionCassandra(Cassandra cassandra) {
		assertThat(cassandra).isSameAs(this.sessionCassandra);
		assertThat(cassandra.isRunning()).isTrue();
	}

	@Nested
	@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class },
			scope = EmbeddedCassandra.Scope.TEST_CLASS)
	class ClassScope {

		@Test
		void classAnnotationStartsFreshCassandra(Cassandra cassandra) {
			Cassandra sessionCassandra = ScopeIsolationIntegrationTests.this.sessionCassandra;
			assertThat(cassandra).isNotSameAs(sessionCassandra);
			assertThat(cassandra.isRunning()).isTrue();
			assertThat(sessionCassandra.isRunning()).isTrue();
		}

	}

}
