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

package com.github.nosan.embedded.cassandra;

import java.net.InetSocketAddress;

import com.datastax.oss.driver.api.core.CqlSession;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.nosan.embedded.cassandra.cql.CqlScript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Integration tests that start the latest release of every supported Apache Cassandra
 * line (4.0 and newer).
 *
 * @author Dmytro Nosan
 */
@DisabledOnOs(OS.WINDOWS)
class CassandraVersionsIntegrationTests {

	@ParameterizedTest
	@ValueSource(strings = { "4.0.21", "4.1.12", "5.0.9" })
	void startVersion(String version) {
		// Cassandra 4.0 bundles JNA 5.6.0, which has no native library for Apple Silicon
		assumeFalse(
				version.startsWith("4.0.") && OS.MAC.isCurrentOs() && "aarch64".equals(System.getProperty("os.arch")),
				"Cassandra 4.0 does not start on Apple Silicon");
		Cassandra cassandra = new CassandraBuilder().configure(new TestCassandraBuilderConfigurator())
			.version(version)
			.build();
		try {
			cassandra.start();
			assertThat(cassandra.getVersion()).hasToString(version);
			Settings settings = cassandra.getSettings();
			try (CqlSession session = CqlSession.builder()
				.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
				.withLocalDatacenter("datacenter1")
				.build()) {
				CqlScript.ofClassPath("statements.cql").forEachStatement(session::execute);
				assertThat(session.execute("SELECT release_version FROM system.local").one().getString(0))
					.isEqualTo(version);
			}
		}
		finally {
			cassandra.stop();
		}
	}

}
