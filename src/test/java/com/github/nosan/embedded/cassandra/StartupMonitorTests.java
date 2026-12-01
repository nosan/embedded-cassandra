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

import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link StartupMonitor}, {@link StartupCompleteListener},
 * {@link ErrorOutputCollector} and {@link RecentOutputCollector}.
 *
 * @author Dmytro Nosan
 */
class StartupMonitorTests {

	private static final String STARTED = "Starting listening for CQL clients on localhost/127.0.0.1:9042";

	@Test
	void completeWhenStartupCompleteAndNativeTransportStarted() {
		StartupMonitor monitor = new StartupMonitor(database(Collections.emptyMap()));
		monitor.onStdOut(STARTED);
		assertThat(monitor.isComplete()).isFalse();
		monitor.onStdOut("INFO Startup complete");
		assertThat(monitor.isComplete()).isTrue();
		NativeTransport nativeTransport = monitor.getNativeTransport();
		assertThat(nativeTransport.isStarted()).isTrue();
		assertThat(nativeTransport.getAddress().getHostAddress()).isEqualTo("127.0.0.1");
		assertThat(nativeTransport.getPort()).isEqualTo(9042);
		assertThat(nativeTransport.getSslPort()).isNull();
	}

	@Test
	void nativeTransportIsSnapshot() {
		StartupMonitor monitor = new StartupMonitor(database(Collections.emptyMap()));
		NativeTransport before = monitor.getNativeTransport();
		monitor.onStdOut(STARTED);
		assertThat(before.isStarted()).isFalse();
		assertThat(before.getPort()).isNull();
		assertThat(monitor.getNativeTransport().isStarted()).isTrue();
	}

	@Test
	void nativeTransportStateIsDetectedOnStdErr() {
		StartupMonitor monitor = new StartupMonitor(database(Collections.emptyMap()));
		monitor.onStdOut(STARTED);
		monitor.onStdErr("Failed to bind port 9042 on 127.0.0.1.");
		assertThat(monitor.isFailed()).isTrue();
		assertThat(monitor.getErrors()).containsExactly("Failed to bind port 9042 on 127.0.0.1.");
	}

	@Test
	void waitsForConfiguredSslPort() {
		StartupMonitor monitor = new StartupMonitor(database(Map.of("native_transport_port_ssl", 9142)));
		monitor.onStdOut(STARTED);
		monitor.onStdOut("Startup complete");
		assertThat(monitor.isComplete()).isFalse();
		monitor.onStdOut("Starting listening for CQL clients on localhost/127.0.0.1:9142 (encrypted)");
		assertThat(monitor.isComplete()).isTrue();
		assertThat(monitor.getNativeTransport().getSslPort()).isEqualTo(9142);
	}

	@Test
	void keepsOnlyRecentOutput() {
		StartupMonitor monitor = new StartupMonitor(database(Collections.emptyMap()));
		for (int i = 0; i < 35; i++) {
			monitor.onStdOut(Integer.toString(i));
		}
		assertThat(monitor.getRecentOutput()).hasSize(30).startsWith("5").endsWith("34");
	}

	@Test
	void ignoresLinesAfterClose() {
		StartupMonitor monitor = new StartupMonitor(database(Collections.emptyMap()));
		monitor.close();
		monitor.onStdOut("Startup complete");
		monitor.onStdErr("error");
		assertThat(monitor.getRecentOutput()).isEmpty();
		assertThat(monitor.getErrors()).isEmpty();
	}

	private static CassandraDatabase database(Map<String, Object> configProperties) {
		CassandraDatabase database = mock(CassandraDatabase.class);
		when(database.getVersion()).thenReturn(CassandraBuilder.DEFAULT_VERSION);
		when(database.getConfigProperties()).thenReturn(configProperties);
		return database;
	}

}
