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

package com.github.nosan.embedded.cassandra.junit.jupiter;

import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;

/**
 * Configures Cassandra for tests: random ports, a small heap, so that several instances
 * fit into the memory of a CI machine, and a short ring delay, so that it starts faster.
 *
 * @author Dmytro Nosan
 */
// tag::configurator[]
public class TestCassandraConfigurator implements CassandraBuilderConfigurator {

	@Override
	public void configure(CassandraBuilder builder) {
		builder.configure(new RandomPortsConfigurator())
			.addJvmOptions("-Xms512m", "-Xmx512m")
			.addSystemProperty("cassandra.ring_delay_ms", 1000);
	}

}
// end::configurator[]
