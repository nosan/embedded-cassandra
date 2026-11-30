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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link RandomPortProcessor}.
 *
 * @author Dmytro Nosan
 */
class RandomPortProcessorTests {

	@Test
	void replacesZeroPortsWithDistinctFreePorts() throws IOException {
		Map<String, Object> configProperties = new LinkedHashMap<>();
		configProperties.put("native_transport_port", 0);
		configProperties.put("storage_port", "0");
		configProperties.put("ssl_storage_port", 7001);
		Map<String, String> systemProperties = new LinkedHashMap<>();
		systemProperties.put("cassandra.jmx.local.port", "0");
		systemProperties.put("cassandra.rpc_port", "0");
		CassandraConfiguration configuration = new CassandraConfiguration(configProperties, systemProperties);

		CassandraConfiguration result = new RandomPortProcessor().process(configuration);

		assertThat(result.getConfigProperties().get("ssl_storage_port")).isEqualTo(7001);
		assertThat(Set.of(result.getConfigProperties().get("native_transport_port"),
				result.getConfigProperties().get("storage_port"),
				result.getSystemProperties().get("cassandra.jmx.local.port"),
				result.getSystemProperties().get("cassandra.rpc_port")))
			.hasSize(4)
			.doesNotContain("0");
		assertThat(configuration.getConfigProperties()).containsEntry("native_transport_port", 0);
		assertThat(configuration.getSystemProperties()).containsEntry("cassandra.rpc_port", "0");
	}

}
