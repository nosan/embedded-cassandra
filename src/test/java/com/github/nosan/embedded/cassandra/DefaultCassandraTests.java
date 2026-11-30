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
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link DefaultCassandra}.
 *
 * @author Dmytro Nosan
 */
class DefaultCassandraTests {

	private final CassandraBuilder builder = new CassandraBuilder();

	@Test
	void unableToInitialize() {
		this.builder.workingDirectoryInitializer((workingDirectory, version) -> {
			throw new IOException("Fail");
		}).build();
		assertThatThrownBy(() -> this.builder.build().start()).hasStackTraceContaining("Unable to initialize");
	}

	@Test
	void getName() {
		Cassandra cassandra = this.builder.name("test").build();
		assertThat(cassandra.getName()).isEqualTo("test");
	}

	@Test
	void getVersion() {
		Cassandra cassandra = this.builder.version("3.11.11").build();
		assertThat(cassandra.getVersion()).isEqualTo(Version.parse("3.11.11"));
	}

	@Test
	void getWorkingDirectory(@TempDir Path workingDirectory) {
		Cassandra cassandra = this.builder.workingDirectory(() -> workingDirectory).build();
		assertThat(cassandra.getWorkingDirectory()).isEqualTo(workingDirectory);
	}

	@Test
	void exitOfPreviousProcessDoesNotStopRestartedCassandra(@TempDir Path workingDirectory) {
		FakeDatabase first = new FakeDatabase(workingDirectory);
		FakeDatabase second = new FakeDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, first, second);
		cassandra.start();
		cassandra.stop();
		cassandra.start();
		// the exit notification of the first process arrives late, after the restart
		first.exit.complete(first);
		assertThat(second.stopped).isFalse();
		assertThat(cassandra.isRunning()).isTrue();
		cassandra.stop();
		assertThat(second.stopped).isTrue();
	}

	@Test
	void startupDetectedFromLinesReadBeforeLaterConsumersAttach(@TempDir Path workingDirectory) {
		// FakeOutput delivers the startup lines only to the first consumer, as a running
		// reader thread would
		FakeDatabase database = new FakeDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, database);
		cassandra.start();
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(cassandra.getSettings().getPort()).isEqualTo(9042);
		cassandra.stop();
	}

	@Test
	void exitOfCurrentProcessStopsCassandra(@TempDir Path workingDirectory) {
		FakeDatabase database = new FakeDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, database);
		cassandra.start();
		assertThat(cassandra.isRunning()).isTrue();
		database.alive = false;
		database.exit.complete(database);
		assertThat(cassandra.isRunning()).isFalse();
	}

	private static Cassandra createCassandra(Path workingDirectory, CassandraDatabase... databases) {
		Iterator<CassandraDatabase> iterator = Arrays.asList(databases).iterator();
		return new DefaultCassandra("test", Version.parse("5.0.9"), workingDirectory, false, (directory, version) -> {
		}, WorkingDirectoryDestroyer.doNothing(), Duration.ofSeconds(10), Collections.emptySet(),
				directory -> iterator.next(), LoggerFactory.getLogger(DefaultCassandraTests.class));
	}

	private static final class FakeDatabase implements CassandraDatabase {

		private final CompletableFuture<FakeDatabase> exit = new CompletableFuture<>();

		private final FakeOutput stdout = new FakeOutput(
				"Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)...", "Startup complete");

		private final FakeOutput stderr = new FakeOutput();

		private final Path workingDirectory;

		private volatile boolean alive;

		private volatile boolean stopped;

		FakeDatabase(Path workingDirectory) {
			this.workingDirectory = workingDirectory;
		}

		@Override
		public void start() {
			this.alive = true;
		}

		@Override
		public void stop() {
			// the exit future is intentionally not completed here: in reality it
			// completes asynchronously
			this.alive = false;
			this.stopped = true;
		}

		@Override
		public boolean isAlive() {
			return this.alive;
		}

		@Override
		public CompletableFuture<? extends CassandraDatabase> onExit() {
			return this.exit;
		}

		@Override
		public String getName() {
			return "fake";
		}

		@Override
		public Map<String, String> getEnvironmentVariables() {
			return Collections.emptyMap();
		}

		@Override
		public Map<String, Object> getConfigProperties() {
			return Collections.emptyMap();
		}

		@Override
		public Map<String, String> getSystemProperties() {
			return Collections.emptyMap();
		}

		@Override
		public Set<String> getJvmOptions() {
			return Collections.emptySet();
		}

		@Override
		public Version getVersion() {
			return Version.parse("5.0.9");
		}

		@Override
		public Path getWorkingDirectory() {
			return this.workingDirectory;
		}

		@Override
		public Path getConfigurationFile() {
			return this.workingDirectory.resolve("conf/cassandra.yaml");
		}

		@Override
		public ProcessWrapper.Output getStdOut() {
			return this.stdout;
		}

		@Override
		public ProcessWrapper.Output getStdErr() {
			return this.stderr;
		}

	}

	/**
	 * Like a real process stream, lines are read once: they are delivered only to the
	 * consumer that is attached first, and later consumers miss them.
	 */
	private static final class FakeOutput implements ProcessWrapper.Output {

		private final List<String> lines;

		private boolean read;

		FakeOutput(String... lines) {
			this.lines = Arrays.asList(lines);
		}

		@Override
		public synchronized void attach(Consumer<? super String> consumer) {
			if (!this.read) {
				this.read = true;
				this.lines.forEach(consumer);
			}
		}

		@Override
		public void detach(Consumer<? super String> consumer) {
		}

	}

}
