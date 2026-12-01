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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.datastax.oss.driver.api.core.ConsistencyLevel;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.DriverException;
import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import com.datastax.oss.driver.api.core.metadata.Node;
import com.datastax.oss.driver.api.core.metadata.NodeState;
import com.datastax.oss.driver.api.core.metadata.NodeStateListener;
import com.datastax.oss.driver.api.core.metadata.NodeStateListenerBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
	void twoNodesFormClusterReplicateDataAndSurviveNodeLoss() throws Exception {
		// the seed must be known before the first node starts, so its storage port is
		// fixed; all other ports are random
		int seedStoragePort = getFreePort();
		Cassandra node1 = startNode("node1", seedStoragePort, seedStoragePort);
		Cassandra node2 = startNode("node2", 0, seedStoragePort);

		NodeStateMonitor monitor1 = new NodeStateMonitor();
		NodeStateMonitor monitor2 = new NodeStateMonitor();
		try (CqlSession session1 = connect(node1.getSettings(), monitor1);
				CqlSession session2 = connect(node2.getSettings(), monitor2)) {
			// each node must see the other one as UP before data can be written to and
			// read from both replicas
			monitor1.awaitNodesUp(session1, 2);
			monitor2.awaitNodesUp(session2, 2);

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

			// the cluster survives the loss of a node: the remaining replica still serves
			// reads with CL ONE, but CL ALL can no longer be satisfied
			node2.stop();
			SimpleStatement select = SimpleStatement.newInstance("SELECT name FROM cluster_test.users WHERE id = 1");
			assertThat(session1.execute(select.setConsistencyLevel(ConsistencyLevel.ONE)).one().getString("name"))
				.isEqualTo("Dmytro");
			assertThatThrownBy(() -> session1.execute(select.setConsistencyLevel(ConsistencyLevel.ALL)))
				.isInstanceOf(DriverException.class);
		}
	}

	private Cassandra startNode(String name, int storagePort, int seedStoragePort) {
		Cassandra node = new CassandraBuilder().configure(new TestCassandraBuilderConfigurator())
			.name(name)
			.addConfigProperty("cluster_name", CLUSTER_NAME)
			.addConfigProperty("storage_port", storagePort)
			.addConfigProperty("native_transport_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			// the node does not need to stream data from its peers or wait for the ring
			// to settle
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

	private static CqlSession connect(Settings settings, NodeStateListener listener) {
		return CqlSession.builder()
			.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
			.withNodeStateListener(listener)
			.withLocalDatacenter("datacenter1")
			.withConfigLoader(DriverConfigLoader.programmaticBuilder()
				.withDuration(DefaultDriverOption.REQUEST_TIMEOUT, Duration.ofSeconds(30))
				.withDuration(DefaultDriverOption.METADATA_SCHEMA_REQUEST_TIMEOUT, Duration.ofSeconds(30))
				.build())
			.build();
	}

	private static int getFreePort() throws IOException {
		try (ServerSocket serverSocket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			return serverSocket.getLocalPort();
		}
	}

	/**
	 * Waits until the driver sees the expected number of nodes as {@link NodeState#UP}.
	 * The session metadata is the source of truth; the {@link NodeStateListener} events
	 * only wake up the waiting thread, so nodes that were already up when the session was
	 * created are counted as well.
	 */
	private static final class NodeStateMonitor extends NodeStateListenerBase {

		private final BlockingQueue<Node> events = new LinkedBlockingQueue<>();

		@Override
		public void onAdd(Node node) {
			this.events.add(node);
		}

		@Override
		public void onUp(Node node) {
			this.events.add(node);
		}

		void awaitNodesUp(CqlSession session, int expected) throws InterruptedException {
			long deadline = System.nanoTime() + Duration.ofMinutes(2).toNanos();
			while (countNodesUp(session) < expected) {
				long remaining = deadline - System.nanoTime();
				if (remaining <= 0 || this.events.poll(remaining, TimeUnit.NANOSECONDS) == null) {
					break;
				}
			}
			assertThat(countNodesUp(session)).as("Nodes that are UP").isEqualTo(expected);
		}

		private static long countNodesUp(CqlSession session) {
			return session.getMetadata()
				.getNodes()
				.values()
				.stream()
				.filter((node) -> node.getState() == NodeState.UP)
				.count();
		}

	}

}
