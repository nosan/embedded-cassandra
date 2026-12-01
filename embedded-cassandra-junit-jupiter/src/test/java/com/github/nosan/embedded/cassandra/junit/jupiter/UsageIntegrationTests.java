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

import java.net.InetSocketAddress;

import com.datastax.oss.driver.api.core.CqlSession;
import org.junit.jupiter.api.Test;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with the defaults.
 *
 * @author Dmytro Nosan
 */
// tag::usage[]
@EmbeddedCassandra
class UsageIntegrationTests {

	@Test
	void createKeyspace(Cassandra cassandra) {
		Settings settings = cassandra.getSettings();
		try (CqlSession session = CqlSession.builder()
			.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
			.withLocalDatacenter("datacenter1")
			.build()) {
			session.execute("CREATE KEYSPACE IF NOT EXISTS test "
					+ "WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1}");
			assertThat(session.getMetadata().getKeyspace("test")).isPresent();
		}
	}

	// end::usage[]
	@Test
	void usesDefaults(Cassandra cassandra) {
		Settings settings = cassandra.getSettings();
		assertThat(settings.getJvmOptions()).contains("-Xmx512m");
		assertThat(String.valueOf(settings.getConfigProperties().get("native_transport_port")))
			.isEqualTo(String.valueOf(settings.getPort()));
	}

	// tag::usage[]

}
// end::usage[]
