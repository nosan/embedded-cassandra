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

import java.util.List;

/**
 * Watches Cassandra's output while it starts and tells when it is ready, failed, and what went wrong.
 * <p>{@code StartupMonitor} does not attach itself to the process: the caller passes every line via
 * {@link #onStdOut(String)} and {@link #onStdErr(String)}, ideally from a single consumer per stream that is attached
 * before the output is read, so that no line is missed. After {@link #close()}, further lines are ignored.
 *
 * @author Dmytro Nosan
 */
final class StartupMonitor implements AutoCloseable {

	private static final int RECENT_OUTPUT_CAPACITY = 30;

	private final NativeTransportListener nativeTransport;

	private final StartupCompleteListener startup = new StartupCompleteListener();

	private final ErrorOutputCollector errors = new ErrorOutputCollector();

	private final RecentOutputCollector recentOutput = new RecentOutputCollector(RECENT_OUTPUT_CAPACITY);

	private volatile boolean closed;

	/**
	 * Creates a new {@link StartupMonitor} for the given database.
	 *
	 * @param database the database being started
	 */
	StartupMonitor(CassandraDatabase database) {
		Object sslPort = database.getConfigProperties().get("native_transport_port_ssl");
		this.nativeTransport = new NativeTransportListener(database.getVersion(),
				(sslPort != null) ? Integer.parseInt(sslPort.toString()) : null);
	}

	/**
	 * Handles a line of the standard output.
	 *
	 * @param line the line
	 */
	void onStdOut(String line) {
		if (!this.closed) {
			this.recentOutput.accept(line);
			this.nativeTransport.accept(line);
			this.startup.accept(line);
		}
	}

	/**
	 * Handles a line of the standard error.
	 *
	 * @param line the line
	 */
	void onStdErr(String line) {
		if (!this.closed) {
			this.errors.accept(line);
			this.nativeTransport.accept(line);
		}
	}

	/**
	 * Whether Cassandra is ready: startup is complete and the native transport is started or disabled.
	 *
	 * @return {@code true} if Cassandra is ready
	 */
	boolean isComplete() {
		return this.startup.isComplete() && this.nativeTransport.isComplete();
	}

	/**
	 * Whether the startup has failed (e.g. the native transport could not bind its port).
	 *
	 * @return {@code true} if failed
	 */
	boolean isFailed() {
		return this.nativeTransport.isFailed();
	}

	/**
	 * Gets a snapshot of the native transport state.
	 *
	 * @return the native transport state
	 */
	NativeTransport getNativeTransport() {
		NativeTransportListener listener = this.nativeTransport;
		return new NativeTransport(listener.isStarted(), listener.getAddress(), listener.getPort(),
				listener.getSslPort());
	}

	/**
	 * Gets the lines written to the standard error.
	 *
	 * @return the error lines
	 */
	List<String> getErrors() {
		return this.errors.getLines();
	}

	/**
	 * Gets the most recent lines written to the standard output.
	 *
	 * @return the recent output lines
	 */
	List<String> getRecentOutput() {
		return this.recentOutput.getLines();
	}

	@Override
	public void close() {
		this.closed = true;
	}

}
