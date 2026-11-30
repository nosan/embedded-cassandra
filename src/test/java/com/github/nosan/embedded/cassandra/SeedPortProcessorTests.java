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
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link SeedPortProcessor}.
 *
 * @author Dmytro Nosan
 */
class SeedPortProcessorTests {

	private final Map<String, Object> seedProvider = Map.of("class_name",
			"org.apache.cassandra.locator.SimpleSeedProvider", "parameters",
			List.of(Map.of("seeds", "localhost:0,[::1]:0,127.0.0.1:7012,localhost")));

	@Test
	void replacesZeroSeedPortWithSystemStoragePort() {
		CassandraConfiguration configuration = new CassandraConfiguration(
				Map.of("seed_provider", List.of(this.seedProvider), "storage_port", 7001),
				Map.of("cassandra.storage_port", "7002"));
		CassandraConfiguration result = new SeedPortProcessor(Version.parse("4.0")).process(configuration);
		assertThat(getSeeds(result)).isEqualTo("localhost:7002,[::1]:7002,127.0.0.1:7012,localhost");
		assertThat(getSeeds(configuration)).isEqualTo("localhost:0,[::1]:0,127.0.0.1:7012,localhost");
	}

	@Test
	void replacesZeroSeedPortWithConfigStoragePort() {
		CassandraConfiguration configuration = new CassandraConfiguration(
				Map.of("seed_provider", List.of(this.seedProvider), "storage_port", 7001), Collections.emptyMap());
		CassandraConfiguration result = new SeedPortProcessor(Version.parse("5.0")).process(configuration);
		assertThat(getSeeds(result)).isEqualTo("localhost:7001,[::1]:7001,127.0.0.1:7012,localhost");
	}

	@Test
	void replacesZeroSeedPortWithDefaultStoragePort() {
		CassandraConfiguration configuration = new CassandraConfiguration(
				Map.of("seed_provider", List.of(this.seedProvider)), Collections.emptyMap());
		CassandraConfiguration result = new SeedPortProcessor(Version.parse("5.0")).process(configuration);
		assertThat(getSeeds(result)).isEqualTo("localhost:7000,[::1]:7000,127.0.0.1:7012,localhost");
	}

	@Test
	void ignoresCassandraBefore4() {
		CassandraConfiguration configuration = new CassandraConfiguration(
				Map.of("seed_provider", List.of(this.seedProvider)), Collections.emptyMap());
		assertThat(new SeedPortProcessor(Version.parse("3.11")).process(configuration)).isSameAs(configuration);
	}

	@SuppressWarnings("unchecked")
	private static Object getSeeds(CassandraConfiguration configuration) {
		List<Map<String, Object>> seedProviders = (List<Map<String, Object>>) configuration.getConfigProperties()
				.get("seed_provider");
		List<Map<String, Object>> parameters = (List<Map<String, Object>>) seedProviders.get(0).get("parameters");
		return parameters.get(0).get("seeds");
	}

}
