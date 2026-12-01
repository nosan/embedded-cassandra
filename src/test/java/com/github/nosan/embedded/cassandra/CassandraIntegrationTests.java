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
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import com.datastax.oss.driver.api.core.config.DriverConfigLoader;
import com.datastax.oss.driver.api.core.config.ProgrammaticDriverConfigLoaderBuilder;
import com.datastax.oss.driver.internal.core.auth.PlainTextAuthProvider;
import com.datastax.oss.driver.internal.core.ssl.DefaultSslEngineFactory;
import org.assertj.core.api.AbstractThrowableAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import com.github.nosan.embedded.cassandra.commons.ClassPathResource;
import com.github.nosan.embedded.cassandra.commons.FileSystemResource;
import com.github.nosan.embedded.cassandra.commons.Resource;
import com.github.nosan.embedded.cassandra.cql.CqlScript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link DefaultCassandra} that start a real Apache Cassandra.
 *
 * @author Dmytro Nosan
 */
@DisabledOnOs(OS.WINDOWS)
class CassandraIntegrationTests {

	private static final String PASSWORD = "123456";

	private final CassandraBuilder builder = new CassandraBuilder().configure(new TestCassandraBuilderConfigurator());

	@Test
	void isRunningAndGetSettings() {
		Cassandra cassandra = this.builder.build();
		assertThat(cassandra.isRunning()).isFalse();
		assertThatThrownBy(cassandra::getSettings)
			.hasMessage("The getSettings() method was called but start() had not been called");
		cassandra.start();
		cassandra.start();
		Settings settings = cassandra.getSettings();
		assertThat(cassandra.isRunning()).isTrue();
		cassandra.stop();
		cassandra.stop();
		assertThat(cassandra.isRunning()).isFalse();
		assertThat(cassandra.getSettings()).isSameAs(settings);
	}

	@Test
	void restart() {
		Cassandra cassandra = this.builder.build();
		try {
			cassandra.start();
			Settings first = cassandra.getSettings();
			cassandra.stop();
			assertThat(cassandra.isRunning()).isFalse();
			cassandra.start();
			assertThat(cassandra.isRunning()).isTrue();
			assertThat(cassandra.getSettings()).isNotSameAs(first);
			runScripts(SessionFactory.of(cassandra.getSettings().getAddress(), cassandra.getSettings().getPort()));
		}
		finally {
			cassandra.stop();
		}
	}

