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

import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.testkit.engine.EngineTestKit;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests that a Cassandra of the test class scope is not mistaken for a
 * Cassandra of the launcher session scope, whose configurator is that test class.
 *
 * @author Dmytro Nosan
 */
class StoreKeyIntegrationTests {

	private static Cassandra sessionCassandra;

	private static Cassandra classCassandra;

	@Test
	void classCassandraIsNotSessionCassandra() {
		EngineTestKit.engine("junit-jupiter")
			.configurationParameter(ClassOrderer.DEFAULT_ORDER_PROPERTY_NAME,
					ClassOrderer.OrderAnnotation.class.getName())
			.selectors(DiscoverySelectors.selectClass(SessionTests.class),
					DiscoverySelectors.selectClass(ConfiguratorTests.class))
			.execute()
			.testEvents()
			.assertStatistics((stats) -> stats.succeeded(2).failed(0));
		assertThat(classCassandra).isNotSameAs(sessionCassandra);
	}

	@Order(1)
	@EmbeddedCassandra(configurator = ConfiguratorTests.class, scope = EmbeddedCassandra.Scope.LAUNCHER_SESSION)
	static class SessionTests {

		@Test
		void test(Cassandra cassandra) {
			sessionCassandra = cassandra;
		}

	}

	@Order(2)
	@EmbeddedCassandra(configurator = ConfiguratorTests.class)
	static class ConfiguratorTests implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
			builder.configure(new EmbeddedCassandra.Defaults());
		}

		@Test
		void test(Cassandra cassandra) {
			classCassandra = cassandra;
		}

	}

}
