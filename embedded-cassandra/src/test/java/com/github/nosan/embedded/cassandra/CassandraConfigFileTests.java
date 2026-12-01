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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.nosan.embedded.cassandra.commons.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link CassandraConfigFile}.
 *
 * @author Dmytro Nosan
 */
class CassandraConfigFileTests {

	@TempDir
	Path workingDirectory;

	@Test
	void readFromWorkingDirectoryByDefault() throws IOException {
		Path conf = Files.createDirectories(this.workingDirectory.resolve("conf"));
		Files.write(conf.resolve("cassandra.yaml"),
				"cluster_name: Test\nnum_tokens: 16\n".getBytes(StandardCharsets.UTF_8));
		assertThat(CassandraConfigFile.of(this.workingDirectory, null).read()).containsEntry("cluster_name", "Test")
			.containsEntry("num_tokens", 16);
	}

	@Test
	void readFromResource() throws IOException {
		CassandraConfigFile configFile = CassandraConfigFile.of(this.workingDirectory,
				new ClassPathResource("cassandra.yaml"));
		assertThat(configFile.read()).containsEntry("cluster_name", "Test Cluster").containsKey("storage_port");
	}

	@Test
	void readFromPathFileUriUrlAndString() throws IOException {
		Path file = this.workingDirectory.resolve("custom.yaml");
		Files.write(file, "cluster_name: Custom\n".getBytes(StandardCharsets.UTF_8));
		for (Object location : List.of(file, file.toFile(), file.toUri(), file.toUri().toURL(),
				file.toUri().toString())) {
			assertThat(CassandraConfigFile.of(this.workingDirectory, location).read()).as("%s", location)
				.containsEntry("cluster_name", "Custom");
		}
	}

	@Test
	void readEmptyFileAsEmptyMap() throws IOException {
		Path file = Files.createFile(this.workingDirectory.resolve("empty.yaml"));
		assertThat(CassandraConfigFile.of(this.workingDirectory, file).read()).isEmpty();
	}

	@Test
	void readMissingFileFails() throws IOException {
		CassandraConfigFile configFile = CassandraConfigFile.of(this.workingDirectory, null);
		assertThatThrownBy(configFile::read).isInstanceOf(IOException.class);
	}

	@Test
	void failForMalformedUrl() {
		assertThatThrownBy(() -> CassandraConfigFile.of(this.workingDirectory, "not a url"))
			.isInstanceOf(IOException.class);
	}

	@Test
	void writeToTemporaryFileNamedAfterResource() throws IOException {
		Path file = this.workingDirectory.resolve("custom.yaml");
		Files.write(file, "cluster_name: Custom\n".getBytes(StandardCharsets.UTF_8));
		Map<String, Object> encryption = new LinkedHashMap<>();
		encryption.put("enabled", true);
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("cluster_name", "Written");
		properties.put("client_encryption_options", encryption);
		CassandraConfigFile configFile = CassandraConfigFile.of(this.workingDirectory, file);

		Path written = configFile.writeTo(this.workingDirectory, properties);

		assertThat(written).hasParent(this.workingDirectory);
		assertThat(written.getFileName().toString()).endsWith("-custom.yaml");
		assertThat(written).content(StandardCharsets.UTF_8).contains("client_encryption_options:\n  enabled: true");
		assertThat(CassandraConfigFile.of(this.workingDirectory, written).read()).isEqualTo(properties);
	}

}