	@Test
	void startTwoInstancesWithRandomPorts() {
		this.builder.addConfigProperty("native_transport_port", 0)
			.addConfigProperty("storage_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			.configure(new SimpleSeedProviderConfigurator("localhost:0"));
		run((first) -> run((second) -> {
			Settings firstSettings = first.getSettings();
			Settings secondSettings = second.getSettings();
			assertThat(firstSettings.getPort()).isNotEqualTo(secondSettings.getPort()).isNotEqualTo(9042);
			runScripts(SessionFactory.of(firstSettings.getAddress(), firstSettings.getPort()));
			runScripts(SessionFactory.of(secondSettings.getAddress(), secondSettings.getPort()));
		}));
	}

	@Test
	void startWithDefaults() {
		run((cassandra) -> {
			assertRunning(cassandra);
			runScripts(SessionFactory.of(cassandra.getSettings().getAddress(), cassandra.getSettings().getPort()));
		});
	}

	@Test
	void startWithRandomPortsConfigFile(@TempDir Path tempDir) throws IOException {
		this.builder.addSystemProperty("cassandra.jmx.local.port", 0)
			.configFile(new FileSystemResource(createRandomPortsConfigFile(tempDir)));
		run((cassandra) -> {
			assertRunning(cassandra);
			runScripts(SessionFactory.of(cassandra.getSettings().getAddress(), cassandra.getSettings().getPort()));
		});
	}

	@Test
	void startWithLatestConfigFile() {
		this.builder.configFile(new ClassPathResource("cassandra_latest.yaml"));
		run((cassandra) -> {
			assertRunning(cassandra);
			runScripts(SessionFactory.of(cassandra.getSettings().getAddress(), cassandra.getSettings().getPort()));
		});
	}

	@Test
	void startWithNativeTransportDisabled() {
		this.builder.addConfigProperty("start_native_transport", false);
		run((cassandra) -> {
			assertRunning(cassandra);
			Settings settings = cassandra.getSettings();
			assertThat(settings.isNativeTransportEnabled()).isFalse();
			assertThat(settings.getAddress()).isNull();
			assertThat(settings.getPort()).isNull();
			assertThat(settings.getSslPort()).isNull();
		});
	}

	@Test
	void startWithClientEncryptionOnSeparateSslPort() {
		Map<String, Object> clientEncryptionOptions = clientEncryptionOptions();
		clientEncryptionOptions.put("keystore", "conf/server.keystore");
		clientEncryptionOptions.put("truststore", "conf/server.truststore");
		this.builder.addWorkingDirectoryResource(new ClassPathResource("server.keystore"), "conf/server.keystore")
			.addWorkingDirectoryResource(new ClassPathResource("server.truststore"), "conf/server.truststore")
			.addConfigProperty("native_transport_port_ssl", 9142)
			.addConfigProperty("client_encryption_options", clientEncryptionOptions);
		run((cassandra) -> {
			assertRunning(cassandra);
			Settings settings = cassandra.getSettings();
			assertThat(settings.getSslPort()).isEqualTo(9142);
			assertSslRequired(SessionFactory.of(settings.getAddress(), settings.getSslPort()));
		});
	}

	@Test
	void startWithClientEncryption() {
		Map<String, Object> clientEncryptionOptions = clientEncryptionOptions();
		clientEncryptionOptions.put("keystore", new ClassPathResource("server.keystore"));
		clientEncryptionOptions.put("truststore", new ClassPathResource("server.truststore"));
		this.builder.addConfigProperty("client_encryption_options", clientEncryptionOptions);
		run((cassandra) -> {
			assertRunning(cassandra);
			Settings settings = cassandra.getSettings();
			assertThat(settings.getSslPort()).isNull();
			assertSslRequired(SessionFactory.of(settings.getAddress(), settings.getPort()));
		});
	}

	@Test
	void startWithServerEncryption() {
		Map<String, Object> serverEncryptionOptions = new LinkedHashMap<>();
		serverEncryptionOptions.put("internode_encryption", "all");
		serverEncryptionOptions.put("enable_legacy_ssl_storage_port", "true");
		serverEncryptionOptions.put("optional", false);
		serverEncryptionOptions.put("enabled", true);
		serverEncryptionOptions.put("require_client_auth", true);
		serverEncryptionOptions.put("keystore", new ClassPathResource("server.keystore"));
		serverEncryptionOptions.put("keystore_password", PASSWORD);
		serverEncryptionOptions.put("truststore", new ClassPathResource("server.truststore"));
		serverEncryptionOptions.put("truststore_password", PASSWORD);
		this.builder.addConfigProperty("server_encryption_options", serverEncryptionOptions);
		run((cassandra) -> {
			assertRunning(cassandra);
			Settings settings = cassandra.getSettings();
			assertThat(settings.getSslPort()).isNull();
			runScripts(SessionFactory.of(settings.getAddress(), settings.getPort()));
		});
	}

	@Test
	void startWithPasswordAuthenticator() {
		this.builder.addConfigProperty("authenticator", "PasswordAuthenticator")
			.addConfigProperty("authorizer", "CassandraAuthorizer")
			.addSystemProperty("cassandra.superuser_setup_delay_ms", 0);
		run((cassandra) -> {
			assertRunning(cassandra);
			Settings settings = cassandra.getSettings();
			SessionFactory sessionFactory = SessionFactory.of(settings.getAddress(), settings.getPort());
			assertThatThrownBy(() -> runScripts(sessionFactory)).hasStackTraceContaining("requires authentication");
			sessionFactory.username = "cassandra";
			sessionFactory.password = "cassandra";
			runScripts(sessionFactory);
		});
	}

	@Test
	void failWhenStartupTimeoutIsExceeded() {
		this.builder.startupTimeout(Duration.ofMillis(200));
		assertThatStartFails().hasStackTraceContaining("couldn't be started within 200ms");
	}

	@Test
	void failWhenConfigPropertyIsInvalid() {
		this.builder.addConfigProperty("invalid_property", "");
		assertThatStartFails().hasStackTraceContaining("[invalid_property] from your cassandra.yaml");
	}

	@Test
	void failWhenJmxPortIsBusy() {
		run((cassandra) -> assertThatStartFails().hasStackTraceContaining("Address already in use"));
	}

	@Test
	void failWhenStoragePortIsBusy() {
		run((cassandra) -> {
			this.builder.addSystemProperty("cassandra.jmx.local.port", 0);
			assertThatStartFails().hasStackTraceContaining("listen_address:storage_port");
		});
	}

	@Test
	void failWhenNativePortIsBusy() {
		run((cassandra) -> {
			this.builder.addSystemProperty("cassandra.jmx.local.port", 0)
				.addSystemProperty("cassandra.storage_port", 0)
				.configure(new SimpleSeedProviderConfigurator("localhost:0"));
			assertThatStartFails().hasStackTraceContaining("Failed to bind port ");
		});
	}

	/**
	 * Starts Cassandra, passes it to the callback, and stops it afterwards.
	 */
	private void run(Consumer<Cassandra> callback) {
		Cassandra cassandra = this.builder.build();
		try {
			cassandra.start();
			callback.accept(cassandra);
		}
		finally {
			cassandra.stop();
		}
	}

	/**
	 * Asserts that Cassandra fails to start, and stops it if it unexpectedly starts. The
	 * failure is expected, so the working directory is not kept.
	 */
	private AbstractThrowableAssert<?, ? extends Throwable> assertThatStartFails() {
		Cassandra cassandra = this.builder.workingDirectoryDestroyer(WorkingDirectoryDestroyer.deleteAll()).build();
		try {
			return assertThatThrownBy(cassandra::start).isInstanceOf(CassandraException.class);
		}
		finally {
			cassandra.stop();
		}
	}

	private static void assertRunning(Cassandra cassandra) {
		assertThat(cassandra.getName()).isNotBlank();
		assertThat(cassandra.getWorkingDirectory()).isNotNull();
		assertThat(cassandra.getVersion()).isEqualTo(CassandraBuilder.DEFAULT_VERSION);
		assertThat(cassandra.isRunning()).isTrue();
	}

	/**
	 * Asserts that a plain connection is rejected and an SSL connection with a client
	 * certificate is accepted.
	 */
	private static void assertSslRequired(SessionFactory sessionFactory) {
		assertThatThrownBy(() -> runScripts(sessionFactory))
			.hasStackTraceContaining("Could not reach any contact point");
		sessionFactory.sslEnabled = true;
		sessionFactory.truststore = new ClassPathResource("client.truststore");
		sessionFactory.truststorePassword = PASSWORD;
		sessionFactory.keystore = new ClassPathResource("client.keystore");
		sessionFactory.keystorePassword = PASSWORD;
		runScripts(sessionFactory);
	}

	/**
	 * Creates a copy of {@code cassandra.yaml} in which all ports and the seed are random
	 * ({@code 0}).
	 */
	@SuppressWarnings("unchecked")
	private static Path createRandomPortsConfigFile(Path directory) throws IOException {
		Map<String, Object> config;
		try (InputStream inputStream = new ClassPathResource("cassandra.yaml").getInputStream()) {
			config = new Yaml().load(inputStream);
		}
		assertThat(config).containsKeys("storage_port", "ssl_storage_port", "native_transport_port", "seed_provider");
		config.put("storage_port", 0);
		config.put("ssl_storage_port", 0);
		config.put("native_transport_port", 0);
		List<Map<String, Object>> seedProviders = (List<Map<String, Object>>) config.get("seed_provider");
		List<Map<String, Object>> parameters = (List<Map<String, Object>>) seedProviders.get(0).get("parameters");
		parameters.get(0).put("seeds", "127.0.0.1:0");
		Path file = directory.resolve("cassandra.yaml");
		try (Writer writer = Files.newBufferedWriter(file)) {
			new Yaml().dump(config, writer);
		}
		return file;
	}

	private static Map<String, Object> clientEncryptionOptions() {
		Map<String, Object> clientEncryptionOptions = new LinkedHashMap<>();
		clientEncryptionOptions.put("enabled", true);
		clientEncryptionOptions.put("require_client_auth", true);
		clientEncryptionOptions.put("optional", false);
		clientEncryptionOptions.put("keystore_password", PASSWORD);
		clientEncryptionOptions.put("truststore_password", PASSWORD);
		return clientEncryptionOptions;
	}

	private static void runScripts(SessionFactory sessionFactory) {
		try (CqlSession session = sessionFactory.createSession()) {
			CqlScript.ofClassPath("statements.cql").forEachStatement(session::execute);
		}
	}

	private static final class SessionFactory {

		private InetAddress address;

		private int port;

		private boolean sslEnabled;

		private String username;

		private String password;

		private Resource truststore;

		private String truststorePassword;

		private Resource keystore;

		private String keystorePassword;

		static SessionFactory of(InetAddress address, int port) {
			SessionFactory sessionFactory = new SessionFactory();
			sessionFactory.address = address;
			sessionFactory.port = port;
			return sessionFactory;
		}

		private CqlSession createSession() {
			ProgrammaticDriverConfigLoaderBuilder driverBuilder = DriverConfigLoader.programmaticBuilder()
				.withDuration(DefaultDriverOption.REQUEST_TIMEOUT, Duration.ofSeconds(10))
				.withDuration(DefaultDriverOption.CONNECTION_INIT_QUERY_TIMEOUT, Duration.ofSeconds(3));
			if (this.username != null && this.password != null) {
				driverBuilder.withString(DefaultDriverOption.AUTH_PROVIDER_USER_NAME, this.username)
					.withString(DefaultDriverOption.AUTH_PROVIDER_PASSWORD, this.password)
					.withClass(DefaultDriverOption.AUTH_PROVIDER_CLASS, PlainTextAuthProvider.class);
			}
			if (this.sslEnabled) {
				driverBuilder.withBoolean(DefaultDriverOption.SSL_HOSTNAME_VALIDATION, false)
					.withClass(DefaultDriverOption.SSL_ENGINE_FACTORY_CLASS, DefaultSslEngineFactory.class);
				if (this.truststore != null) {
					driverBuilder.withString(DefaultDriverOption.SSL_TRUSTSTORE_PATH, getPath(this.truststore));
				}
				if (this.truststorePassword != null) {
					driverBuilder.withString(DefaultDriverOption.SSL_TRUSTSTORE_PASSWORD, this.truststorePassword);
				}
				if (this.keystore != null) {
					driverBuilder.withString(DefaultDriverOption.SSL_KEYSTORE_PATH, getPath(this.keystore));
				}
				if (this.keystorePassword != null) {
					driverBuilder.withString(DefaultDriverOption.SSL_KEYSTORE_PASSWORD, this.keystorePassword);
				}
			}

			return CqlSession.builder()
				.addContactPoint(new InetSocketAddress(this.address, this.port))
				.withConfigLoader(driverBuilder.build())
				.withLocalDatacenter("datacenter1")
				.build();
		}

		private String getPath(Resource resource) {
			try {
				return Paths.get(resource.toURI()).toString();
			}
			catch (IOException ex) {
				throw new UncheckedIOException(ex);
			}
		}

	}

}
