/*
 * Copyright 2020-present the original author or authors.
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with the
 * {@link EmbeddedCassandra.Scope#METHOD method} scope.
 *
 * @author Dmytro Nosan
 */
@EmbeddedCassandra(configurator = RandomPortsConfigurator.class, scope = EmbeddedCassandra.Scope.METHOD)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MethodScopeIntegrationTests {

	private static Cassandra previous;

	@Test
	@Order(1)
	void first(Cassandra cassandra) {
		assertThat(cassandra.isRunning()).isTrue();
		previous = cassandra;
	}

	@Test
	@Order(2)
	void secondGetsNewCassandra(Cassandra cassandra) {
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(cassandra).isNotSameAs(previous);
		assertThat(previous.isRunning()).isFalse();
	}

}
