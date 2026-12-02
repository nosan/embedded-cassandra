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
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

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
		Cassandra cassandra = this.builder.version("4.1.12").build();
		assertThat(cassandra.getVersion()).isEqualTo(Version.parse("4.1.12"));
	}

	@Test
	void getWorkingDirectory(@TempDir Path workingDirectory) {
		Cassandra cassandra = this.builder.workingDirectory(() -> workingDirectory).build();
		assertThat(cassandra.getWorkingDirectory()).isEqualTo(workingDirectory);
	}

	@Test
	void exitOfPreviousProcessDoesNotStopRestartedCassandra(@TempDir Path workingDirectory) throws IOException {
		CassandraDatabase first = mockDatabase(workingDirectory);
		CassandraDatabase second = mockDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, first, second);
		cassandra.start();
		cassandra.stop();
		cassandra.start();
		// the exit notification of the first process arrives late, after the restart
		exit(first);
		verify(second, never()).stop();
		assertThat(cassandra.isRunning()).isTrue();
		cassandra.stop();
		verify(second).stop();
	}

	@Test
	void startupDetectedFromLinesReadBeforeLaterConsumersAttach(@TempDir Path workingDirectory) throws IOException {
		// the startup lines are delivered only to the first attached consumer, as a
		// running reader thread would
		CassandraDatabase database = mockDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, database);
		cassandra.start();
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(cassandra.getSettings().getPort()).isEqualTo(9042);
		cassandra.stop();
	}

	@Test
	@SuppressWarnings("unchecked")
	void startupCompletedWhileTimeoutElapsesIsNotTimeout(@TempDir Path workingDirectory) throws IOException {
		// the startup lines arrive after the last wait of the startup loop, when the
		// timeout has already elapsed
		CassandraDatabase database = mockDatabase(workingDirectory);
		AtomicReference<Consumer<String>> stdout = new AtomicReference<>();
		ProcessWrapper.Output output = mock(ProcessWrapper.Output.class);
		doAnswer((invocation) -> {
			stdout.set(invocation.getArgument(0, Consumer.class));
			return null;
		}).when(output).attach(any());
		when(database.getStdOut()).thenReturn(output);
		AtomicInteger isAliveCalls = new AtomicInteger();
		when(database.isAlive()).thenAnswer((invocation) -> {
			if (isAliveCalls.incrementAndGet() == 2) {
				stdout.get().accept("Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)...");
				stdout.get().accept("Startup complete");
			}
			return true;
		});
		Cassandra cassandra = new DefaultCassandra("test", Version.parse("5.0.9"), workingDirectory, false,
				(directory, version) -> {
				}, WorkingDirectoryDestroyer.doNothing(), Duration.ofMillis(1), Collections.emptySet(),
				(directory) -> database, LoggerFactory.getLogger(DefaultCassandraTests.class));
		cassandra.start();
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(cassandra.getSettings().getPort()).isEqualTo(9042);
		cassandra.stop();
	}

	@Test
	void exitOfCurrentProcessStopsCassandra(@TempDir Path workingDirectory) throws IOException {
		CassandraDatabase database = mockDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, database);
		cassandra.start();
		assertThat(cassandra.isRunning()).isTrue();
		when(database.isAlive()).thenReturn(false);
		exit(database);
		assertThat(cassandra.isRunning()).isFalse();
	}

	@Test
	void shutdownHookStopsCassandraBeforeStartReturns(@TempDir Path workingDirectory) throws IOException {
		CassandraDatabase database = mockDatabase(workingDirectory);
		DefaultCassandra cassandra = new DefaultCassandra("test", Version.parse("5.0.9"), workingDirectory, true,
				(directory, version) -> {
				}, WorkingDirectoryDestroyer.doNothing(), Duration.ofSeconds(10), Collections.emptySet(),
				(directory) -> database, LoggerFactory.getLogger(DefaultCassandraTests.class));
		// the settings are read once Cassandra has started, just before start() returns
		when(database.getEnvironmentVariables()).thenAnswer((invocation) -> {
			getShutdownHook(cassandra).run();
			return Collections.emptyMap();
		});
		cassandra.start();
		verify(database).stop();
		assertThat(cassandra.isRunning()).isFalse();
	}

	@Test
	void destroyWorkingDirectoryOnStop(@TempDir Path workingDirectory) throws IOException {
		WorkingDirectoryDestroyer destroyer = mock(WorkingDirectoryDestroyer.class);
		Cassandra cassandra = createCassandra(workingDirectory, destroyer, mockDatabase(workingDirectory));
		cassandra.start();
		cassandra.stop();
		verify(destroyer).destroy(workingDirectory, Version.parse("5.0.9"));
		verifyNoMoreInteractions(destroyer);
	}

	@Test
	void destroyWorkingDirectoryWhenStartFails(@TempDir Path workingDirectory) throws IOException {
		WorkingDirectoryDestroyer destroyer = mock(WorkingDirectoryDestroyer.class);
		CassandraDatabase database = mockDatabase(workingDirectory);
		doThrow(new IOException("Boom")).when(database).start();
		Cassandra cassandra = createCassandra(workingDirectory, destroyer, database);
		assertThatThrownBy(cassandra::start).isInstanceOf(CassandraException.class).hasStackTraceContaining("Boom");
		verify(destroyer).destroy(workingDirectory, Version.parse("5.0.9"));
		verifyNoMoreInteractions(destroyer);
	}

	@Test
	void destroyWorkingDirectoryWhenInitializationFails(@TempDir Path workingDirectory) throws IOException {
		WorkingDirectoryDestroyer destroyer = mock(WorkingDirectoryDestroyer.class);
		Cassandra cassandra = new DefaultCassandra("test", Version.parse("5.0.9"), workingDirectory, false,
				(directory, version) -> {
					throw new IOException("Boom");
				}, destroyer, Duration.ofSeconds(10), Collections.emptySet(), (directory) -> {
					throw new IllegalStateException("Not expected");
				}, LoggerFactory.getLogger(DefaultCassandraTests.class));
		assertThatThrownBy(cassandra::start).isInstanceOf(CassandraException.class).hasStackTraceContaining("Boom");
		verify(destroyer).destroy(workingDirectory, Version.parse("5.0.9"));
		verifyNoMoreInteractions(destroyer);
	}

	@Test
	void destroyWorkingDirectoryWhenProcessExitsUnexpectedly(@TempDir Path workingDirectory) throws IOException {
		WorkingDirectoryDestroyer destroyer = mock(WorkingDirectoryDestroyer.class);
		CassandraDatabase database = mockDatabase(workingDirectory);
		Cassandra cassandra = createCassandra(workingDirectory, destroyer, database);
		cassandra.start();
		when(database.isAlive()).thenReturn(false);
		exit(database);
		verify(destroyer).destroy(workingDirectory, Version.parse("5.0.9"));
		verifyNoMoreInteractions(destroyer);
	}

	private static Cassandra createCassandra(Path workingDirectory, CassandraDatabase... databases) {
		return createCassandra(workingDirectory, WorkingDirectoryDestroyer.doNothing(), databases);
	}

	private static Cassandra createCassandra(Path workingDirectory, WorkingDirectoryDestroyer destroyer,
			CassandraDatabase... databases) {
		Iterator<CassandraDatabase> iterator = Arrays.asList(databases).iterator();
		return new DefaultCassandra("test", Version.parse("5.0.9"), workingDirectory, false, (directory, version) -> {
		}, destroyer, Duration.ofSeconds(10), Collections.emptySet(), directory -> iterator.next(),
				LoggerFactory.getLogger(DefaultCassandraTests.class));
	}

	/**
	 * Mocks a database that is alive between {@code start()} and {@code stop()} and whose
	 * output reports a successful startup. Its exit future completes only via
	 * {@link #exit(CassandraDatabase)}, as in reality it completes asynchronously.
	 */
	private static CassandraDatabase mockDatabase(Path workingDirectory) throws IOException {
		CassandraDatabase database = mock(CassandraDatabase.class);
		AtomicBoolean alive = new AtomicBoolean();
		doAnswer((invocation) -> {
			alive.set(true);
			return null;
		}).when(database).start();
		doAnswer((invocation) -> {
			alive.set(false);
			return null;
		}).when(database).stop();
		when(database.isAlive()).thenAnswer((invocation) -> alive.get());
		doReturn(new CompletableFuture<CassandraDatabase>()).when(database).onExit();
		when(database.getName()).thenReturn("mock");
		when(database.getVersion()).thenReturn(Version.parse("5.0.9"));
		when(database.getWorkingDirectory()).thenReturn(workingDirectory);
		when(database.getConfigurationFile()).thenReturn(workingDirectory.resolve("conf/cassandra.yaml"));
		ProcessWrapper.Output stdout = mockOutput(
				"Starting listening for CQL clients on localhost/127.0.0.1:9042 (unencrypted)...", "Startup complete");
		ProcessWrapper.Output stderr = mockOutput();
		when(database.getStdOut()).thenReturn(stdout);
		when(database.getStdErr()).thenReturn(stderr);
		return database;
	}

	/**
	 * Like a real process stream, lines are read once: they are delivered only to the
	 * consumer that is attached first, and later consumers miss them.
	 */
	@SuppressWarnings("unchecked")
	private static ProcessWrapper.Output mockOutput(String... lines) {
		ProcessWrapper.Output output = mock(ProcessWrapper.Output.class);
		AtomicBoolean read = new AtomicBoolean();
		doAnswer((invocation) -> {
			if (read.compareAndSet(false, true)) {
				Arrays.asList(lines).forEach(invocation.getArgument(0, Consumer.class));
			}
			return null;
		}).when(output).attach(any());
		return output;
	}

	private static Thread getShutdownHook(DefaultCassandra cassandra) throws ReflectiveOperationException {
		Field field = DefaultCassandra.class.getDeclaredField("shutdownHookThread");
		field.setAccessible(true);
		return (Thread) field.get(cassandra);
	}

	@SuppressWarnings("unchecked")
	private static void exit(CassandraDatabase database) {
		((CompletableFuture<CassandraDatabase>) database.onExit()).complete(database);
	}

}
