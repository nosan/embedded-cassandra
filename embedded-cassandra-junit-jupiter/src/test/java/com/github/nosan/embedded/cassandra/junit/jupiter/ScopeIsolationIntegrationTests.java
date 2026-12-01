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
 * Integration tests that a Cassandra of one scope is not reused by another scope with the
 * same configurator.
 *
 * @author Dmytro Nosan
 */
@EmbeddedCassandra(configurator = RandomPortsConfigurator.class, scope = EmbeddedCassandra.Scope.SESSION)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ScopeIsolationIntegrationTests {

	private static Cassandra sessionCassandra;

	@Test
	@Order(1)
	void sessionCassandra(Cassandra cassandra) {
		sessionCassandra = cassandra;
		assertThat(cassandra.isRunning()).isTrue();
	}

	@Test
	@Order(2)
	@EmbeddedCassandra(configurator = RandomPortsConfigurator.class)
	void methodAnnotationStartsFreshCassandra(Cassandra cassandra) {
		assertThat(cassandra).isNotSameAs(sessionCassandra);
		assertThat(sessionCassandra.isRunning()).isTrue();
	}

	@Nested
	@EmbeddedCassandra(configurator = RandomPortsConfigurator.class, scope = EmbeddedCassandra.Scope.CLASS)
	class ClassScope {

		@Test
		void classAnnotationStartsFreshCassandra(Cassandra cassandra) {
			assertThat(cassandra).isNotSameAs(sessionCassandra);
			assertThat(cassandra.isRunning()).isTrue();
			assertThat(sessionCassandra.isRunning()).isTrue();
		}

	}

}
