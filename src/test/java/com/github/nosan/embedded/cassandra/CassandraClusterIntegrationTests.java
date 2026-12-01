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
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.datastax.oss.driver.api.core.ConsistencyLevel;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests that start several {@link Cassandra} nodes forming a single cluster.
 * <p>
 * All nodes listen on the loopback address and differ only in their ports, which Apache
 * Cassandra supports since 4.0.
 *
 * @author Dmytro Nosan
 */
@DisabledOnOs(OS.WINDOWS)
class CassandraClusterIntegrationTests {

	private static final String CLUSTER_NAME = "Embedded Cassandra Cluster";

	private final List<Cassandra> nodes = new ArrayList<>();

	@AfterEach
	void stopNodes() {
		for (int i = this.nodes.size() - 1; i >= 0; i--) {
			this.nodes.get(i).stop();
		}
	}

	@Test
	void twoNodesFormClusterAndReplicateData() throws Exception {
		// the seed must be known before the first node starts, so its storage port is
		// fixed; all other ports are random
		int seedStoragePort = getFreePort();
		Cassandra node1 = startNode("node1", seedStoragePort, seedStoragePort);
		Cassandra node2 = startNode("node2", 0, seedStoragePort);

		try (CqlSession session1 = connect(node1.getSettings()); CqlSession session2 = connect(node2.getSettings())) {
			awaitPeers(session1, 1);
			awaitPeers(session2, 1);

			session1.execute("CREATE KEYSPACE cluster_test WITH replication = "
					+ "{'class': 'SimpleStrategy', 'replication_factor': 2}");
			session1.execute("CREATE TABLE cluster_test.users (id int PRIMARY KEY, name text)");
			session1
				.execute(SimpleStatement.newInstance("INSERT INTO cluster_test.users (id, name) VALUES (1, 'Dmytro')")
					.setConsistencyLevel(ConsistencyLevel.ALL));

			// CL ALL requires both replicas, so the read proves that the data is
			// replicated to both nodes
			Row row = session2
				.execute(SimpleStatement.newInstance("SELECT name FROM cluster_test.users WHERE id = 1")
					.setConsistencyLevel(ConsistencyLevel.ALL))
				.one();
			assertThat(row).isNotNull();
			assertThat(row.getString("name")).isEqualTo("Dmytro");
		}
	}

	private Cassandra startNode(String name, int storagePort, int seedStoragePort) {
		Cassandra node = new CassandraBuilder().configure(new TestCassandraBuilderConfigurator())
			.name(name)
			.addConfigProperty("cluster_name", CLUSTER_NAME)
			.addConfigProperty("storage_port", storagePort)
			.addConfigProperty("native_transport_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			// the node does not need to stream data from its peers, and it does not need
			// to
			// wait for the ring to settle
			.addConfigProperty("auto_bootstrap", false)
			.addSystemProperty("cassandra.ring_delay_ms", 1000)
			.addSystemProperty("cassandra.skip_wait_for_gossip_to_settle", 0)
			.configure(new SimpleSeedProviderConfigurator().addSeed("127.0.0.1", seedStoragePort))
			.jvmOptions("-Xms512m", "-Xmx512m")
			.build();
		this.nodes.add(node);
		node.start();
		return node;
	}

	private static CqlSession connect(Settings settings) {
		return CqlSession.builder()
			.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
			.withLocalDatacenter("datacenter1")
			.withConfigLoader(DriverConfigLoader.programmaticBuilder()
				.withDuration(DefaultDriverOption.REQUEST_TIMEOUT, Duration.ofSeconds(30))
				.withDuration(DefaultDriverOption.METADATA_SCHEMA_REQUEST_TIMEOUT, Duration.ofSeconds(30))
				.build())
			.build();
	}

	private static void awaitPeers(CqlSession session, int expected) throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofMinutes(2).toNanos();
		Set<InetSocketAddress> peers = getPeers(session);
		while (peers.size() < expected && System.nanoTime() < deadline) {
			Thread.sleep(500);
			peers = getPeers(session);
		}
		assertThat(peers).hasSize(expected);
	}

	private static Set<InetSocketAddress> getPeers(CqlSession session) {
		return session.execute("SELECT peer, peer_port FROM system.peers_v2")
			.all()
			.stream()
			.map((row) -> new InetSocketAddress(row.get("peer", InetAddress.class), row.getInt("peer_port")))
			.collect(Collectors.toSet());
	}

	private static int getFreePort() throws IOException {
		try (ServerSocket serverSocket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			return serverSocket.getLocalPort();
		}
	}

}
