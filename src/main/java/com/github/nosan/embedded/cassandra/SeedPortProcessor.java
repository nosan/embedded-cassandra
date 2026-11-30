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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Replaces the {@code 0} port in {@code seed_provider} seeds with the actual storage
 * port.
 * <p>
 * Since Cassandra 4.0, seeds have the {@code host:port} format. A seed such as
 * {@code localhost:0} means "this node's storage port", which is resolved from the
 * {@code cassandra.storage_port} system property, the {@code storage_port} config
 * property, or {@code 7000} (in that order). Older versions are left untouched.
 * <p>
 * Must run after {@link RandomPortProcessor}, so that a random storage port is already
 * known.
 *
 * @author Dmytro Nosan
 */
final class SeedPortProcessor implements CassandraConfigurationProcessor {

	private static final String DEFAULT_STORAGE_PORT = "7000";

	private final Version version;

	/**
	 * Creates a new {@link SeedPortProcessor}.
	 * @param version the Cassandra version
	 */
	SeedPortProcessor(Version version) {
		this.version = version;
	}

	@Override
	public CassandraConfiguration process(CassandraConfiguration configuration) {
		Object seedProviders = configuration.getConfigProperties().get("seed_provider");
		if (this.version.getMajor() < 4 || !(seedProviders instanceof List)) {
			return configuration;
		}
		String storagePort = getStoragePort(configuration);
		List<Object> resolvedSeedProviders = new ArrayList<>();
		for (Object seedProvider : (List<?>) seedProviders) {
			resolvedSeedProviders.add(resolveSeedProvider(seedProvider, storagePort));
		}
		Map<String, Object> configProperties = new LinkedHashMap<>(configuration.getConfigProperties());
		configProperties.put("seed_provider", resolvedSeedProviders);
		return configuration.withConfigProperties(configProperties);
	}

	private String getStoragePort(CassandraConfiguration configuration) {
		String storagePort = configuration.getSystemProperties().get("cassandra.storage_port");
		if (storagePort != null) {
			return storagePort;
		}
		return Objects.toString(configuration.getConfigProperties().get("storage_port"), DEFAULT_STORAGE_PORT);
	}

	private Object resolveSeedProvider(Object seedProvider, String storagePort) {
		if (!(seedProvider instanceof Map) || !(((Map<?, ?>) seedProvider).get("parameters") instanceof List)) {
			return seedProvider;
		}
		List<Object> resolvedParameters = new ArrayList<>();
		for (Object parameter : (List<?>) ((Map<?, ?>) seedProvider).get("parameters")) {
			resolvedParameters.add(resolveParameter(parameter, storagePort));
		}
		Map<Object, Object> resolvedSeedProvider = new LinkedHashMap<>((Map<?, ?>) seedProvider);
		resolvedSeedProvider.put("parameters", resolvedParameters);
		return resolvedSeedProvider;
	}

	private Object resolveParameter(Object parameter, String storagePort) {
		if (!(parameter instanceof Map) || ((Map<?, ?>) parameter).get("seeds") == null) {
			return parameter;
		}
		String seeds = String.valueOf(((Map<?, ?>) parameter).get("seeds"));
		Map<Object, Object> resolvedParameter = new LinkedHashMap<>((Map<?, ?>) parameter);
		resolvedParameter.put("seeds",
				Arrays.stream(seeds.split(","))
					.map(seed -> resolveSeed(seed, storagePort))
					.collect(Collectors.joining(",")));
		return resolvedParameter;
	}

	private String resolveSeed(String seed, String storagePort) {
		int index = seed.indexOf(':');
		if (index == -1) {
			return seed;
		}
		if (seed.indexOf(':', index + 1) != -1) {
			// IPv6: [address]:port
			return seed.replaceAll("]:0\\b(\\s*)$", String.format("]:%s$1", storagePort));
		}
		// IPv4 or host name: address:port
		return seed.replaceAll(":0\\b(\\s*)$", String.format(":%s$1", storagePort));
	}

}
