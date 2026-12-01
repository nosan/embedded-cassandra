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
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

/**
 * Replaces well-known port properties whose value is {@code 0} with a free port.
 * <p>
 * Cassandra itself does not support {@code 0} for most of its ports, so the ports have to
 * be allocated before Cassandra is started. A port is picked at random between
 * {@value #MIN_PORT} and {@value #MAX_PORT}, below the range that operating systems use
 * for outgoing connections (from 32768 on Linux, and from 49152 on macOS and Windows), so
 * that no outgoing connection takes the port before Cassandra binds it.
 *
 * @author Dmytro Nosan
 */
final class FreePortConfigurationProcessor implements CassandraConfigurationProcessor {

	static final int MIN_PORT = 10000;

	static final int MAX_PORT = 32767;

	private static final List<String> SYSTEM_PROPERTY_PORTS = List.of("cassandra.native_transport_port",
			"cassandra.storage_port", "cassandra.ssl_storage_port", "cassandra.rpc_port", "cassandra.jmx.remote.port",
			"cassandra.jmx.local.port", "com.sun.management.jmxremote.rmi.port");

	private static final List<String> CONFIG_PROPERTY_PORTS = List.of("native_transport_port", "storage_port",
			"ssl_storage_port", "rpc_port", "native_transport_port_ssl");

	private static final int MAX_ATTEMPTS = 1000;

	private final IntSupplier candidatePorts;

	/**
	 * Creates a new {@link FreePortConfigurationProcessor} that picks ports at random.
	 */
	FreePortConfigurationProcessor() {
		this(() -> ThreadLocalRandom.current().nextInt(MIN_PORT, MAX_PORT + 1));
	}

	/**
	 * Creates a new {@link FreePortConfigurationProcessor}.
	 * @param candidatePorts the ports to try, until one of them is free
	 */
	FreePortConfigurationProcessor(IntSupplier candidatePorts) {
		this.candidatePorts = candidatePorts;
	}

	@Override
	public CassandraConfiguration process(CassandraConfiguration configuration) throws IOException {
		// sockets stay open until all ports are picked, otherwise the OS may hand out the
		// same port twice
		List<ServerSocket> sockets = new ArrayList<>();
		try {
			Map<String, String> systemProperties = new LinkedHashMap<>(configuration.getSystemProperties());
			for (String name : SYSTEM_PROPERTY_PORTS) {
				if (isRandom(systemProperties.get(name))) {
					systemProperties.put(name, getFreePort(sockets));
				}
			}
			Map<String, Object> configProperties = new LinkedHashMap<>(configuration.getConfigProperties());
			for (String name : CONFIG_PROPERTY_PORTS) {
				if (isRandom(configProperties.get(name))) {
					configProperties.put(name, getFreePort(sockets));
				}
			}
			return configuration.withSystemProperties(systemProperties).withConfigProperties(configProperties);
		}
		finally {
			close(sockets);
		}
	}

	private boolean isRandom(Object port) {
		return "0".equals(Objects.toString(port, null));
	}

	private String getFreePort(List<ServerSocket> sockets) throws IOException {
		for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
			int port = this.candidatePorts.getAsInt();
			ServerSocket socket = tryBind(port);
			if (socket != null) {
				sockets.add(socket);
				return Integer.toString(port);
			}
		}
		throw new IOException(String.format("No free port found between %d and %d", MIN_PORT, MAX_PORT));
	}

	private static ServerSocket tryBind(int port) throws IOException {
		ServerSocket socket = new ServerSocket();
		try {
			// without reuse, the bind also fails if the port is bound to any single
			// address
			socket.setReuseAddress(false);
			socket.bind(new InetSocketAddress(port));
			return socket;
		}
		catch (IOException ex) {
			socket.close();
			return null;
		}
	}

	private void close(List<ServerSocket> sockets) throws IOException {
		IOException failure = null;
		for (ServerSocket socket : sockets) {
			try {
				socket.close();
			}
			catch (IOException ex) {
				if (failure == null) {
					failure = ex;
				}
				else {
					failure.addSuppressed(ex);
				}
			}
		}
		if (failure != null) {
			throw failure;
		}
	}

}
