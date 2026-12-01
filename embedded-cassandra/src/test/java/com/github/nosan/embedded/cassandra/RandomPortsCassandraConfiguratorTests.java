/*
 * Copyright 2026-present the original author or authors.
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
import java.util.Map;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link RandomPortsCassandraConfigurator}.
 *
 * @author Dmytro Nosan
 */
class RandomPortsCassandraConfiguratorTests {

	private final CassandraBuilder builder = new CassandraBuilder().configure(new RandomPortsCassandraConfigurator());

	@Test
	void randomPorts() {
		assertThat(this.builder).extracting("configProperties")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("native_transport_port", 0)
			.containsEntry("storage_port", 0)
			.containsEntry("seed_provider",
					List.of(Map.of("class_name", "org.apache.cassandra.locator.SimpleSeedProvider", "parameters",
							List.of(Map.of("seeds", "localhost:0")))));
		assertThat(this.builder).extracting("systemProperties")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("cassandra.jmx.local.port", 0);
	}

}
