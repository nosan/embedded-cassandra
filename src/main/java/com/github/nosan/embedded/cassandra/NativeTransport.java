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

import java.net.InetAddress;

/**
 * An immutable description of Cassandra's native transport (the CQL endpoint clients connect to).
 *
 * @author Dmytro Nosan
 */
final class NativeTransport {

	private final boolean started;

	private final InetAddress address;

	private final Integer port;

	private final Integer sslPort;

	/**
	 * Creates a new {@link NativeTransport}.
	 *
	 * @param started whether the native transport is listening
	 * @param address the address it listens on, or {@code null}
	 * @param port the port it listens on, or {@code null}
	 * @param sslPort the dedicated SSL port it listens on, or {@code null}
	 */
	NativeTransport(boolean started, InetAddress address, Integer port, Integer sslPort) {
		this.started = started;
		this.address = address;
		this.port = port;
		this.sslPort = sslPort;
	}

	/**
	 * Whether the native transport is listening.
	 *
	 * @return {@code true} if started
	 */
	boolean isStarted() {
		return this.started;
	}

	/**
	 * Gets the address the native transport listens on.
	 *
	 * @return the address, or {@code null} if not started
	 */
	InetAddress getAddress() {
		return this.address;
	}

	/**
	 * Gets the port the native transport listens on.
	 *
	 * @return the port, or {@code null} if not started
	 */
	Integer getPort() {
		return this.port;
	}

	/**
	 * Gets the dedicated SSL port ({@code native_transport_port_ssl}) the native transport listens on.
	 *
	 * @return the SSL port, or {@code null} if not configured or not started
	 */
	Integer getSslPort() {
		return this.sslPort;
	}

	@Override
	public String toString() {
		return "NativeTransport{started=" + this.started + ", address=" + this.address + ", port=" + this.port
				+ ", sslPort=" + this.sslPort + "}";
	}

}
