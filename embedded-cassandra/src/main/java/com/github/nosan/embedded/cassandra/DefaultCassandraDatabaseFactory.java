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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.github.nosan.embedded.cassandra.commons.StringUtils;

/**
 * Default {@link CassandraDatabaseFactory} that prepares an already initialized working
 * directory and creates a {@link UnixCassandraDatabase}.
 * <p>
 * The following steps are performed:
 * <ol>
 * <li>The configuration file ({@code cassandra.config} system property, or
 * {@code conf/cassandra.yaml}) is read into a {@link CassandraConfiguration} together
 * with the system properties.</li>
 * <li>The configuration is passed through a chain of
 * {@link CassandraConfigurationProcessor}s: user config properties are merged, {@code 0}
 * ports are replaced with free ports, and {@code 0} seed ports are replaced with the
 * storage port.</li>
 * <li>The resulting config properties are written to a new file in {@code conf}, which is
 * passed to Cassandra via the {@code cassandra.config} system property.</li>
 * <li>JVM options and system properties are passed to Cassandra via the
 * {@code JVM_EXTRA_OPTS} environment variable, and {@code JAVA_HOME} defaults to the
 * current JVM.</li>
 * </ol>
 *
 * @author Dmytro Nosan
 */
class DefaultCassandraDatabaseFactory implements CassandraDatabaseFactory {

	private static final String CONFIG_SYSTEM_PROPERTY = "cassandra.config";

	private final String name;

	private final Version version;

	private final Map<String, Object> environmentVariables;

	private final Map<String, Object> configProperties;

	private final Map<String, Object> systemProperties;

	private final Set<String> jvmOptions;

	private final ConfigValueConverter converter = new ConfigValueConverter();

	DefaultCassandraDatabaseFactory(String name, Version version, Map<String, Object> environmentVariables,
			Map<String, Object> configProperties, Map<String, Object> systemProperties, Set<String> jvmOptions) {
		this.name = name;
		this.version = version;
		this.environmentVariables = Collections.unmodifiableMap(environmentVariables);
		this.configProperties = Collections.unmodifiableMap(configProperties);
		this.systemProperties = Collections.unmodifiableMap(systemProperties);
		this.jvmOptions = Collections.unmodifiableSet(jvmOptions);
	}

	@Override
	public CassandraDatabase create(Path workingDirectory) throws Exception {
		CassandraConfigFile configFile = CassandraConfigFile.of(workingDirectory,
				this.systemProperties.get(CONFIG_SYSTEM_PROPERTY));
		CassandraConfiguration configuration = new CassandraConfiguration(configFile.read(), getSystemProperties());
		for (CassandraConfigurationProcessor processor : getProcessors()) {
			configuration = processor.process(configuration);
		}
		Path newConfigFile = configFile.writeTo(workingDirectory.resolve("conf"), configuration.getConfigProperties());
		configuration = configuration.withSystemProperty(CONFIG_SYSTEM_PROPERTY, newConfigFile.toUri().toString());
		Map<String, String> environmentVariables = getEnvironmentVariables(configuration.getSystemProperties());
		Files.createDirectories(workingDirectory.resolve("logs"));
		Files.createDirectories(workingDirectory.resolve("data"));
		return new UnixCassandraDatabase(this.name, this.version, newConfigFile, workingDirectory, environmentVariables,
				configuration.getConfigProperties(), configuration.getSystemProperties(), this.jvmOptions);
	}

	private List<CassandraConfigurationProcessor> getProcessors() {
		// order matters: random ports must be resolved before the seeds refer to
		// the storage port
		return List.of(new ConfigPropertiesMergeConfigurationProcessor(this.configProperties, this.converter),
				new FreePortConfigurationProcessor(), new SeedStoragePortConfigurationProcessor());
	}

	private Map<String, String> getSystemProperties() throws IOException {
		Map<String, String> systemProperties = new LinkedHashMap<>();
		for (Map.Entry<String, Object> entry : this.systemProperties.entrySet()) {
			systemProperties.put(entry.getKey(), Objects.toString(this.converter.convert(entry.getValue()), ""));
		}
		return systemProperties;
	}

	private Map<String, String> getEnvironmentVariables(Map<String, String> systemProperties) {
		Map<String, String> environmentVariables = new LinkedHashMap<>();
		for (Map.Entry<String, Object> entry : this.environmentVariables.entrySet()) {
			environmentVariables.put(entry.getKey(), Objects.toString(entry.getValue(), ""));
		}
		String jvmExtraOpts = String.join(" ", getJvmExtraOpts(systemProperties));
		environmentVariables.merge("JVM_EXTRA_OPTS", jvmExtraOpts, (s1, s2) -> s1 + " " + s2);
		if (!environmentVariables.containsKey("JAVA_HOME")) {
			String javaHome = System.getProperty("java.home");
			if (StringUtils.hasText(javaHome)) {
				environmentVariables.put("JAVA_HOME", javaHome);
			}
		}
		return environmentVariables;
	}

	private List<String> getJvmExtraOpts(Map<String, String> systemProperties) {
		List<String> jvmExtraOpts = new ArrayList<>(this.jvmOptions);
		systemProperties
			.forEach((name, value) -> jvmExtraOpts.add(value.isEmpty() ? "-D" + name : "-D" + name + "=" + value));
		for (String option : jvmExtraOpts) {
			// Cassandra's start script expands JVM_EXTRA_OPTS unquoted, so whitespace
			// would split the option
			if (option.chars().anyMatch(Character::isWhitespace)) {
				throw new IllegalArgumentException(String.format(
						"JVM option or system property '%s' must not"
								+ " contain whitespace, because Cassandra's start script splits options on whitespace",
						option));
			}
		}
		return jvmExtraOpts;
	}

}
