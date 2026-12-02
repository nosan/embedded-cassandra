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
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Tests for {@link ConfigPropertiesMergeConfigurationProcessor}.
 *
 * @author Dmytro Nosan
 */
class ConfigPropertiesMergeConfigurationProcessorTests {

	@Test
	void mergesNestedPropertyWithoutModifyingOriginal() throws IOException {
		Map<String, Object> options = new LinkedHashMap<>();
		options.put("enabled", false);
		options.put("optional", true);
		Map<String, Object> yaml = new LinkedHashMap<>();
		yaml.put("client_encryption_options", options);
		CassandraConfiguration configuration = new CassandraConfiguration(yaml, Collections.emptyMap());

		CassandraConfiguration result = new ConfigPropertiesMergeConfigurationProcessor(
				Map.of("client_encryption_options.enabled", true), new ConfigValueConverter())
			.process(configuration);

		assertThat(result.getConfigProperties().get("client_encryption_options"))
			.isEqualTo(Map.of("enabled", true, "optional", true));
		assertThat(options).containsEntry("enabled", false);
		assertThat(configuration.getConfigProperties().get("client_encryption_options")).isSameAs(options);
	}

	@Test
	void createsMissingParents() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Collections.emptyMap(),
				Collections.emptyMap());
		CassandraConfiguration result = new ConfigPropertiesMergeConfigurationProcessor(Map.of("a.b.c", 1),
				new ConfigValueConverter())
			.process(configuration);
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("b", Map.of("c", 1))));
		assertThat(configuration.getConfigProperties()).isEmpty();
	}

	@Test
	void nestedPropertyOfTopLevelValueIsRejected() {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("num_tokens", 16),
				Collections.emptyMap());
		assertThatIllegalArgumentException().isThrownBy(() -> process(configuration, Map.of("num_tokens.x", 1)))
			.withMessageContaining("Property: 'num_tokens' has a type: 'java.lang.Integer'");
	}

	@Test
	void nestedPropertyOfDeepValueIsRejected() {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("x", Map.of("y", Map.of("z", 5))),
				Collections.emptyMap());
		assertThatIllegalArgumentException().isThrownBy(() -> process(configuration, Map.of("x.y.z.w", 1)))
			.withMessageContaining("Property: 'x.y.z' has a type: 'java.lang.Integer'");
	}

	@Test
	void trailingDotIsInvalid() {
		CassandraConfiguration configuration = new CassandraConfiguration(Collections.emptyMap(),
				Collections.emptyMap());
		assertThatIllegalArgumentException().isThrownBy(() -> process(configuration, Map.of("a.b.", 1)))
			.withMessage("Config property: 'a.b.' is invalid");
	}

	@Test
	void escapedDotIsPartOfKey() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Collections.emptyMap(),
				Collections.emptyMap());
		CassandraConfiguration result = new ConfigPropertiesMergeConfigurationProcessor(Map.of("a.b\\.c", 1),
				new ConfigValueConverter())
			.process(configuration);
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("b.c", 1)));
	}

	@Test
	void mapValueKeysAreLiteralWhenPropertyIsMissing() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Collections.emptyMap(),
				Collections.emptyMap());
		CassandraConfiguration result = process(configuration, Map.of("a", Map.of("b.c", 1)));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("b.c", 1)));
	}

	@Test
	void mapValueKeysAreLiteralWhenPropertyIsMerged() throws IOException {
		Map<String, Object> yaml = new LinkedHashMap<>();
		yaml.put("a", new LinkedHashMap<>(Map.of("x", 0, "b", Map.of("c", 2))));
		CassandraConfiguration configuration = new CassandraConfiguration(yaml, Collections.emptyMap());
		CassandraConfiguration result = process(configuration, Map.of("a", Map.of("b.c", 1)));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("x", 0, "b", Map.of("c", 2), "b.c", 1)));
	}

	@Test
	void listsAreReplacedNotMerged() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("a", List.of(Map.of("x", 0), "old")),
				Collections.emptyMap());
		CassandraConfiguration result = process(configuration, Map.of("a", List.of(Map.of("b.c", 1))));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", List.of(Map.of("b.c", 1))));
	}

	@Test
	void nullValueRemovesProperty() throws IOException {
		Map<String, Object> yaml = new LinkedHashMap<>();
		yaml.put("a", Map.of("b", 1, "c", 2));
		yaml.put("d", 3);
		CassandraConfiguration configuration = new CassandraConfiguration(yaml, Collections.emptyMap());
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("a.b", null);
		properties.put("d", null);
		CassandraConfiguration result = process(configuration, properties);
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("c", 2)));
	}

	@Test
	void nullInsideMapValueRemovesKey() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("a", Map.of("b", 1, "c", 2)),
				Collections.emptyMap());
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("b", null);
		value.put("d", null);
		CassandraConfiguration result = process(configuration, Map.of("a", value));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("c", 2)));
	}

	@Test
	void nullValueForMissingPropertyChangesNothing() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("a", "text"), Collections.emptyMap());
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("a.b", null);
		properties.put("x.y.z", null);
		CassandraConfiguration result = process(configuration, properties);
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", "text"));
	}

	@Test
	void emptyMapValueReplacesNonMapValue() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("a", "text"), Collections.emptyMap());
		CassandraConfiguration result = process(configuration, Map.of("a", Map.of()));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of()));
	}

	@Test
	void mapValuesAreMergedRecursively() throws IOException {
		Map<String, Object> options = new LinkedHashMap<>();
		options.put("enabled", false);
		options.put("keystore", new LinkedHashMap<>(Map.of("path", "conf/.keystore", "type", "JKS")));
		Map<String, Object> yaml = new LinkedHashMap<>();
		yaml.put("client_encryption_options", options);
		CassandraConfiguration configuration = new CassandraConfiguration(yaml, Collections.emptyMap());

		CassandraConfiguration result = process(configuration,
				Map.of("client_encryption_options", Map.of("enabled", true, "keystore", Map.of("path", "/ks"))));

		assertThat(result.getConfigProperties().get("client_encryption_options"))
			.isEqualTo(Map.of("enabled", true, "keystore", Map.of("path", "/ks", "type", "JKS")));
		assertThat(options).containsEntry("enabled", false);
		assertThat(options.get("keystore")).isEqualTo(Map.of("path", "conf/.keystore", "type", "JKS"));
	}

	@Test
	void mapValueReplacesNonMapValue() throws IOException {
		CassandraConfiguration configuration = new CassandraConfiguration(Map.of("a", "text"), Collections.emptyMap());
		CassandraConfiguration result = process(configuration, Map.of("a", Map.of("b", 1)));
		assertThat(result.getConfigProperties()).isEqualTo(Map.of("a", Map.of("b", 1)));
	}

	@Test
	void nestedMapValuesAreConverted() throws IOException {
		Map<String, Object> yaml = new LinkedHashMap<>();
		yaml.put("a", new LinkedHashMap<>(Map.of("x", 0)));
		CassandraConfiguration configuration = new CassandraConfiguration(yaml, Collections.emptyMap());
		Path path = Paths.get("conf", "..", "keystore");
		CassandraConfiguration result = process(configuration, Map.of("a", Map.of("b", Map.of("path", path))));
		assertThat(result.getConfigProperties())
			.isEqualTo(Map.of("a", Map.of("x", 0, "b", Map.of("path", path.normalize().toAbsolutePath().toString()))));
	}

	private static CassandraConfiguration process(CassandraConfiguration configuration, Map<String, Object> properties)
			throws IOException {
		return new ConfigPropertiesMergeConfigurationProcessor(properties, new ConfigValueConverter())
			.process(configuration);
	}

}
