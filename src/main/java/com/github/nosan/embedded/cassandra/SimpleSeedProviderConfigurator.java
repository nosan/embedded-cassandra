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

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.github.nosan.embedded.cassandra.commons.StringUtils;

/**
 * A {@link CassandraBuilderConfigurator} that configures the {@code seed_provider} property to use
 * {@code org.apache.cassandra.locator.SimpleSeedProvider} with the given seeds.
 * <p>Seeds are the nodes a Cassandra node contacts first to join the cluster. Since Cassandra 4.0, a seed may include
 * the storage port ({@code host:port}); a port of {@code 0} is replaced with the node's actual storage port, which
 * makes it work with random ports:
 * <pre>{@code
 * new CassandraBuilder()
 *         .addSystemProperty("cassandra.storage_port", 0)
 *         .configure(new SimpleSeedProviderConfigurator().addSeed("localhost", 0))
 *         .build();
 * }</pre>
 *
 * @author Dmytro Nosan
 * @since 4.0.0
 */
public final class SimpleSeedProviderConfigurator implements CassandraBuilderConfigurator {

	private static final String SIMPLE_SEED_PROVIDER_CLASS = "org.apache.cassandra.locator.SimpleSeedProvider";

	private final Set<String> addresses = new LinkedHashSet<>();

	/**
	 * Creates a {@link SimpleSeedProviderConfigurator} with the provided seeds.
	 *
	 * @param addresses the seeds, e.g. {@code localhost} or {@code localhost:7000}
	 */
	public SimpleSeedProviderConfigurator(String... addresses) {
		checkAddress(addresses);
		this.addresses.addAll(Arrays.asList(addresses));
	}

	/**
	 * Sets the seeds, replacing any previously configured seeds.
	 *
	 * @param addresses the seeds, e.g. {@code localhost} or {@code localhost:7000}
	 * @return this configurator
	 */
	public SimpleSeedProviderConfigurator seeds(String... addresses) {
		checkAddress(addresses);
		this.addresses.clear();
		this.addresses.addAll(Arrays.asList(addresses));
		return this;
	}

	/**
	 * Adds the seeds.
	 *
	 * @param addresses the seeds to add, e.g. {@code localhost} or {@code localhost:7000}
	 * @return this configurator
	 */
	public SimpleSeedProviderConfigurator addSeeds(String... addresses) {
		checkAddress(addresses);
		this.addresses.addAll(Arrays.asList(addresses));
		return this;
	}

	/**
	 * Adds a seed with a port. IPv6 addresses are enclosed in brackets automatically.
	 *
	 * @param address the host name or IP address
	 * @param port the storage port, or {@code 0} to use the node's own storage port
	 * @return this configurator
	 */
	public SimpleSeedProviderConfigurator addSeed(String address, int port) {
		checkAddress(address);
		checkPort(port);
		return addSeeds(getAddress(address, port));
	}

	@Override
	public void configure(CassandraBuilder builder) {
		Objects.requireNonNull(builder, "Cassandra Builder must not be null");
		if (this.addresses.isEmpty()) {
			throw new IllegalArgumentException("No seeds!");

		}
		String seeds = String.join(",", this.addresses);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("class_name", SIMPLE_SEED_PROVIDER_CLASS);
		result.put("parameters", Collections.singletonList(Collections.singletonMap("seeds", seeds)));
		builder.addConfigProperty("seed_provider", Collections.singletonList(result));
	}

	private static void checkAddress(String... addresses) {
		Objects.requireNonNull(addresses, "Addresses must not be null");
		for (String address : addresses) {
			if (!StringUtils.hasText(address)) {
				throw new IllegalArgumentException("Address must not be null or empty");
			}
		}
	}

	private static void checkPort(int port) {
		if (port < 0 || port > 65535) {
			throw new IllegalArgumentException("Port out of range: " + port);
		}
	}

	private static String getAddress(String address, int port) {
		StringBuilder r = new StringBuilder(address);
		if (address.contains(":")) {
			if (r.charAt(0) != '[') {
				r.insert(0, '[');
			}
			if (r.charAt(r.length() - 1) != ']') {
				r.append(']');
			}
		}
		return r.append(':').append(port).toString();
	}

}
