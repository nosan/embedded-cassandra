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

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link TestCassandraConfigurator}.
 *
 * @author Dmytro Nosan
 */
class TestCassandraConfiguratorTests {

	private final CassandraBuilder builder = new CassandraBuilder().configure(new TestCassandraConfigurator());

	@Test
	void smallHeap() {
		assertThat(this.builder).extracting("environmentVariables")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("MAX_HEAP_SIZE", "512M")
			.containsEntry("HEAP_NEWSIZE", "128M");
	}

	@Test
	void shortRingDelay() {
		assertThat(this.builder).extracting("systemProperties")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("cassandra.ring_delay_ms", 1000);
	}

	@Test
	void noAutoSnapshot() {
		assertThat(this.builder).extracting("configProperties")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("auto_snapshot", false);
	}

	@Test
	void noSync() {
		assertThat(this.builder).extracting("systemProperties")
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("cassandra.unsafesystem", true)
			.containsEntry("cassandra.skip_sync", true);
	}

}
