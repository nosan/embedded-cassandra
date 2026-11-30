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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An immutable snapshot of the configuration Cassandra is started with: the {@code cassandra.yaml} properties and the
 * JVM system properties.
 * <p>Instances are never modified; every {@code withXxx} method returns a new instance. Nested values (maps and lists
 * inside config properties) must be treated as read-only as well.
 *
 * @author Dmytro Nosan
 * @see CassandraConfigurationProcessor
 */
final class CassandraConfiguration {

	private final Map<String, Object> configProperties;

	private final Map<String, String> systemProperties;

	/**
	 * Creates a new {@link CassandraConfiguration}.
	 *
	 * @param configProperties the {@code cassandra.yaml} properties
	 * @param systemProperties the JVM system properties
	 */
	CassandraConfiguration(Map<String, Object> configProperties, Map<String, String> systemProperties) {
		this.configProperties = Collections.unmodifiableMap(new LinkedHashMap<>(configProperties));
		this.systemProperties = Collections.unmodifiableMap(new LinkedHashMap<>(systemProperties));
	}

	/**
	 * Gets the {@code cassandra.yaml} properties.
	 *
	 * @return the unmodifiable config properties
	 */
	Map<String, Object> getConfigProperties() {
		return this.configProperties;
	}

	/**
	 * Gets the JVM system properties.
	 *
	 * @return the unmodifiable system properties
	 */
	Map<String, String> getSystemProperties() {
		return this.systemProperties;
	}

	/**
	 * Returns a copy of this configuration with the given config properties.
	 *
	 * @param configProperties the new config properties
	 * @return a new configuration
	 */
	CassandraConfiguration withConfigProperties(Map<String, Object> configProperties) {
		return new CassandraConfiguration(configProperties, this.systemProperties);
	}

	/**
	 * Returns a copy of this configuration with the given system properties.
	 *
	 * @param systemProperties the new system properties
	 * @return a new configuration
	 */
	CassandraConfiguration withSystemProperties(Map<String, String> systemProperties) {
		return new CassandraConfiguration(this.configProperties, systemProperties);
	}

	/**
	 * Returns a copy of this configuration with the given system property added or replaced.
	 *
	 * @param name the system property name
	 * @param value the system property value
	 * @return a new configuration
	 */
	CassandraConfiguration withSystemProperty(String name, String value) {
		Map<String, String> systemProperties = new LinkedHashMap<>(this.systemProperties);
		systemProperties.put(name, value);
		return withSystemProperties(systemProperties);
	}

}
