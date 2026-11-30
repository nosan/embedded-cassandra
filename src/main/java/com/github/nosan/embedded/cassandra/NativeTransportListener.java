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
import java.net.UnknownHostException;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects the state of the native transport (the CQL port clients connect to) from Cassandra's output: the address
 * and ports it listens on, whether it is disabled, and whether it failed to bind.
 *
 * @author Dmytro Nosan
 */
final class NativeTransportListener implements Consumer<String> {

	private static final Pattern STARTED = Pattern
			.compile("Starting listening for CQL clients on .*/(.+):(\\d+)", Pattern.CASE_INSENSITIVE);

	private static final Pattern NATIVE_TRANSPORT_DISABLED = Pattern
			.compile("Not starting native transport as requested", Pattern.CASE_INSENSITIVE);

	private static final Pattern CLIENT_TRANSPORTS_DISABLED = Pattern
			.compile("Not starting client transports", Pattern.CASE_INSENSITIVE);

	private static final Pattern FAILED_TO_BIND = Pattern
			.compile("Failed to bind port (\\d+) on .+", Pattern.CASE_INSENSITIVE);

	private static final String ENCRYPTED = "(encrypted)";

	private final Integer expectedSslPort;

	private volatile InetAddress address;

	private volatile Integer port;

	private volatile Integer sslPort;

	private volatile boolean disabled;

	private volatile boolean failed;

	/**
	 * Creates a new {@link NativeTransportListener}.
	 *
	 * @param version the Cassandra version
	 * @param expectedSslPort the configured dedicated SSL port ({@code native_transport_port_ssl}), or {@code null}
	 */
	NativeTransportListener(Version version, Integer expectedSslPort) {
		this.expectedSslPort = expectedSslPort;
		this.disabled = version.getMajor() < 2;
	}

	@Override
	public void accept(String line) {
		Matcher matcher = STARTED.matcher(line);
		if (matcher.find()) {
			this.address = parseAddress(matcher.group(1));
			int port = Integer.parseInt(matcher.group(2));
			if (line.contains(ENCRYPTED) && this.expectedSslPort != null) {
				this.sslPort = port;
			}
			else {
				this.port = port;
			}
		}
		else if (NATIVE_TRANSPORT_DISABLED.matcher(line).find() || CLIENT_TRANSPORTS_DISABLED.matcher(line).find()) {
			this.disabled = true;
		}
		else if (this.address != null && FAILED_TO_BIND.matcher(line).find()) {
			this.failed = true;
		}
	}

	/**
	 * Whether the native transport is either started (including the dedicated SSL port, if configured) or disabled.
	 *
	 * @return {@code true} if there is nothing more to wait for
	 */
	boolean isComplete() {
		return this.disabled || isStarted();
	}

	/**
	 * Whether the native transport is listening (including the dedicated SSL port, if configured).
	 *
	 * @return {@code true} if started
	 */
	boolean isStarted() {
		if (this.expectedSslPort != null && this.sslPort == null) {
			return false;
		}
		return this.address != null;
	}

	/**
	 * Whether the native transport failed to bind its port.
	 *
	 * @return {@code true} if failed
	 */
	boolean isFailed() {
		return this.failed;
	}

	InetAddress getAddress() {
		return this.address;
	}

	Integer getPort() {
		return this.port;
	}

	Integer getSslPort() {
		return this.sslPort;
	}

	private InetAddress parseAddress(String address) {
		try {
			return InetAddress.getByName(address);
		}
		catch (UnknownHostException ex) {
			throw new IllegalStateException(String.format("Could not parse an address: '%s'", address), ex);
		}
	}

}
