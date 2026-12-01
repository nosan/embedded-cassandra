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

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;

/**
 * Common configuration of the integration tests.
 * <p>
 * Every working directory is created in {@code target/embedded-cassandra} and is kept if
 * Cassandra fails, so that its logs and configuration can be inspected (the CI build
 * uploads them when it fails). Cassandra waits only one second for gossip from other
 * nodes, instead of the 30 seconds by default, has a 512 MB heap, and takes no snapshots
 * on {@code TRUNCATE} and {@code DROP}. Ports are not random, because some tests rely on
 * the default ports.
 *
 * @author Dmytro Nosan
 */
final class TestCassandraBuilderConfigurator implements CassandraBuilderConfigurator {

	/**
	 * The directory that contains the working directories of all integration tests.
	 */
	static final Path WORKING_DIRECTORIES = Paths.get("target", "embedded-cassandra").toAbsolutePath();

	@Override
	public void configure(CassandraBuilder builder) {
		builder
			.workingDirectory(
					() -> Files.createTempDirectory(Files.createDirectories(WORKING_DIRECTORIES), "cassandra-"))
			.workingDirectoryDestroyer(WorkingDirectoryDestroyer.keepOnFailure())
			.addSystemProperty("cassandra.ring_delay_ms", 1000)
			.addJvmOptions("-Xms512m", "-Xmx512m")
			.addConfigProperty("auto_snapshot", false);
		if (System.getenv("CI") != null) {
			builder.startupTimeout(Duration.ofMinutes(10));
		}
	}

}
