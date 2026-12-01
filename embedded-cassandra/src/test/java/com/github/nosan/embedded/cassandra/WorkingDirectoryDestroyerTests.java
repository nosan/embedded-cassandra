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
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Tests for {@link WorkingDirectoryDestroyer}.
 *
 * @author Dmytro Nosan
 */
class WorkingDirectoryDestroyerTests {

	@Test
	void deleteAll(@TempDir Path directory) throws IOException {
		Files.createDirectory(directory.resolve("bin"));
		Files.createDirectory(directory.resolve("conf"));
		Files.createDirectory(directory.resolve("tools"));
		Files.createDirectory(directory.resolve("data"));
		Files.createFile(directory.resolve("conf/cassandra.yaml"));
		Files.createFile(directory.resolve("conf/cassandra-env.sh"));
		WorkingDirectoryDestroyer.deleteAll().destroy(directory, CassandraBuilder.DEFAULT_VERSION);
		assertThat(directory).doesNotExist();
	}

	@Test
	void deleteOnly(@TempDir Path directory) throws IOException {
		Files.createDirectory(directory.resolve("bin"));
		Files.createFile(directory.resolve("bin/cassandra.sh"));
		Files.createFile(directory.resolve("bin/cassandra.ps1"));
		Files.createDirectory(directory.resolve("conf"));
		Files.createDirectory(directory.resolve("tools"));
		Files.createDirectory(directory.resolve("data"));
		Files.createFile(directory.resolve("conf/cassandra.yaml"));
		Files.createFile(directory.resolve("conf/cassandra-env.sh"));
		WorkingDirectoryDestroyer.deleteOnly("bin", "tools", "conf/cassandra.yaml")
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION);
		assertThat(directory).exists();
		assertThat(directory.resolve("tools")).doesNotExist();
		assertThat(directory.resolve("bin")).doesNotExist();
		assertThat(directory.resolve("data")).exists();
		assertThat(directory.resolve("conf/cassandra-env.sh")).exists();
		assertThat(directory.resolve("conf/cassandra.yaml")).doesNotExist();
	}

	@Test
	void deleteOnlyInDirectoryWithDotDot(@TempDir Path directory) throws IOException {
		Files.createDirectories(directory.resolve("cassandra/logs"));
		WorkingDirectoryDestroyer.deleteOnly("logs")
			.destroy(directory.resolve("other/../cassandra"), CassandraBuilder.DEFAULT_VERSION);
		assertThat(directory.resolve("cassandra")).exists();
		assertThat(directory.resolve("cassandra/logs")).doesNotExist();
	}

	@Test
	void shouldNotDeleteOutOfDirectory(@TempDir Path directory) {
		assertThatThrownBy(
				() -> WorkingDirectoryDestroyer.deleteOnly("/ttt").destroy(directory, CassandraBuilder.DEFAULT_VERSION))
			.hasMessageContaining("is outside the directory");

	}

	@Test
	void doNothing(@TempDir Path workingDirectory) throws IOException {
		WorkingDirectoryDestroyer.doNothing().destroy(workingDirectory, CassandraBuilder.DEFAULT_VERSION);
		assertThat(workingDirectory).exists();
	}

	@Test
	void keepOnFailureKeepsDirectoryWhenFailed(@TempDir Path directory) throws IOException {
		Files.createFile(directory.resolve("system.log"));
		WorkingDirectoryDestroyer.keepOnFailure(WorkingDirectoryDestroyer.deleteAll())
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION, new IOException("Boom"));
		assertThat(directory.resolve("system.log")).exists();
	}

	@Test
	void keepOnFailureDelegatesWhenNotFailed(@TempDir Path directory) throws IOException {
		WorkingDirectoryDestroyer.keepOnFailure(WorkingDirectoryDestroyer.deleteAll())
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION, null);
		assertThat(directory).doesNotExist();
	}

	@Test
	void keepOnFailureDelegatesWhenFailureIsUnknown(@TempDir Path directory) throws IOException {
		WorkingDirectoryDestroyer.keepOnFailure(WorkingDirectoryDestroyer.deleteAll())
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION);
		assertThat(directory).doesNotExist();
	}

	@Test
	void keepOnFailureDelegatesNormalStop(@TempDir Path directory) throws IOException {
		WorkingDirectoryDestroyer delegate = mock(WorkingDirectoryDestroyer.class);
		WorkingDirectoryDestroyer.keepOnFailure(delegate).destroy(directory, CassandraBuilder.DEFAULT_VERSION, null);
		verify(delegate).destroy(directory, CassandraBuilder.DEFAULT_VERSION);
		verifyNoMoreInteractions(delegate);
	}

	@Test
	void keepOnFailureWithoutDestroyerKeepsDirectoryWhenFailed(@TempDir Path directory) throws IOException {
		Files.createFile(directory.resolve("system.log"));
		WorkingDirectoryDestroyer.keepOnFailure()
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION, new IOException("Boom"));
		assertThat(directory.resolve("system.log")).exists();
	}

	@Test
	void keepOnFailureWithoutDestroyerDeletesAllWhenNotFailed(@TempDir Path directory) throws IOException {
		Files.createFile(directory.resolve("system.log"));
		WorkingDirectoryDestroyer.keepOnFailure().destroy(directory, CassandraBuilder.DEFAULT_VERSION, null);
		assertThat(directory).doesNotExist();
	}

	@Test
	void keepOnFailureRejectsNullDestroyer() {
		assertThatNullPointerException().isThrownBy(() -> WorkingDirectoryDestroyer.keepOnFailure(null))
			.withMessage("Destroyer must not be null");
	}

	@Test
	void destroyIgnoresFailureByDefault(@TempDir Path directory) throws IOException {
		WorkingDirectoryDestroyer.deleteAll()
			.destroy(directory, CassandraBuilder.DEFAULT_VERSION, new IOException("Boom"));
		assertThat(directory).doesNotExist();
	}

}
