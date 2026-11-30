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

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link NativeTransportListener}.
 *
 * @author Dmytro Nosan
 */
class NativeTransportListenerTests {

	private final NativeTransportListener listener = new NativeTransportListener(CassandraBuilder.DEFAULT_VERSION,
			null);

	@Test
	void shouldFailAddressInvalid() {
		assertThatThrownBy(() -> this.listener
				.accept("Starting listening for CQL clients on localhost/256.256.256.256:9042 (unencrypted)"))
				.hasMessageContaining("256.256.256.256");
	}

	@Test
	void shouldBeStartedUnencryptedPort() throws UnknownHostException {
		assertThat(this.listener.isStarted()).isFalse();
		this.listener.accept("Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)");
		assertThat(this.listener.isStarted()).isTrue();
		assertThat(this.listener.getAddress()).isEqualTo(InetAddress.getByName("localhost"));
		assertThat(this.listener.getPort()).isEqualTo(9042);
		assertThat(this.listener.getSslPort()).isNull();
	}

	@Test
	void shouldBeStartedEncryptedPortWithoutDedicatedSslPort() {
		this.listener.accept("Starting listening for CQL clients on localhost/127.0.0.1:9042 (encrypted)");
		assertThat(this.listener.isStarted()).isTrue();
		assertThat(this.listener.getPort()).isEqualTo(9042);
		assertThat(this.listener.getSslPort()).isNull();
	}

	@Test
	void shouldWaitForDedicatedSslPort() {
		NativeTransportListener listener = new NativeTransportListener(CassandraBuilder.DEFAULT_VERSION, 9142);
		listener.accept("Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)");
		assertThat(listener.isStarted()).isFalse();
		listener.accept("Starting listening for CQL clients on localhost/127.0.0.1:9142 (encrypted)");
		assertThat(listener.isStarted()).isTrue();
		assertThat(listener.getPort()).isEqualTo(9042);
		assertThat(listener.getSslPort()).isEqualTo(9142);
	}

	@Test
	void shouldBeCompleteForOldVersions() {
		NativeTransportListener listener = new NativeTransportListener(Version.parse("1.0.0"), null);
		assertThat(listener.isStarted()).isFalse();
		assertThat(listener.isComplete()).isTrue();
	}

	@Test
	void shouldBeCompleteWhenNativeTransportDisabled() {
		assertThat(this.listener.isComplete()).isFalse();
		this.listener.accept("Not starting native transport as requested.");
		assertThat(this.listener.isStarted()).isFalse();
		assertThat(this.listener.isComplete()).isTrue();
	}

	@Test
	void shouldBeCompleteWhenClientTransportsDisabled() {
		this.listener.accept("Not starting client transports");
		assertThat(this.listener.isComplete()).isTrue();
	}

	@Test
	void shouldBeFailed() {
		this.listener.accept("Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)");
		this.listener.accept("Failed to bind port 9042 on 127.0.0.1.");
		assertThat(this.listener.isFailed()).isTrue();
	}

}
