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
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link AbstractCassandraDatabase}.
 *
 * @author Dmytro Nosan
 */
class AbstractCassandraDatabaseTests {

	private final ProcessWrapper process = mock(ProcessWrapper.class);

	private final TestCassandraDatabase database = new TestCassandraDatabase(this.process);

	@Test
	void stopBeforeStartDoesNothing() throws IOException {
		this.database.stop();
		assertThat(this.database.stopped).isNull();
		verifyNoInteractions(this.process);
	}

	@Test
	void stopDoesNothingWhenProcessIsNotAlive() throws IOException {
		this.database.start();
		this.database.stop();
		assertThat(this.database.stopped).isNull();
		verify(this.process, never()).destroy();
	}

	@Test
	void stopGracefullyThenDestroy() throws IOException {
		givenAlive();
		when(this.process.waitFor(anyInt(), any())).thenReturn(true);
		this.database.start();
		this.database.stop();
		assertThat(this.database.stopped).isSameAs(this.process);
		InOrder inOrder = inOrder(this.process);
		inOrder.verify(this.process).destroy();
		inOrder.verify(this.process).waitFor(5, TimeUnit.SECONDS);
		verify(this.process, never()).destroyForcibly();
	}

	@Test
	void destroyForciblyWhenProcessDoesNotExit() throws IOException {
		givenAlive();
		when(this.process.waitFor(5, TimeUnit.SECONDS)).thenReturn(false);
		when(this.process.waitFor(3, TimeUnit.SECONDS)).thenReturn(true);
		this.database.start();
		this.database.stop();
		verify(this.process).destroyForcibly();
	}

	@Test
	void failWhenProcessCannotBeStopped() throws IOException {
		givenAlive();
		this.database.start();
		assertThatThrownBy(this.database::stop).isInstanceOf(IOException.class)
			.hasMessageStartingWith("Unable to stop");
		verify(this.process).destroyForcibly();
	}

	@Test
	void isAliveDelegatesToProcess() throws IOException {
		assertThat(this.database.isAlive()).isFalse();
		this.database.start();
		assertThat(this.database.isAlive()).isFalse();
		when(this.process.isAlive()).thenReturn(true);
		assertThat(this.database.isAlive()).isTrue();
	}

	@Test
	void onExitCompletesWithDatabase() throws Exception {
		doReturn(CompletableFuture.completedFuture(this.process)).when(this.process).onExit();
		this.database.start();
		assertThat(this.database.onExit().get(1, TimeUnit.SECONDS)).isSameAs(this.database);
	}

	@Test
	void propertiesAreCopiedAndUnmodifiable() {
		Map<String, String> environment = new HashMap<>(Map.of("JAVA_HOME", "/java"));
		Set<String> jvmOptions = new LinkedHashSet<>(Set.of("-Xmx512m"));
		TestCassandraDatabase database = new TestCassandraDatabase(this.process, environment, jvmOptions);
		environment.clear();
		jvmOptions.clear();
		assertThat(database.getName()).isEqualTo("test");
		assertThat(database.getVersion()).isEqualTo(Version.parse("5.0.9"));
		assertThat(database.getWorkingDirectory()).isEqualTo(Paths.get("work"));
		assertThat(database.getConfigurationFile()).isEqualTo(Paths.get("work/conf/cassandra.yaml"));
		assertThat(database.getEnvironmentVariables()).containsOnly(Map.entry("JAVA_HOME", "/java"));
		assertThat(database.getJvmOptions()).containsOnly("-Xmx512m");
		assertThatThrownBy(() -> database.getJvmOptions().add("-Xms512m"))
			.isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(() -> database.getConfigProperties().put("a", "b"))
			.isInstanceOf(UnsupportedOperationException.class);
	}

	private void givenAlive() {
		when(this.process.isAlive()).thenReturn(true);
		when(this.process.destroy()).thenReturn(this.process);
		when(this.process.destroyForcibly()).thenReturn(this.process);
	}

	private static final class TestCassandraDatabase extends AbstractCassandraDatabase {

		private final ProcessWrapper process;

		private ProcessWrapper stopped;

		TestCassandraDatabase(ProcessWrapper process) {
			this(process, Map.of(), Set.of());
		}

		TestCassandraDatabase(ProcessWrapper process, Map<String, String> environment, Set<String> jvmOptions) {
			super("test", Version.parse("5.0.9"), Paths.get("work/conf/cassandra.yaml"), Paths.get("work"), environment,
					Map.of("cluster_name", "Test"), Map.of(), jvmOptions);
			this.process = process;
		}

		@Override
		protected ProcessWrapper doStart() {
			return this.process;
		}

		@Override
		protected void doStop(ProcessWrapper process) {
			this.stopped = process;
		}

	}

}
