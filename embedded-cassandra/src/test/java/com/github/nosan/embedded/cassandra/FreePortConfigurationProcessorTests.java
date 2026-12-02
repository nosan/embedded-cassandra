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

package com.github.nosan.embedded.cassandra;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link FreePortConfigurationProcessor}.
 *
 * @author Dmytro Nosan
 */
class FreePortConfigurationProcessorTests {

	@Test
	void replacesZeroPortsWithDistinctFreePorts() throws IOException {
		Map<String, Object> configProperties = new LinkedHashMap<>();
		configProperties.put("native_transport_port", 0);
		configProperties.put("storage_port", "0");
		configProperties.put("ssl_storage_port", 7001);
		Map<String, String> systemProperties = new LinkedHashMap<>();
		systemProperties.put("cassandra.jmx.local.port", "0");
		systemProperties.put("cassandra.rpc_port", "0");
		CassandraConfiguration configuration = new CassandraConfiguration(configProperties, systemProperties);

		CassandraConfiguration result = new FreePortConfigurationProcessor().process(configuration);

		assertThat(result.getConfigProperties().get("ssl_storage_port")).isEqualTo(7001);
		assertThat(Set.of(String.valueOf(result.getConfigProperties().get("native_transport_port")),
				String.valueOf(result.getConfigProperties().get("storage_port")),
				result.getSystemProperties().get("cassandra.jmx.local.port"),
				result.getSystemProperties().get("cassandra.rpc_port")))
			.hasSize(4)
			.doesNotContain("0");
		assertThat(configuration.getConfigProperties()).containsEntry("native_transport_port", 0);
		assertThat(configuration.getSystemProperties()).containsEntry("cassandra.rpc_port", "0");
	}

	@RepeatedTest(20)
	void picksPortsBelowOutgoingConnectionPorts() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("storage_port", 0),
				Map.of("cassandra.jmx.local.port", "0"));

		CassandraConfiguration result = new FreePortConfigurationProcessor().process(configuration);

		assertThat(Integer.parseInt(result.getConfigProperties().get("storage_port").toString()))
			.isBetween(FreePortConfigurationProcessor.MIN_PORT, FreePortConfigurationProcessor.MAX_PORT);
		assertThat(Integer.parseInt(result.getSystemProperties().get("cassandra.jmx.local.port")))
			.isBetween(FreePortConfigurationProcessor.MIN_PORT, FreePortConfigurationProcessor.MAX_PORT);
	}

	@Test
	void skipsPortBoundToLoopbackAddress() throws IOException {
		try (ServerSocket busy = new ServerSocket()) {
			busy.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
			int busyPort = busy.getLocalPort();
			int freePort = findFreePort();
			Iterator<Integer> candidates = List.of(busyPort, freePort).iterator();
			CassandraConfiguration configuration = new CassandraConfiguration(Map.of("storage_port", 0), Map.of());

			CassandraConfiguration result = new FreePortConfigurationProcessor(candidates::next).process(configuration);

			assertThat(result.getConfigProperties()).containsEntry("storage_port", freePort);
		}
	}

	@Test
	void doesNotPickSamePortTwice() throws IOException {
		int freePort = findFreePort();
		int otherFreePort = findFreePort();
		Iterator<Integer> candidates = List.of(freePort, freePort, otherFreePort).iterator();
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("storage_port", 0),
				Map.of("cassandra.jmx.local.port", "0"));

		CassandraConfiguration result = new FreePortConfigurationProcessor(candidates::next).process(configuration);

		assertThat(Set.of(String.valueOf(result.getConfigProperties().get("storage_port")),
				result.getSystemProperties().get("cassandra.jmx.local.port")))
			.containsExactlyInAnyOrder(Integer.toString(freePort), Integer.toString(otherFreePort));
	}

	@Test
	void failsWhenNoPortIsFree() throws IOException {
		try (ServerSocket busy = new ServerSocket(0)) {
			int busyPort = busy.getLocalPort();
			CassandraConfiguration configuration = new CassandraConfiguration(Map.of("storage_port", 0), Map.of());

			assertThatThrownBy(() -> new FreePortConfigurationProcessor(() -> busyPort).process(configuration))
				.isInstanceOf(IOException.class)
				.hasMessage("No free port found between 10000 and 32767");
		}
	}

	private static int findFreePort() throws IOException {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
	}

}
