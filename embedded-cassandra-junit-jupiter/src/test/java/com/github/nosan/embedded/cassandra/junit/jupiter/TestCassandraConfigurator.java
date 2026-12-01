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

import java.nio.file.Files;
import java.nio.file.Paths;

import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;
import com.github.nosan.embedded.cassandra.WorkingDirectoryDestroyer;

/**
 * Configures Cassandra for the tests of this module.
 *
 * @author Dmytro Nosan
 */
// tag::configurator[]
public class TestCassandraConfigurator implements CassandraBuilderConfigurator {

	@Override
	public void configure(CassandraBuilder builder) {
		// free ports, so Cassandras never clash
		builder.configure(new RandomPortsConfigurator())
			// a 512 MB heap, not one sized from the machine's memory
			.addJvmOptions("-Xms512m", "-Xmx512m")
			// a single node has no other nodes to wait for
			.addSystemProperty("cassandra.ring_delay_ms", 1000)
			// TRUNCATE and DROP take no snapshot first
			.addConfigProperty("auto_snapshot", false)
			// working directories in target/, easy to find and archive
			.workingDirectory(() -> Files
				.createTempDirectory(Files.createDirectories(Paths.get("target", "embedded-cassandra")), "cassandra-"))
			// keep the logs if Cassandra fails to start or crashes
			.workingDirectoryDestroyer(WorkingDirectoryDestroyer.keepOnFailure());
	}

}
// end::configurator[]
