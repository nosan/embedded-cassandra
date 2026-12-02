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

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.nosan.embedded.cassandra.commons.FileSystemResource;
import com.github.nosan.embedded.cassandra.commons.Resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link ConfigValueConverter}.
 *
 * @author Dmytro Nosan
 */
class ConfigValueConverterTests {

	private final ConfigValueConverter converter = new ConfigValueConverter();

	@Test
	void convertPathToNormalizedAbsolutePath() throws IOException {
		Path path = Paths.get("..", "conf", "..", "data");
		assertThat(this.converter.convert(path)).isEqualTo(parentOfCurrentDirectory().resolve("data").toString());
	}

	@Test
	void convertFileToNormalizedAbsolutePath() throws IOException {
		File file = new File("../conf/../data");
		assertThat(this.converter.convert(file)).isEqualTo(parentOfCurrentDirectory().resolve("data").toString());
	}

	@Test
	void convertUriAndUrlToString() throws IOException {
		assertThat(this.converter.convert(URI.create("http://localhost:8080/a"))).isEqualTo("http://localhost:8080/a");
		assertThat(this.converter.convert(new URL("http://localhost:8080/a"))).isEqualTo("http://localhost:8080/a");
	}

	@Test
	void convertInetAddressToIpAddress() throws IOException {
		InetAddress address = InetAddress.getByAddress("localhost", new byte[] { 127, 0, 0, 1 });
		assertThat(this.converter.convert(address)).isEqualTo("127.0.0.1");
	}

	@Test
	void convertFileResourceToAbsolutePath(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("server.keystore");
		assertThat(this.converter.convert(new FileSystemResource(file))).isEqualTo(file.toAbsolutePath().toString());
	}

	@Test
	void convertNonFileResourceToUri() throws IOException {
		Resource resource = mock(Resource.class);
		when(resource.toURI()).thenReturn(URI.create("jar:file:/app.jar!/server.keystore"));
		assertThat(this.converter.convert(resource)).isEqualTo("jar:file:/app.jar!/server.keystore");
	}

	@Test
	void convertResourceWithoutUriToUrl() throws IOException {
		Resource resource = mock(Resource.class);
		when(resource.toURI()).thenThrow(new IOException("No URI"));
		when(resource.toURL()).thenReturn(new URL("http://localhost/server.keystore"));
		assertThat(this.converter.convert(resource)).isEqualTo("http://localhost/server.keystore");
	}

	@Test
	void convertNestedMapsCollectionsAndArrays() throws IOException {
		Path path = Paths.get("a");
		Map<String, Object> nested = new LinkedHashMap<>();
		nested.put("list", List.of(path, 1));
		nested.put("array", new Object[] { path, "b" });
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("nested", nested);
		value.put("null", null);
		String absolute = path.toAbsolutePath().toString();
		Map<String, Object> expectedNested = new LinkedHashMap<>();
		expectedNested.put("list", Arrays.asList(absolute, 1));
		expectedNested.put("array", Arrays.asList(absolute, "b"));
		Map<String, Object> expected = new LinkedHashMap<>();
		expected.put("nested", expectedNested);
		expected.put("null", null);
		assertThat(this.converter.convert(value)).isEqualTo(expected);
	}

	@Test
	void keepOtherValuesAsTheyAre() throws IOException {
		Object value = new Object();
		assertThat(this.converter.convert(value)).isSameAs(value);
		assertThat(this.converter.convert("text")).isEqualTo("text");
		assertThat(this.converter.convert(9042)).isEqualTo(9042);
		assertThat(this.converter.convert(null)).isNull();
	}

	private static Path parentOfCurrentDirectory() {
		return Paths.get(System.getProperty("user.dir")).getParent();
	}

}
